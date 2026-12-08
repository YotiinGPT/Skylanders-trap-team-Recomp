package dev.skylands.nativeapp;

import android.content.Context;
import android.net.Uri;
import android.system.Os;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Local, opt-in driver packages. The ZIP contains executable native code. */
final class DriverManager {
    static final String PREF="skylands_drivers", KEY="selected";
    private static final long MAX_TOTAL=512L*1024*1024;
    static final class Driver {
        final String id,name,library;
        final File dir;
        Driver(String i,String n,String l,File d){id=i;name=n;library=l;dir=d;}
    }
    private static File root(Context c){return new File(c.getFilesDir(),"drivers");}
    static String selected(Context c){return c.getSharedPreferences(PREF,0).getString(KEY,"system");}
    static void select(Context c,String id){c.getSharedPreferences(PREF,0).edit().putString(KEY,id).commit();}
    private static boolean soname(String s){return s.matches("[A-Za-z0-9_.+-]{1,150}\\.so")&&!s.startsWith(".");}
    private static boolean safeId(String s){return s.matches("[0-9a-f-]{36}");}
    private static JSONObject metadata(File d)throws Exception{
        File f=new File(d,"meta.json");
        if(!f.isFile()||f.length()>65536)throw new IOException("meta.json ausente ou inválido.");
        return new JSONObject(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));
    }
    private static void elf(File file)throws IOException {
        byte[] h=new byte[64];
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(h);}
        if(h[0]!=0x7f||h[1]!='E'||h[2]!='L'||h[3]!='F'||h[4]!=2||h[5]!=1||
            h[16]!=3||h[17]!=0||(h[18]&255)!=183||h[19]!=0)
            throw new IOException("Biblioteca não é ELF64 ARM64: "+file.getName());
    }
    static Driver load(Context c,String id)throws Exception {
        if(!safeId(id))throw new IOException("Identificador inválido.");
        File d=new File(root(c),id);
        JSONObject m=metadata(d);
        String lib=m.getString("libraryName");
        if(!soname(lib))throw new IOException("libraryName inválido.");
        int min=m.optInt("minApi",0);
        if(min>android.os.Build.VERSION.SDK_INT)throw new IOException("Driver requer Android API "+min);
        elf(new File(d,lib));
        return new Driver(id,m.optString("name",lib)+" "+m.optString("driverVersion",""),lib,d);
    }
    static ArrayList<Driver> list(Context c){
        ArrayList<Driver> result=new ArrayList<>();
        File[] folders=root(c).listFiles();
        if(folders!=null)for(File f:folders)if(f.isDirectory()&&safeId(f.getName()))
            try{result.add(load(c,f.getName()));}catch(Exception ignored){}
        result.sort(Comparator.comparing(d->d.name));
        return result;
    }
    private static void deleteStage(File d){File[] fs=d.listFiles();if(fs!=null)for(File f:fs)f.delete();d.delete();}
    static Driver install(Context c,Uri uri)throws Exception{
        File root=root(c);
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Pasta de drivers indisponível.");
        if(list(c).size()>=16)throw new IOException("Limite de 16 pacotes instalados.");
        String id=UUID.randomUUID().toString();
        File stage=new File(root,".import-"+id);
        if(!stage.mkdir())throw new IOException("Não foi possível criar staging.");
        File dst=new File(root,id);
        boolean committed=false;
        try {
            Set<String> names=new HashSet<>();
            long total=0;int count=0;
            byte[] buf=new byte[65536];
            try(ZipInputStream zip=new ZipInputStream(Objects.requireNonNull(c.getContentResolver().openInputStream(uri)))){
                ZipEntry e;
                while((e=zip.getNextEntry())!=null){
                    if(++count>128)throw new IOException("ZIP contém entradas demais.");
                    String n=e.getName();
                    if(n.startsWith("/")||n.contains("\\")||n.contains("..")||n.contains(":")||n.indexOf(0)>=0)
                        throw new IOException("Caminho inseguro no ZIP.");
                    if(e.isDirectory()){zip.closeEntry();continue;}
                    boolean meta=n.equals("meta.json"),lib=soname(n);
                    if(!meta&&!lib&&n.contains("/"))throw new IOException("Use um ZIP de driver com meta.json e bibliotecas na raiz.");
                    if(!names.add(n))throw new IOException("Entrada duplicada.");
                    long bytes=0;
                    try(OutputStream out=(meta||lib)?new FileOutputStream(new File(stage,n)):new OutputStream(){public void write(int b){} public void write(byte[] b,int o,int l){}}){
                        int read;
                        while((read=zip.read(buf))!=-1){
                            bytes+=read;total+=read;
                            if(total>MAX_TOTAL||bytes>(meta?65536L:256L*1024*1024))throw new IOException("ZIP excede o limite de segurança.");
                            out.write(buf,0,read);
                        }
                    }
                    if(lib){File f=new File(stage,n);elf(f);if(!f.setReadOnly())throw new IOException("Não foi possível proteger a biblioteca.");}
                    zip.closeEntry();
                }
            }
            JSONObject m=metadata(stage);
            String lib=m.getString("libraryName");
            if(!soname(lib))throw new IOException("Nome da biblioteca inválido.");
            if(m.optInt("minApi",0)>android.os.Build.VERSION.SDK_INT)throw new IOException("Driver incompatível com a API Android.");
            elf(new File(stage,lib));
            Files.move(stage.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE);
            committed=true;
            return load(c,id);
        }finally{if(!committed)deleteStage(stage);}
    }
    static String configure(Context c,String id)throws Exception{
        Os.unsetenv("SKYLANDS_DRIVER_NAME");Os.unsetenv("SKYLANDS_DRIVER_DIR");
        Os.unsetenv("SKYLANDS_HOOK_DIR");Os.unsetenv("SKYLANDS_DRIVER_TMP");
        if(id==null||id.equals("system"))return "system";
        Driver d=load(c,id);
        File hooks=new File(c.getApplicationInfo().nativeLibraryDir);
        for(String n:new String[]{"libadrenotools.so","libhook_impl.so","libmain_hook.so","libfile_redirect_hook.so","libgsl_alloc_hook.so"})
            if(!new File(hooks,n).isFile())throw new IOException("Build sem biblioteca de driver: "+n);
        File tmp=new File(c.getCacheDir(),"driver-loader");
        if(!tmp.isDirectory()&&!tmp.mkdirs())throw new IOException("Cache do driver indisponível.");
        Os.setenv("SKYLANDS_DRIVER_DIR",d.dir.getAbsolutePath()+"/",true);
        Os.setenv("SKYLANDS_HOOK_DIR",hooks.getAbsolutePath()+"/",true);
        Os.setenv("SKYLANDS_DRIVER_TMP",tmp.getAbsolutePath()+"/",true);
        Os.setenv("SKYLANDS_DRIVER_NAME",d.library,true);
        return d.id;
    }
}
