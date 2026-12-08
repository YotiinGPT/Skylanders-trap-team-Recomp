package dev.skylands.nativeapp;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.content.SharedPreferences;
import android.os.Process;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.*;

/** Explicit user-requested diagnostic snapshot; no game, save, figure or key files. */
final class DiagnosticBundle {
    static final String[] LOGS={"skylands.log","skylands-perf-last.txt","skylands-perf-history.txt","skylands-exit.txt","skylands-crash.txt"};
    private static final int MAX_LOG=4*1024*1024, MAX_SMALL=256*1024;
    static File directory(Context c){return new File(c.getCacheDir(),"diagnostic-share");}
    static boolean allowed(String name){return name!=null&&name.matches("Skylands-logs-[0-9]{13}-[a-f0-9-]{36}\\.zip");}
    private static String clean(String s){
        // Keep diagnostic tokens and source locations, omit common private URI/path values.
        return s.replaceAll("(?i)content://[^\\s\"']+","[URI omitida]")
            .replaceAll("(?i)(?:/storage/emulated/[0-9]+|/sdcard|/data/user/[0-9]+|/data/data)/[^\\r\\n\"']+","[caminho local omitido]")
            .replaceAll("(?im)((?:password|passwd|token|secret|api[_-]?key)\\s*[:=]\\s*)\\S+","$1[omitido]");
    }
    private static void entry(ZipOutputStream z,String name,String text)throws IOException{
        z.putNextEntry(new ZipEntry(name));z.write(clean(text).getBytes(StandardCharsets.UTF_8));z.closeEntry();
    }
    private static String tail(File f,int limit)throws IOException{
        try(RandomAccessFile in=new RandomAccessFile(f,"r")){
            long len=in.length();int n=(int)Math.min(len,limit);byte[] bytes=new byte[n];
            in.seek(len-n);in.readFully(bytes);
            return (len>n?"[Início omitido; últimos "+n+" bytes]\n":"")+new String(bytes,StandardCharsets.UTF_8);
        }
    }
    private static String logcat(){
        java.lang.Process p=null;
        try{
            p=new ProcessBuilder("logcat","-d","-t","2500","--uid="+Process.myUid(),"-v","threadtime","Skylands:V","SkylandsPerf:V","AndroidRuntime:E","SDL:V","libc:F","AudioTrack:W","AAudio:W","*:S").redirectErrorStream(true).start();
            final java.lang.Process child=p;
            Thread timeout=new Thread(()->{try{if(!child.waitFor(5,TimeUnit.SECONDS))child.destroyForcibly();}catch(InterruptedException e){child.destroyForcibly();}},"Skylands-logcat-timeout");
            timeout.setDaemon(true);timeout.start();
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=p.getInputStream()){
                byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1){int take=Math.min(n,MAX_SMALL-out.size());if(take>0)out.write(b,0,take);if(out.size()>=MAX_SMALL){p.destroyForcibly();break;}}
            }
            return "# Logcat limitado ao UID do aplicativo e tags de diagnóstico; pode estar indisponível ou incompleto.\n"+new String(out.toByteArray(),StandardCharsets.UTF_8);
        }catch(Exception e){return "Logcat indisponível: "+e.getClass().getSimpleName();}
        finally{if(p!=null)p.destroy();}
    }
    static File make(Activity a, String note, boolean includeLogcat)throws IOException{
        File dir=directory(a);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cache indisponível");
        File[] old=dir.listFiles(f->allowed(f.getName()));
        if(old!=null){
            Arrays.sort(old,Comparator.comparingLong(File::lastModified).reversed());
            for(int i=0;i<old.length;i++)if(i>=2||System.currentTimeMillis()-old[i].lastModified()>86400000L)old[i].delete();
        }
        File out=new File(dir,"Skylands-logs-"+System.currentTimeMillis()+"-"+UUID.randomUUID()+".zip");
        File root=LauncherActivity.root(a).getCanonicalFile();
        StringBuilder summary=new StringBuilder("Skylands Native — diagnóstico\nData UTC: "+new Date()+"\n");
        try{
            android.content.pm.PackageInfo info=a.getPackageManager().getPackageInfo(a.getPackageName(),0);
            summary.append("Versão: ").append(info.versionName).append(" (").append(info.getLongVersionCode()).append(")\n");
        }catch(Exception ignored){}
        summary.append("Dispositivo: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            .append("\nAndroid: ").append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT)
            .append("\nABIs: ").append(Arrays.toString(Build.SUPPORTED_ABIS))
            .append("\nCPUs lógicas: ").append(Runtime.getRuntime().availableProcessors())
            .append("\nDriver selecionado: ").append(DriverManager.selected(a))
            .append("\nEspaço livre MiB: ").append(root.getUsableSpace()/(1024*1024)).append('\n');
        SharedPreferences prefs=a.getPreferences(Context.MODE_PRIVATE);
        for(String k:new String[]{"performance_hud","limit_shader_workers" ,"light_presentation","trim_upload_buffers","pause_background","audio_buffer","sustained_mode"})
            summary.append(k).append(": ").append(prefs.getBoolean(k,!k.equals("performance_hud"))).append('\n');
        summary.append("Origem: ").append(prefs.contains("iso_uri")?"ISO":"pasta extraída").append("\n");
        summary.append("Relato: ").append(note==null?"":note.substring(0,Math.min(2000,note.length()))).append("\n\nArquivos:\n");
        try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))){
            for(String name:LOGS){
                File f=new File(root,name);
                try{
                    if(!f.isFile()||!f.getCanonicalFile().getParentFile().equals(root)){summary.append(name).append(": ausente\n");continue;}
                    int limit=name.equals("skylands.log")?MAX_LOG:MAX_SMALL;
                    entry(z,name,tail(f,limit));summary.append(name).append(": incluído (origem ").append(f.length()).append(" bytes)\n");
                }catch(IOException e){summary.append(name).append(": não lido\n");}
            }
            if(includeLogcat)entry(z,"logcat.txt",logcat());
            if(Build.VERSION.SDK_INT>=30){
                try{
                    ActivityManager am=a.getSystemService(ActivityManager.class);
                    if(am!=null){
                        List<ApplicationExitInfo> exits=am.getHistoricalProcessExitReasons(a.getPackageName(),0,8);
                        summary.append("\nÚltimas saídas dos processos do app:\n");
                        int i=0;
                        for(ApplicationExitInfo e:exits){
                            summary.append(e.getProcessName()).append(" reason=").append(e.getReason()).append(" status=").append(e.getStatus()).append(" time=").append(e.getTimestamp()).append(" pssKiB=").append(e.getPss()).append(" rssKiB=").append(e.getRss()).append('\n');
                            // Only ANR traces, not binary tombstones or unrelated process data.
                            if(e.getReason()==ApplicationExitInfo.REASON_ANR&&i<2){
                                try(InputStream in=e.getTraceInputStream()){
                                    if(in!=null){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while(b.size()<MAX_SMALL&&(n=in.read(buf,0,Math.min(buf.length,MAX_SMALL-b.size())))>0)b.write(buf,0,n);entry(z,"anr-"+(++i)+".txt",new String(b.toByteArray(),StandardCharsets.UTF_8));}
                                }catch(Exception ignored){}
                            }
                        }
                    }
                }catch(Exception e){summary.append("Histórico de saídas indisponível.\n");}
            }
            summary.append("\nSem ISO, saves, figuras, chaves ou configurações completas. Redação de caminhos/segredos é best effort; revise antes de compartilhar.\n");
            entry(z,"summary.txt",summary.toString());
        }catch(IOException|RuntimeException e){out.delete();throw e;}
        return out;
    }
}
