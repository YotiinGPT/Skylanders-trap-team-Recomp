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
    private final java.util.concurrent.atomic.AtomicBoolean exitRequested=new java.util.concurrent.atomic.AtomicBoolean(false);
    private final java.util.concurrent.atomic.AtomicBoolean watchdogStarted=new java.util.concurrent.atomic.AtomicBoolean(false);
    static native void nativeTouchState(boolean enabled,int buttons,int lt,int rt,int lx,int ly,int rx,int ry);
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        touchPad=new TouchPadView(this);
        addContentView(touchPad,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
        touchPad.clear();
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
        if(touchPad!=null)touchPad.clear();
        startExitWatchdog();
        Toast.makeText(this,"Encerrando jogo e salvando cache...",Toast.LENGTH_SHORT).show();
        // Keep the Android surface alive while the native close event runs.
        // Avoid waiting for Vulkan / SDL / guest threads on the Android UI thread.
        new Thread(()->{
            try{
                Log.i("Skylands","Explicit graceful quit requested");
                SDLActivity.nativeSendQuit();
            }catch(Throwable e){Log.e("Skylands","Native quit failed",e);}
        },"Skylands-quit-request").start();
    }
    @Override protected void onDestroy(){
        if(isFinishing()&&!isChangingConfigurations())startExitWatchdog();
        super.onDestroy();
    }
    @Override protected void onPause() {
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
                    out.getFD().sync();
                }
                Files.move(tmp.toPath(),new File(bootRoot,"default.xex").toPath(),
                    StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } finally { tmp.delete(); }
            Log.i("Skylands","ISO descriptor ready; only XEX boot cache prepared");
            super.main();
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
        File trap = new File(figures, "trap.dump");
        if (character != null && character.isFile() && character.length() == 1024)
            args.add("--portal_figure=" + character.getAbsolutePath());
        if (trap.isFile() && trap.length() == 1024)
            args.add("--portal_trap=" + trap.getAbsolutePath());
        return args.toArray(new String[0]);
    }
}
