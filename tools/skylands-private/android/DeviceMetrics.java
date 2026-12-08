package dev.skylands.nativeapp;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.os.Debug;
import android.os.SystemClock;
import java.io.*;
import java.util.Locale;
import java.util.concurrent.*;
/** Optional, read-only sensors. No root, chmod, thermal service changes or guessed temperatures. */
final class DeviceMetrics {
    private final Activity a;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r->{
        Thread t=new Thread(r,"Skylands-metrics");t.setDaemon(true);return t;
    });
    private ScheduledFuture<?> task;
    private volatile String text="GPU N/D | CPU/GPU °C N/D | RAM N/D";
    private long oldBusy=-1,oldTotal=-1;
    DeviceMetrics(Activity activity){a=activity;}
    synchronized void start(){if(task==null&&!worker.isShutdown())task=worker.scheduleWithFixedDelay(this::sample,0,3,TimeUnit.SECONDS);}
    synchronized void stop(){if(task!=null){task.cancel(false);task=null;}}
    synchronized void close(){stop();worker.shutdown();}
    String text(){return text;}
    private static String read(File f){
        try(BufferedReader r=new BufferedReader(new FileReader(f))){String s=r.readLine();return s==null||s.length()>256?"":s.trim();}
        catch(Exception ignored){return "";}
    }
    private String gpu(){
        File root=new File("/sys/class/kgsl/kgsl-3d0");
        String pct=read(new File(root,"gpu_busy_percentage")).replace("%","").trim();
        try{double d=Double.parseDouble(pct);if(d>=0&&d<=100)return String.format(Locale.ROOT,"%.0f%%",d);}catch(Exception ignored){}
        // KGSL gpubusy is a pair of busy/total counters, if the kernel exposes it.
        String[] pair=read(new File(root,"gpubusy")).split("\\s+");
        if(pair.length==2)try{
            long b=Long.parseLong(pair[0]),t=Long.parseLong(pair[1]);
            if(t>0&&b>=0&&b<=t)return String.format(Locale.ROOT,"%.0f%%",100.0*b/t);
        }catch(Exception ignored){}
        return "N/D";
    }
    private static double temperature(String s){
        try{
            double v=Double.parseDouble(s);
            if(Math.abs(v)>=1000)v/=1000.0;
            return v>=0&&v<=130?v:Double.NaN;
        }catch(Exception e){return Double.NaN;}
    }
    private void sample(){
        try{
            double cpu=Double.NaN,gpu=Double.NaN;
            File[] zones=new File("/sys/class/thermal").listFiles((d,n)->n.startsWith("thermal_zone"));
            if(zones!=null)for(File z:zones){
                String type=read(new File(z,"type")).toLowerCase(Locale.ROOT);
                if(!(type.matches(".*(cpu|gpu|gpuss|kgsl).*")))continue;
                double t=temperature(read(new File(z,"temp")));if(Double.isNaN(t))continue;
                if(type.contains("gpu")||type.contains("kgsl"))gpu=Double.isNaN(gpu)?t:Math.max(gpu,t);
                else if(type.contains("cpu"))cpu=Double.isNaN(cpu)?t:Math.max(cpu,t);
            }
            ActivityManager m=(ActivityManager)a.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();if(m!=null)m.getMemoryInfo(info);
            text="GPU "+gpu()+" | CPU "+fmt(cpu)+" | GPU "+fmt(gpu)+"\nRAM jogo PSS "+(Debug.getPss()/1024)+" MB | Livre "+(m==null?"N/D":info.availMem/(1024*1024)+" MB");
        }catch(Exception ignored){text="GPU N/D | CPU/GPU °C N/D | RAM N/D";}
    }
    private static String fmt(double v){return Double.isNaN(v)?"N/D":String.format(Locale.ROOT,"%.1f°C",v);}
}
