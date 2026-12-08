package dev.skylands.nativeapp;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.graphics.Color;
import android.widget.*;
import android.view.View;
import android.util.Log;
import java.io.*;
import java.security.MessageDigest;
import java.util.Locale;

/** Launcher must never load SDL or native libraries. */
public final class LauncherActivity extends Activity {
    private TextView status;
    private Button play, refresh;
    private boolean checking;
    static File root(Activity a) {
        File f = a.getExternalFilesDir(null);
        return f == null ? a.getFilesDir() : f;
    }
    static String validate(File disc) throws Exception {
        File xex = new File(disc, "default.xex");
        if (!xex.isFile()) return "Falta default.xex na pasta do jogo.";
        if (xex.length() != 9252864L) return "default.xex: tamanho incompatível.";
        if (!new File(disc, "level/title.arc").isFile())
            return "Faltam arquivos do disco (level/title.arc). Extraia o disco completo.";
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(xex)) {
            byte[] buf = new byte[65536]; int n;
            while ((n = in.read(buf)) != -1) sha.update(buf, 0, n);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : sha.digest()) hex.append(String.format(Locale.ROOT, "%02x", b & 255));
        String hash = hex.toString();
        if (!hash.equals("f1d2373e4507e21cc371e6f22d02e909602a1b5bc4704896c3c099cc64002a35") &&
            !hash.equals("81459e26a7663697d2979e9340c399b5e564d76f23adc255bc76b5fdaae4342f"))
            return "default.xex incompatível com esta recompilação.";
        return null; // Native verifier and asset checks still run at boot.
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        body.setPadding(pad,pad,pad,pad);
        body.setBackgroundColor(Color.rgb(20,24,31));
        TextView title = new TextView(this);
        title.setText("Skylands"); title.setTextSize(32); title.setTextColor(Color.WHITE);
        body.addView(title);
        TextView sub = new TextView(this);
        sub.setText("Trap Team • Xbox 360 • Android ARM64");
        sub.setTextColor(Color.LTGRAY); body.addView(sub);
        status = new TextView(this); status.setTextSize(16); status.setTextColor(Color.WHITE);
        status.setTextIsSelectable(true); status.setPadding(0,pad,0,pad); body.addView(status);
        play = new Button(this); play.setText("Iniciar jogo"); play.setEnabled(false);
        play.setOnClickListener(v -> check(true)); body.addView(play);
        refresh = new Button(this); refresh.setText("Verificar arquivos");
        refresh.setOnClickListener(v -> check(false)); body.addView(refresh);
        TextView info = new TextView(this); info.setTextColor(Color.LTGRAY);
        info.setText("Nesta versão, copie o conteúdo completo do disco Xbox 360 já extraído para:\n" +
            new File(root(this), "game").getAbsolutePath() +
            "\n\nO importador ISO/SAF ainda não está incluído. Nenhum arquivo do jogo é fornecido.");
        info.setTextIsSelectable(true); body.addView(info);
        ScrollView scroll = new ScrollView(this); scroll.addView(body); setContentView(scroll);
        Log.i("Skylands", "Launcher ready; SDL not loaded");
        check(false);
    }
    private void check(boolean launch) {
        if (checking) return;
        checking = true; play.setEnabled(false); refresh.setEnabled(false);
        status.setText("Verificando disco...");
        File disc = new File(root(this), "game");
        new Thread(() -> {
            String failure;
            try {
                if (!disc.isDirectory() && !disc.mkdirs()) failure = "Não foi possível criar a pasta do jogo.";
                else failure = validate(disc);
            } catch (Exception e) { Log.e("Skylands", "Disc validation failed", e); failure = e.toString(); }
            final String result = failure;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                checking = false; refresh.setEnabled(true);
                play.setEnabled(result == null);
                status.setText(result == null ? "XEX e arquivo de título reconhecidos. Pronto para tentar iniciar." : result);
                Log.i("Skylands", result == null ? "Disc preflight passed" : result);
                if (launch && result == null) {
                    try { startActivity(new Intent(this, SkylandsActivity.class)); }
                    catch (RuntimeException e) {
                        Log.e("Skylands", "Could not start game activity", e);
                        status.setText("Falha ao abrir o jogo: " + e);
                    }
                }
            });
        }, "Skylands-disc-check").start();
    }
}
