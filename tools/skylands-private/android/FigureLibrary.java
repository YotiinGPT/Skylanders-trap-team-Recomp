package dev.skylands.nativeapp;

import android.app.Activity;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.Locale;

/** User-owned raw figures, kept in the same directory used by the native portal menu. */
final class FigureLibrary {
    static final String PREF="skylands_figures", KEY="startup_figure";
    static File root(Activity a) { return new File(LauncherActivity.root(a),"Figures"); }
    static String selected(Activity a) {return a.getSharedPreferences(PREF,0).getString(KEY,"");}
    static final String BOTTOM="startup_bottom";
    static String selectedBottom(Activity a){return a.getSharedPreferences(PREF,0).getString(BOTTOM,"");}
    static void select(Activity a,String name){selectPair(a,name,"");}
    static void selectPair(Activity a,String top,String bottom){a.getSharedPreferences(PREF,0).edit().putString(KEY,top).putString(BOTTOM,bottom).apply();}
    static File resolve(Activity a,String name)throws IOException {
        if(name==null||name.isEmpty()||name.startsWith("/")||name.contains("\\")||name.contains("\u0000"))return null;
        String ext=name.toLowerCase(Locale.ROOT);
        if(!(ext.endsWith(".dump")||ext.endsWith(".sky")||ext.endsWith(".bin")||ext.endsWith(".dmp")))return null;
        for(String part:name.split("/",-1))if(part.isEmpty()||part.equals(".")||part.equals(".."))return null;
        File root=root(a).getCanonicalFile(),f=new File(root,name).getCanonicalFile();
        return f.getPath().startsWith(root.getPath()+File.separator)&&f.isFile()&&f.length()==1024?f:null;
    }
    static final String TRAP_KEY="startup_trap";
    static void selectTrap(Activity a,String name){a.getSharedPreferences(PREF,0).edit().putString(TRAP_KEY,name).apply();}
    static String selectedTrap(Activity a){
        String name=a.getSharedPreferences(PREF,0).getString(TRAP_KEY,"trap.dump");
        try{return FigureCatalog.isTrap(resolve(a,name))?name:"";}catch(IOException e){return "";}
    }
    static List<String> listAll(Activity a){
        List<String> names=new ArrayList<>();
        scan(a,root(a),"",0,names);
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }
    private static void scan(Activity a,File dir,String prefix,int depth,List<String> names){
        if(depth>4)return;
        File[] fs=dir.listFiles();if(fs==null)return;
        for(File f:fs){
            String n=prefix+f.getName();
            try{
                if(!f.getCanonicalFile().equals(f.getAbsoluteFile()))continue;
                if(f.isDirectory())scan(a,f,n+"/",depth+1,names);
                else if(resolve(a,n)!=null)names.add(n);
            }catch(IOException ignored){}
        }
    }
    static synchronized String create(Activity a,FigureVersions.Version v)throws IOException{
        byte[] bytes=BlankFigure.make(v.id,v.variant);
        String name=v.name.replaceAll("[^\\p{L}\\p{N} ._()-]","_");
        return saveNew(a,name,bytes);
    }
    static synchronized String findOrCreate(Activity a,FigureVersions.Version v)throws IOException{
        for(String name:listAll(a)){
            File f=resolve(a,name);
            if(FigureCatalog.id(f)==v.id&&FigureCatalog.variant(f)==v.variant)return name;
        }
        return create(a,v);
    }
    static List<String> list(Activity a){
        List<String> names=listAll(a);
        names.removeIf(n->{try{return FigureCatalog.isTrap(resolve(a,n));}catch(IOException e){return true;}});
        return names;
    }
    static String importFigure(Activity a,Uri uri)throws IOException {
        String name="Skylander";
        try(Cursor c=a.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);
        }
        int dot=name.lastIndexOf('.');
        if(dot>0)name=name.substring(0,dot);
        name=name.replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|]","_").trim();
        if(name.isEmpty()||name.equals(".")||name.equals(".."))name="Skylander";
        if(name.length()>72)name=name.substring(0,72);
        if(name.equalsIgnoreCase("trap"))name="Imported trap";
        File dir=root(a);
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Pasta de figuras indisponível.");
        byte[] data=new byte[1024];
        try(InputStream input=Objects.requireNonNull(a.getContentResolver().openInputStream(uri),"Arquivo indisponível");
            DataInputStream in=new DataInputStream(input)){
            in.readFully(data);
            if(in.read()!=-1)throw new IOException("A figura deve ter exatamente 1024 bytes.");
        }
        boolean nonzero=false;
        for(byte b:data)if(b!=0){nonzero=true;break;}
        if(!nonzero)throw new IOException("Arquivo vazio/inválido.");
        return saveNew(a,name,data);
    }
    private static synchronized String saveNew(Activity a,String name,byte[] data)throws IOException{
        File dir=root(a);
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Pasta de figuras indisponível.");
        File dst=new File(dir,name+".dump");
        // Random suffix avoids collisions with files made by the native portal.
        if(dst.exists())dst=new File(dir,name+"-"+UUID.randomUUID().toString()+".dump");
        File tmp=File.createTempFile(".figure-",".tmp",dir);
        try {
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(data);out.getFD().sync();}
            Files.move(tmp.toPath(),dst.toPath());
        }finally{tmp.delete();}
        return dst.getName();
    }
}
