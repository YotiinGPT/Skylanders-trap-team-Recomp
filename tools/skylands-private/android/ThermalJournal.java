package dev.skylands.nativeapp;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Debug;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.AtomicFile;
import android.util.Log;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Low-frequency, bounded last-known state for diagnosing a killed/rebooted device.
 *  No root, no CPU/GPU clock or power overrides. All sampling/IO off the UI thread.
 */
final class ThermalJournal {
    private final Activity activity;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r->{
        Thread t=new Thread(r,"Skylands-thermal-journal");t.setDaemon(true);return t;
    });
    private ScheduledFuture<?> task;
    private boolean warned;
    private long lastCpu=-1,lastWall=-1;
    private final AtomicFile file,historyFile;
    private final java.util.ArrayDeque<String> history=new java.util.ArrayDeque<>();
    ThermalJournal(Activity a){
        activity=a;File root=a.getExternalFilesDir(null);
        if(root==null)root=a.getFilesDir();
        file=new AtomicFile(new File(root,"skylands-perf-last.txt"));
        historyFile=new AtomicFile(new File(root,"skylands-perf-history.txt"));
    }
    synchronized void start(){
        if(worker.isShutdown()||task!=null)return;
        task=worker.scheduleWithFixedDelay(this::sample,0,10,TimeUnit.SECONDS);
    }
    synchronized void stop(){if(task!=null){task.cancel(false);task=null;}}
    synchronized void close(){stop();worker.shutdown();}
    private void sample(){
        try{
            long wall=SystemClock.elapsedRealtime(),cpu=android.os.Process.getElapsedCpuTime();
            double cores=lastWall>=0&&wall>lastWall&&cpu>=lastCpu?(double)(cpu-lastCpu)/(wall-lastWall):-1;
            lastWall=wall;lastCpu=cpu;
            ActivityManager am=(ActivityManager)activity.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mem=new ActivityManager.MemoryInfo();
            if(am!=null)am.getMemoryInfo(mem);
            Intent b=activity.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int battery=b==null?Integer.MIN_VALUE:b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
            PowerManager pm=(PowerManager)activity.getSystemService(Context.POWER_SERVICE);
            int thermal=Build.VERSION.SDK_INT>=29&&pm!=null?pm.getCurrentThermalStatus():-1;
            float headroom=Build.VERSION.SDK_INT>=30&&pm!=null?pm.getThermalHeadroom(10):Float.NaN;
            String msg=String.format(Locale.ROOT,
                "wall_ms=%d uptime_ms=%d pid=%d cpu_core_equivalent=%s pss_kib=%d available_ram_mib=%s low_memory=%s battery_c=%s thermal_status=%s thermal_headroom_10s=%s\n",
                System.currentTimeMillis(),wall,android.os.Process.myPid(),
                cores<0?"N/D":String.format(Locale.ROOT,"%.2f",cores),Debug.getPss(),
                am==null?"N/D":Long.toString(mem.availMem/(1024*1024)),
                am==null?"N/D":Boolean.toString(mem.lowMemory),
                battery==Integer.MIN_VALUE?"N/D":String.format(Locale.ROOT,"%.1f",battery/10f),
                thermal<0?"N/D":Integer.toString(thermal),
                Float.isNaN(headroom)?"N/D":String.format(Locale.ROOT,"%.2f",headroom));
            BatteryManager bm=(BatteryManager)activity.getSystemService(Context.BATTERY_SERVICE);
            int current=bm==null?Integer.MIN_VALUE:bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            int voltage=b==null?-1:b.getIntExtra(BatteryManager.EXTRA_VOLTAGE,-1);
            int level=b==null?-1:b.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
            int scale=b==null?-1:b.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
            msg+=String.format(Locale.ROOT,"battery_percent=%s battery_current_ua=%s battery_voltage_mv=%s battery_signed_power_w=%s\n",
                level>=0&&scale>0?String.format(Locale.ROOT,"%.1f",100.0*level/scale):"N/D",
                current!=Integer.MIN_VALUE?Integer.toString(current):"N/D",voltage>0?Integer.toString(voltage):"N/D",
                current!=Integer.MIN_VALUE&&voltage>0?String.format(Locale.ROOT,"%.3f",(double)current*voltage/1e9):"N/D");
            double[] frames=SkylandsActivity.frameStats();
            if(frames!=null&&frames.length==4)
                msg+=String.format(Locale.ROOT,"guest_fps=%.2f guest_avg_ms=%.2f guest_p95_ms=%.2f last_swap_age_ms=%.2f (-1 unavailable)\n",frames[0],frames[1],frames[2],frames[3]);
            FileOutputStream out=null;
            try{out=file.startWrite();out.write(msg.getBytes(StandardCharsets.UTF_8));file.finishWrite(out);out=null;}
            catch(Exception e){if(out!=null)file.failWrite(out);Log.w("Skylands","Thermal journal write failed",e);}
            history.addLast(msg);
            while(history.size()>30)history.removeFirst();
            FileOutputStream historyOut=null;
            try{
                historyOut=historyFile.startWrite();
                for(String sample:history)historyOut.write(sample.getBytes(StandardCharsets.UTF_8));
                historyFile.finishWrite(historyOut);historyOut=null;
            }catch(Exception e){if(historyOut!=null)historyFile.failWrite(historyOut);Log.w("Skylands","Performance history write failed",e);}
            Log.i("SkylandsPerf",msg.trim());
            if(thermal>=3&&!warned){
                warned=true;
                activity.runOnUiThread(()->{
                    if(!activity.isFinishing()&&!activity.isDestroyed())
                        Toast.makeText(activity,"Temperatura elevada: salve e encerre o jogo. Deixe o celular esfriar.",Toast.LENGTH_LONG).show();
                });
            }else if(thermal>=0&&thermal<2)warned=false;
        }catch(Exception e){Log.w("Skylands","Telemetry unavailable",e);}
    }
}
