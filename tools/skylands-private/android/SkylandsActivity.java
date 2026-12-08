package dev.skylands.nativeapp;

import android.util.Log;
import java.io.File;
import java.util.ArrayList;
import org.libsdl.app.SDLActivity;

/** Private title build: SDL owns the Android window and runs the game entry point. */
public final class SkylandsActivity extends SDLActivity {
    @Override protected String[] getLibraries() {
        Log.i("Skylands", "SDL loading native game libraries");
        return new String[]{"c++_shared", "rexruntime", "trapteamrecompiled"};
    }

    @Override protected String[] getArguments() {
        File root = getExternalFilesDir(null);
        if (root == null) root = getFilesDir();
        ArrayList<String> args = new ArrayList<>();
        args.add("--game_data_root=" + new File(root, "game").getAbsolutePath());
        args.add("--user_data_root=" + new File(root, "saves").getAbsolutePath());
        args.add("--cache_root=" + new File(root, "cache").getAbsolutePath());
        args.add("--log_file=" + new File(root, "skylands.log").getAbsolutePath());
        args.add("--gpu_plugin=xenos");
        args.add("--gpu_backend=vulkan");
        args.add("--frame_rate_limit=30");
        Log.i("Skylands", "Starting native entry with game root " + new File(root, "game"));
        args.add("--portal_mode=software");
        File figures = new File(root, "Figures");
        figures.mkdirs();
        args.add("--portal_figures_dir=" + figures.getAbsolutePath());
        File character = new File(figures, "starter.dump");
        File trap = new File(figures, "trap.dump");
        if (character.isFile() && character.length() == 1024)
            args.add("--portal_figure=" + character.getAbsolutePath());
        if (trap.isFile() && trap.length() == 1024)
            args.add("--portal_trap=" + trap.getAbsolutePath());
        return args.toArray(new String[0]);
    }
}
