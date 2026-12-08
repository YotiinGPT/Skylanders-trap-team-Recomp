package dev.skylands.nativeapp;

import android.util.Log;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.widget.Toast;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.io.File;
import java.util.ArrayList;
import org.libsdl.app.SDLActivity;

/** Private title build: SDL owns the Android window and runs the game entry point. */
public final class SkylandsActivity extends SDLActivity {
    private TouchPadView touchPad;
    private ThermalJournal thermalJournal;
    private DeviceMetrics deviceMetrics;
    private android.widget.TextView performanceHud;
    private final android.os.Handler hudHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private long lastHudWall, lastHudCpu;
    private final Runnable hudTick=new Runnable(){
        @Override public void run(){
            if(performanceHud==null || exitRequested.get())return;
            updatePerformanceHud();
            hudHandler.postDelayed(this,1000);
        }
    };
    private final java.util.concurrent.atomic.AtomicBoolean exitRequested=new java.util.concurrent.atomic.AtomicBoolean(false);
    private final java.util.concurrent.atomic.AtomicBoolean watchdogStarted=new java.util.concurrent.atomic.AtomicBoolean(false);
    static native double[] nativeFrameStats();
    static native void nativeBackgroundHold(boolean held);
    static native boolean nativeRequestGameClose();
    static double[] frameStats(){try{return nativeFrameStats();}catch(UnsatisfiedLinkError e){return null;}}
    private void holdBackground(boolean held){
        try{nativeBackgroundHold(held);}catch(UnsatisfiedLinkError e){Log.w("Skylands","Background hold not available");}
    }
    static native void nativeTouchState(boolean enabled,int buttons,int lt,int rt,int lx,int ly,int rx,int ry);
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(getIntent().getBooleanExtra("sustained_mode",true)){
            android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);
            if(pm!=null&&pm.isSustainedPerformanceModeSupported()){
                getWindow().setSustainedPerformanceMode(true);
                Log.i("Skylands","Android sustained performance mode requested");
            }else Log.i("Skylands","Sustained performance mode unavailable");
        }
        thermalJournal=new ThermalJournal(this);
        touchPad=new TouchPadView(this);
        addContentView(touchPad,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
        touchPad.clear();
        if(getIntent().getBooleanExtra("performance_hud",false)) {
            deviceMetrics=new DeviceMetrics(this);
            performanceHud=new android.widget.TextView(this);
            performanceHud.setTextColor(android.graphics.Color.WHITE);
            performanceHud.setTextSize(11);
            performanceHud.setTypeface(android.graphics.Typeface.MONOSPACE);
            performanceHud.setBackgroundColor(0xB0101620);
            int pad=Math.round(6*getResources().getDisplayMetrics().density);
            performanceHud.setPadding(pad,pad,pad,pad);
            performanceHud.setClickable(false);
            performanceHud.setFocusable(false);
            FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP|android.view.Gravity.CENTER_HORIZONTAL);
            // Keep the PORTAL and TOUCH buttons unobstructed at the top center.
            params.topMargin=Math.round(getResources().getDisplayMetrics().heightPixels*0.13f);
            addContentView(performanceHud,params);
            performanceHud.setText("Desempenho — coletando dados...");
        }
    }
    @Override protected void onResume(){
        holdBackground(false);
        super.onResume();
        if(thermalJournal!=null)thermalJournal.start();
        if(deviceMetrics!=null)deviceMetrics.start();
        if(performanceHud!=null){
            lastHudWall=0;lastHudCpu=0;
            hudHandler.removeCallbacks(hudTick);
            hudHandler.post(hudTick);
        }
    }
    private void updatePerformanceHud(){
        long wall=android.os.SystemClock.elapsedRealtime();
        long cpu=android.os.Process.getElapsedCpuTime();
        String cpuText="N/D";
        if(lastHudWall>0 && wall>lastHudWall && cpu>=lastHudCpu){
            double pct=100.0*(cpu-lastHudCpu)/(wall-lastHudWall)/
                Math.max(1,Runtime.getRuntime().availableProcessors());
            cpuText=String.format(java.util.Locale.ROOT,"%.1f%%",Math.min(100.0,pct));
        }
        lastHudWall=wall;lastHudCpu=cpu;
        String battery="N/D",batteryTemp="N/D",thermal="N/D";
        try {
            android.content.Intent b=registerReceiver(null,new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            if(b!=null){
                int level=b.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL,-1);
                int scale=b.getIntExtra(android.os.BatteryManager.EXTRA_SCALE,-1);
                int temp=b.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
                if(level>=0 && scale>0 && level<=scale)battery=Math.round(100f*level/scale)+"%";
                if(temp!=Integer.MIN_VALUE)batteryTemp=String.format(java.util.Locale.ROOT,"%.1f °C",temp/10f);
            }
            if(android.os.Build.VERSION.SDK_INT>=29){
                android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);
                if(pm!=null){
                    String[] states={"Normal","Leve","Moderado","Severo","Crítico","Emergência","Desligamento"};
                    int t=pm.getCurrentThermalStatus();
                    if(t>=0 && t<states.length)thermal=states[t];
                }
            }
        }catch(RuntimeException e){/* Missing data must stay unavailable. */}
        // Native VdSwap is guest cadence, not GPU execution time or displayed unique frames.
        double[] f=frameStats();
        String frame="FPS jogo N/D | Frametime N/D";
        if(f!=null&&f.length==4&&f[0]>=0){
            frame=f[0]==0?"FPS jogo 0 | sem novos frames":
                String.format(java.util.Locale.ROOT,"FPS jogo %.1f | %.1f ms (P95 %.1f)",f[0],f[1],f[2]);
        }
        performanceHud.setText(frame+"\nCPU jogo "+cpuText+" | Bateria "+battery+" / "+batteryTemp+" | "+thermal+"\n"+(deviceMetrics==null?"GPU/RAM N/D":deviceMetrics.text()));
    }
    @Override public void onBackPressed() {
        if(exitRequested.get())return;
        new android.app.AlertDialog.Builder(this).setTitle("Sair do jogo?")
            .setMessage("Salve seu progresso antes de sair. Se o motor não responder ao encerramento normal, somente o processo do jogo será fechado após 10 segundos.")
            .setNegativeButton("Continuar",null)
            .setPositiveButton("Sair",(dialog,which)->requestGameExit()).show();
    }
    @Override public void superOnBackPressed(){onBackPressed();}
    private void startExitWatchdog(){
        if(!watchdogStarted.compareAndSet(false,true))return;
        Thread watchdog=new Thread(()->{
            android.os.SystemClock.sleep(10000);
            // This Activity is isolated in :game. Never terminate the launcher process.
            if(android.os.Build.VERSION.SDK_INT>=28 &&
                android.app.Application.getProcessName().equals(getPackageName()+":game")){
                Log.w("Skylands","Game shutdown exceeded 10 seconds; closing isolated game process");
                android.os.Process.killProcess(android.os.Process.myPid());
            }
        },"Skylands-exit-watchdog");
        watchdog.setDaemon(true);watchdog.start();
    }
    private void requestGameExit(){
        if(!exitRequested.compareAndSet(false,true))return;
        holdBackground(false);
        if(touchPad!=null)touchPad.clear();
        startExitWatchdog();
        Toast.makeText(this,"Encerrando jogo e salvando cache...",Toast.LENGTH_SHORT).show();
        // Keep the Android surface alive while the native close event runs.
        // Avoid waiting for Vulkan / SDL / guest threads on the Android UI thread.
        new Thread(()->{
            try{
                Log.i("Skylands","Explicit graceful quit requested");
                try {
                    if(!nativeRequestGameClose()) {
                        Log.w("Skylands","Native SDL quit queue unavailable; watchdog will close isolated process");
                    }
                } catch(UnsatisfiedLinkError e) {
                    Log.e("Skylands","Missing native close implementation; watchdog will close isolated process",e);
                }
            }catch(Throwable e){Log.e("Skylands","Native quit failed",e);}
        },"Skylands-quit-request").start();
    }
    @Override protected void onStop(){
        if(!exitRequested.get()&&!isFinishing()&&getIntent().getBooleanExtra("pause_background",true))holdBackground(true);
        super.onStop();
    }
    @Override protected void onDestroy(){
        holdBackground(false);
        hudHandler.removeCallbacks(hudTick);
        if(thermalJournal!=null)thermalJournal.close();
        if(deviceMetrics!=null)deviceMetrics.close();
        if(!isChangingConfigurations())startExitWatchdog();
        super.onDestroy();
    }
    @Override protected void onPause() {
        hudHandler.removeCallbacks(hudTick);
        if(thermalJournal!=null)thermalJournal.stop();
        if(deviceMetrics!=null)deviceMetrics.stop();
        if(touchPad!=null)touchPad.clear();
        super.onPause();
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(!focused&&touchPad!=null)touchPad.clear();
    }
    private ParcelFileDescriptor discFd;
    private File bootRoot;
    private String driverCache="system";
    // SDL3 calls main() on its SDLMain thread, before nativeRunMain.
    // Keep the source FD alive until native main has returned.
    @Override protected void main() {
        Uri uri=getIntent().getData();
        try {
            driverCache=DriverManager.configure(this,getIntent().getStringExtra("driver_id"));
            Log.i("Skylands","Selected driver cache identity: "+driverCache);
            if(uri==null) { super.main(); return; }
            discFd=Objects.requireNonNull(getContentResolver().openFileDescriptor(uri,"r"),"ISO indisponível");
            if(discFd.getStatSize()<=0) throw new IOException("Selecione uma ISO local com acesso aleatório.");
            bootRoot=new File(getCacheDir(),"iso-boot");
            if(!bootRoot.isDirectory() && !bootRoot.mkdirs()) throw new IOException("Cache indisponível.");
            File tmp=File.createTempFile("xex-", ".tmp", bootRoot);
            try {
                try(ParcelFileDescriptor.AutoCloseInputStream stream=new ParcelFileDescriptor.AutoCloseInputStream(
                        ParcelFileDescriptor.dup(discFd.getFileDescriptor()));
                    FileOutputStream out=new FileOutputStream(tmp)) {
                    XdvdfsImage image=new XdvdfsImage(stream.getChannel());
                    String problem=image.validateTrapTeam();
                    if(problem!=null) throw new IOException(problem);
                    image.writeBootXex(out);
                    CollectionAssets.prepare(image,bootRoot);
                    out.getFD().sync();
                }
                Files.move(tmp.toPath(),new File(bootRoot,"default.xex").toPath(),
                    StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } finally { tmp.delete(); }
            Log.i("Skylands","ISO descriptor ready; only XEX boot cache prepared");
            Log.i("Skylands","Stability 0.4.5: entering native game");
            super.main();
            Log.i("Skylands","Stability 0.4.5: native game returned");
        } catch(Exception error) {
            Log.e("Skylands","ISO startup failed",error);
            runOnUiThread(() -> Toast.makeText(this,"Erro ao iniciar: "+error.getMessage(),Toast.LENGTH_LONG).show());
        } finally {
            if(discFd!=null) {
                try { discFd.close(); } catch(IOException e) { Log.w("Skylands","ISO close",e); }
                discFd=null;
            }
        }
    }
    @Override protected String[] getLibraries() {
        Log.i("Skylands", "SDL loading native game libraries");
        return new String[]{"c++_shared", "rexruntime", "trapteamrecompiled"};
    }

    @Override protected String[] getArguments() {
        File root = getExternalFilesDir(null);
        if (root == null) root = getFilesDir();
        ArrayList<String> args = new ArrayList<>();
        args.add("--game_data_root=" + (bootRoot==null?new File(root,"game"):bootRoot).getAbsolutePath());
        if(discFd!=null) args.add("--skylands_iso_path=/proc/self/fd/"+discFd.getFd());
        args.add("--config_file=" + new File(root,"trapteamrecomp.toml").getAbsolutePath());
        args.add("--user_data_root=" + new File(root, "saves").getAbsolutePath());
        args.add("--cache_root=" + new File(root, "cache/drivers/"+driverCache).getAbsolutePath());
        args.add("--log_file=" + new File(root, "skylands.log").getAbsolutePath());
        args.add("--gpu_plugin=xenos");
        args.add("--gpu_backend=vulkan");
        args.add("--frame_rate_limit=30");
        args.add("--audio_maxqframes="+(getIntent().getBooleanExtra("audio_buffer",true)?12:8));
        // Independent A/B options, confirmed CVars in the pinned SDK.
        boolean limitWorkers=getIntent().getBooleanExtra("limit_shader_workers",true);
        boolean lightOutput=getIntent().getBooleanExtra("light_presentation",true);
        if(limitWorkers)args.add("--vulkan_pipeline_creation_threads=2");
        args.add("--skylands_upload_free_mb="+(getIntent().getBooleanExtra("trim_upload_buffers",true)?16:0));
        if(lightOutput){
            args.add("--present_effect=bilinear");
            args.add("--present_dither=false");
        }
        Log.i("Skylands","Performance options: workers="+(limitWorkers?"2":"config/default")+
            " presentation="+(lightOutput?"bilinear, no dither":"config/default"));
        Log.i("Skylands", "Starting native entry with game root " + new File(root, "game"));
        args.add("--portal_mode=software");
        args.add("--guide_button=true");
        args.add("--portal_menu_open_buttons=guide,back+start,hold_back");
        File figures = new File(root, "Figures");
        figures.mkdirs();
        args.add("--portal_figures_dir=" + figures.getAbsolutePath());
        File character = null;
        try {character=FigureLibrary.resolve(this,getIntent().getStringExtra("startup_figure"));}
        catch(IOException e){Log.w("Skylands","Selected figure unavailable",e);}
        File trap=null;
        try {trap=FigureLibrary.resolve(this,getIntent().getStringExtra("startup_trap"));}
        catch(IOException e){Log.w("Skylands","Selected trap unavailable",e);}
        if(character!=null){
            try{
                int id=FigureCatalog.id(character);
                if(id>=2000&&id<=2015){
                    File bottom=FigureLibrary.resolve(this,getIntent().getStringExtra("startup_bottom"));
                    if(bottom!=null&&FigureCatalog.lowerHalf(FigureCatalog.id(bottom))){
                        args.add("--portal_figure="+character.getAbsolutePath());
                        args.add("--portal_swap_bottom="+bottom.getAbsolutePath());
                    }else Log.w("Skylands","SWAP pair incomplete; choose in PORTAL menu");
                }else if(!FigureCatalog.lowerHalf(id)&&!FigureCatalog.isTrap(character))
                    args.add("--portal_figure="+character.getAbsolutePath());
            }catch(IOException e){Log.w("Skylands","Startup figure unreadable",e);}
        }
        if (FigureCatalog.isTrap(trap))
            args.add("--portal_trap=" + trap.getAbsolutePath());
        return args.toArray(new String[0]);
    }
}
