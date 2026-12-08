package dev.skylands.nativeapp;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.net.Uri;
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
    private Button play, refresh, selectIso, useFolder;
    private static final int PICK_ISO=101, PICK_DRIVER=102, PICK_FIGURE=103;
    private Button driverButton,figureButton;
    private boolean importing;
    private FrameLayout pages;
    private ScrollView homePage;
    private FigureCatalogView catalogPage;
    private CheckBox performanceHud,limitShaderWorkers,lightPresentation,trimUploadBuffers,pauseBackground;
    private Uri isoUri;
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
        String saved=getPreferences(MODE_PRIVATE).getString("iso_uri",null);
        if(saved!=null) isoUri=Uri.parse(saved);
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
        selectIso=new Button(this); selectIso.setText("Selecionar ISO original");
        selectIso.setOnClickListener(v -> {
            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            picker.addCategory(Intent.CATEGORY_OPENABLE);
            picker.setType("*/*");
            picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(picker,PICK_ISO);
        }); body.addView(selectIso);
        useFolder=new Button(this); useFolder.setText("Usar pasta extraída (opcional)");
        useFolder.setOnClickListener(v -> {
            isoUri=null;
            getPreferences(MODE_PRIVATE).edit().remove("iso_uri").apply();
            check(false);
        }); body.addView(useFolder);
        driverButton=new Button(this);
        updateDriverLabel();
        driverButton.setOnClickListener(v -> chooseDriver());
        body.addView(driverButton);
        figureButton=new Button(this);updateFigureLabel();
        figureButton.setOnClickListener(v->showCatalog());body.addView(figureButton);
        performanceHud=new CheckBox(this);
        performanceHud.setText("Painel de desempenho durante o jogo (experimental)");
        performanceHud.setTextColor(Color.WHITE);
        performanceHud.setChecked(getPreferences(MODE_PRIVATE).getBoolean("performance_hud",false));
        performanceHud.setOnCheckedChangeListener((button,enabled)->getPreferences(MODE_PRIVATE).edit().putBoolean("performance_hud",enabled).apply());
        body.addView(performanceHud);
        limitShaderWorkers=new CheckBox(this);
        limitShaderWorkers.setText("Limitar compiladores Vulkan a 2 (experimental)");
        limitShaderWorkers.setTextColor(Color.WHITE);
        limitShaderWorkers.setChecked(getPreferences(MODE_PRIVATE).getBoolean("limit_shader_workers",true));
        limitShaderWorkers.setOnCheckedChangeListener((button,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("limit_shader_workers",on).apply());
        body.addView(limitShaderWorkers);
        lightPresentation=new CheckBox(this);
        lightPresentation.setText("Saída leve: bilinear, sem dithering (experimental)");
        lightPresentation.setTextColor(Color.WHITE);
        lightPresentation.setChecked(getPreferences(MODE_PRIVATE).getBoolean("light_presentation",true));
        lightPresentation.setOnCheckedChangeListener((button,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("light_presentation",on).apply());
        body.addView(lightPresentation);
        trimUploadBuffers=new CheckBox(this);
        trimUploadBuffers.setText("Memória: liberar buffers Vulkan ociosos (experimental)");
        trimUploadBuffers.setTextColor(Color.WHITE);
        trimUploadBuffers.setChecked(getPreferences(MODE_PRIVATE).getBoolean("trim_upload_buffers",true));
        trimUploadBuffers.setOnCheckedChangeListener((v,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("trim_upload_buffers",on).apply());
        body.addView(trimUploadBuffers);
        pauseBackground=new CheckBox(this);
        pauseBackground.setText("Pausar frames em segundo plano (experimental)");
        pauseBackground.setTextColor(Color.WHITE);
        pauseBackground.setChecked(getPreferences(MODE_PRIVATE).getBoolean("pause_background",true));
        pauseBackground.setOnCheckedChangeListener((v,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("pause_background",on).apply());
        body.addView(pauseBackground);
        play = new Button(this); play.setText("Iniciar jogo"); play.setEnabled(false);
        play.setOnClickListener(v -> check(true)); body.addView(play);
        refresh = new Button(this); refresh.setText("Verificar arquivos");
        refresh.setOnClickListener(v -> check(false)); body.addView(refresh);
        TextView info = new TextView(this); info.setTextColor(Color.LTGRAY);
        info.setText("A ISO será montada somente para leitura. O XEX e até dois arquivos opcionais de imagens da coleção serão armazenados no cache privado. Não é necessário extrair o disco.\n\nPasta alternativa para discos já extraídos:\n" +
            new File(root(this), "game").getAbsolutePath());
        info.setTextIsSelectable(true); body.addView(info);
        homePage=new ScrollView(this); homePage.addView(body);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setBackgroundColor(0xff14181f);
        LinearLayout tabs=new LinearLayout(this);tabs.setOrientation(LinearLayout.HORIZONTAL);
        Button home=new Button(this);home.setText("Jogo");home.setOnClickListener(v->showHome());
        Button catalog=new Button(this);catalog.setText("Skylanders");catalog.setOnClickListener(v->showCatalog());
        tabs.addView(home,new LinearLayout.LayoutParams(0,pad*2,1));tabs.addView(catalog,new LinearLayout.LayoutParams(0,pad*2,1));
        layout.addView(tabs);pages=new FrameLayout(this);pages.addView(homePage,new FrameLayout.LayoutParams(-1,-1));
        layout.addView(pages,new LinearLayout.LayoutParams(-1,0,1));setContentView(layout);
        Log.i("Skylands", "Launcher ready; SDL not loaded");
        check(false);
    }
    private void updateFigureLabel(){
        String name=FigureLibrary.selected(this);
        figureButton.setText("Portal inicial: "+(name.isEmpty()?"Escolher no jogo":name));
    }
    private void showHome(){
        if(catalogPage!=null)catalogPage.setVisibility(View.GONE);
        homePage.setVisibility(View.VISIBLE);updateFigureLabel();
    }
    private void showCatalog(){
        if(catalogPage==null){
            catalogPage=new FigureCatalogView(this,this::pickFigure,this::updateFigureLabel);
            pages.addView(catalogPage,new FrameLayout.LayoutParams(-1,-1));
        }else catalogPage.refresh();
        homePage.setVisibility(View.GONE);catalogPage.setVisibility(View.VISIBLE);
    }
    private void pickFigure(){
        if(checking||importing)return;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);picker.setType("*/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(picker,PICK_FIGURE);
    }
    @Override public void onBackPressed(){
        if(catalogPage!=null&&catalogPage.getVisibility()==View.VISIBLE){showHome();return;}
        super.onBackPressed();
    }
    private void importFigure(Uri uri){
        if(checking||importing)return;
        importing=true;figureButton.setEnabled(false);play.setEnabled(false);
        new Thread(()->{
            String result;
            try {
                String name=FigureLibrary.importFigure(this,uri);
                File file=FigureLibrary.resolve(this,name);
                FigureCatalog.Entry entry=FigureCatalog.find(FigureCatalog.id(file));
                if(entry!=null){if(entry.trap())FigureLibrary.selectTrap(this,name);else if(entry.id<2000||entry.id>2015)FigureLibrary.select(this,name);}
                result="Figura importada: "+name;
            }catch(Exception e){Log.e("Skylands","Figure import",e);result="Falha ao importar figura: "+e.getMessage();}
            final String msg=result;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                importing=false;figureButton.setEnabled(true);updateFigureLabel();if(catalogPage!=null)catalogPage.refresh();
                Toast.makeText(this,msg,Toast.LENGTH_LONG).show();check(false);
            });
        },"Skylands-figure-import").start();
    }
    private void updateDriverLabel(){
        String id=DriverManager.selected(this),label="Sistema";
        if(!id.equals("system"))try{label=DriverManager.load(this,id).name;}catch(Exception e){label="Inválido — selecione Sistema";}
        driverButton.setText("Driver Vulkan: "+label);
    }
    private void chooseDriver(){
        if(checking||importing)return;
        java.util.ArrayList<DriverManager.Driver> drivers=DriverManager.list(this);
        java.util.ArrayList<String> labels=new java.util.ArrayList<>();
        labels.add("Driver do sistema");
        for(DriverManager.Driver d:drivers)labels.add(d.name);
        labels.add("Importar driver ZIP...");
        new android.app.AlertDialog.Builder(this).setTitle("Driver gráfico (experimental)")
            .setItems(labels.toArray(new String[0]),(dialog,which)->{
                if(which==labels.size()-1){
                    new android.app.AlertDialog.Builder(this).setTitle("Importar código nativo")
                        .setMessage("Drivers ZIP contêm bibliotecas executáveis. Use somente arquivos de fontes confiáveis. A verificação ARM64 não comprova a segurança ou compatibilidade. O driver do sistema continua disponível.")
                        .setNegativeButton("Cancelar",null).setPositiveButton("Selecionar ZIP",(d,w)->{
                            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                            picker.addCategory(Intent.CATEGORY_OPENABLE);picker.setType("*/*");
                            startActivityForResult(picker,PICK_DRIVER);
                        }).show();
                }else{
                    DriverManager.select(this,which==0?"system":drivers.get(which-1).id);
                    updateDriverLabel();
                }
            }).show();
    }
    private void importDriver(Uri uri){
        if(checking||importing)return;
        importing=true;driverButton.setEnabled(false);play.setEnabled(false);
        new Thread(()->{
            String result;
            try{
                DriverManager.Driver d=DriverManager.install(this,uri);
                DriverManager.select(this,d.id);
                result="Driver instalado: "+d.name;
            }catch(Exception e){Log.e("Skylands","Driver import",e);result="Falha ao importar: "+e.getMessage();}
            final String msg=result;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                importing=false;driverButton.setEnabled(true);updateDriverLabel();
                Toast.makeText(this,msg,Toast.LENGTH_LONG).show();check(false);
            });
        },"Skylands-driver-import").start();
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if(request==PICK_FIGURE){if(result==RESULT_OK&&data!=null&&data.getData()!=null)importFigure(data.getData());return;}
        if(request==PICK_DRIVER){if(result==RESULT_OK&&data!=null&&data.getData()!=null)importDriver(data.getData());return;}
        if(request!=PICK_ISO || result!=RESULT_OK || data==null || data.getData()==null) return;
        Uri uri=data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch(SecurityException e) {
            status.setText("O provedor não permite manter acesso à ISO. Selecione um arquivo local.");
            return;
        }
        isoUri=uri;
        getPreferences(MODE_PRIVATE).edit().putString("iso_uri",uri.toString()).apply();
        check(false);
    }
    private void check(boolean launch) {
        if (checking||importing) return;
        checking = true; play.setEnabled(false); refresh.setEnabled(false); selectIso.setEnabled(false); useFolder.setEnabled(false);
        final Uri selected=isoUri;
        driverButton.setEnabled(false);figureButton.setEnabled(false);
        status.setText("Verificando disco...");
        File disc = new File(root(this), "game");
        new Thread(() -> {
            String failure;
            try {
                if (selected!=null) {
                    try (ParcelFileDescriptor.AutoCloseInputStream in = new ParcelFileDescriptor.AutoCloseInputStream(java.util.Objects.requireNonNull(getContentResolver().openFileDescriptor(selected,"r")))) {
                        failure=new XdvdfsImage(in.getChannel()).validateTrapTeam();
                    }
                } else if (!disc.isDirectory() && !disc.mkdirs()) failure = "Não foi possível criar a pasta do jogo.";
                else failure = validate(disc);
            } catch (Exception e) { Log.e("Skylands", "Disc validation failed", e); failure = e.toString(); }
            final String result = failure;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                checking = false; refresh.setEnabled(true); selectIso.setEnabled(true); useFolder.setEnabled(true); driverButton.setEnabled(true);figureButton.setEnabled(true);
                play.setEnabled(result == null);
                status.setText(result == null ? (selected!=null ? "ISO reconhecida. Pronto para tentar iniciar o jogo (montagem experimental)." : "XEX e arquivo de título reconhecidos. Pronto para tentar iniciar.") : result);
                Log.i("Skylands", result == null ? "Disc preflight passed" : result);
                if (launch && result == null) {
                    try {
                        Intent game=new Intent(this,SkylandsActivity.class);
                        game.putExtra("performance_hud",performanceHud.isChecked());
                        game.putExtra("limit_shader_workers",limitShaderWorkers.isChecked());
                        game.putExtra("light_presentation",lightPresentation.isChecked());
                        game.putExtra("trim_upload_buffers",trimUploadBuffers.isChecked());
                        game.putExtra("pause_background",pauseBackground.isChecked());
                        game.putExtra("driver_id",DriverManager.selected(this));
                        game.putExtra("startup_figure",FigureLibrary.selected(this));
                        game.putExtra("startup_trap",FigureLibrary.selectedTrap(this));
                        game.putExtra("startup_bottom",FigureLibrary.selectedBottom(this));
                        if(selected!=null) {
                            game.setData(selected);
                            game.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        }
                        startActivity(game);
                    }
                    catch (RuntimeException e) {
                        Log.e("Skylands", "Could not start game activity", e);
                        status.setText("Falha ao abrir o jogo: " + e);
                    }
                }
            });
        }, "Skylands-disc-check").start();
    }
}
