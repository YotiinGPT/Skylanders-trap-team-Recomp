package dev.skylands.nativeapp;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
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
    private ScrollView homePage,settingsPage;
    private Button[] navigation;
    private TextView gameState;
    private int currentPage=0;
    private FigureCatalogView catalogPage;
    private CheckBox performanceHud,limitShaderWorkers,lightPresentation,trimUploadBuffers,pauseBackground,audioBuffer,sustainedMode;
    private Uri isoUri;
    private Button shareLog;
    private boolean exportingLog;
    private File pendingReport;
    private static final int SAVE_REPORT=104;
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
        if(state!=null){String n=state.getString("pending_report");if(DiagnosticBundle.allowed(n))pendingReport=new File(DiagnosticBundle.directory(this),n);}
        String saved=getPreferences(MODE_PRIVATE).getString("iso_uri",null);
        if(saved!=null) isoUri=Uri.parse(saved);
        final int pad=dp(16);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setBackgroundColor(0xff10151f);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(pad,dp(10),pad,dp(8));
        ImageView logo=new ImageView(this);logo.setImageResource(getResources().getIdentifier("ic_launcher","mipmap",getPackageName()));
        header.addView(logo,new LinearLayout.LayoutParams(dp(44),dp(44)));
        LinearLayout brand=new LinearLayout(this);brand.setOrientation(LinearLayout.VERTICAL);brand.setPadding(dp(10),0,0,0);
        TextView title=label("SKYLANDS",22,0xffeff6ff,true);brand.addView(title);
        brand.addView(label("NATIVE  /  XBOX 360",10,0xff8ca8c0,true));
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView version=label("0.4.4",12,0xffb7e4ff,true);version.setPadding(dp(10),dp(6),dp(10),dp(6));version.setBackground(shape(0xff243747,0xff426078,12));header.addView(version);
        layout.addView(header);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(pad,dp(8),pad,pad);
        LinearLayout hero=new LinearLayout(this);hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(shape(0xff202c3c,0xff40566c,20));hero.setPadding(pad,pad,pad,pad);
        LinearLayout gameHead=new LinearLayout(this);gameHead.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon=new ImageView(this);icon.setImageDrawable(logo.getDrawable());icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        gameHead.addView(icon,new LinearLayout.LayoutParams(dp(72),dp(72)));
        LinearLayout gameInfo=new LinearLayout(this);gameInfo.setOrientation(LinearLayout.VERTICAL);gameInfo.setPadding(dp(14),0,0,0);
        gameInfo.addView(label("Skylanders",23,Color.WHITE,true));gameInfo.addView(label("TRAP TEAM",16,0xffa9d8f4,true));
        gameState=label("Xbox 360 • ARM64 • Vulkan",12,0xffb4c5d8,false);gameInfo.addView(gameState);
        gameHead.addView(gameInfo,new LinearLayout.LayoutParams(0,-2,1));hero.addView(gameHead);body.addView(hero);
        LinearLayout settings=new LinearLayout(this);settings.setOrientation(LinearLayout.VERTICAL);settings.setPadding(pad,dp(8),pad,pad);
        settings.addView(label("Configurações",24,Color.WHITE,true));
        status = new TextView(this); status.setTextSize(16); status.setTextColor(Color.WHITE);
        status.setTextIsSelectable(true); status.setPadding(0,dp(8),0,dp(8)); hero.addView(status);
        selectIso=new Button(this); selectIso.setText("Selecionar ISO original");
        selectIso.setOnClickListener(v -> {
            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            picker.addCategory(Intent.CATEGORY_OPENABLE);
            picker.setType("*/*");
            picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(picker,PICK_ISO);
        }); hero.addView(selectIso);
        settings.addView(section("Arquivos e gráficos"));
        useFolder=new Button(this); useFolder.setText("Usar pasta extraída (opcional)");
        useFolder.setOnClickListener(v -> {
            isoUri=null;
            getPreferences(MODE_PRIVATE).edit().remove("iso_uri").apply();
            check(false);
        }); settings.addView(useFolder);
        driverButton=new Button(this);
        updateDriverLabel();
        driverButton.setOnClickListener(v -> chooseDriver());
        settings.addView(driverButton);
        figureButton=new Button(this);updateFigureLabel();
        figureButton.setOnClickListener(v->showCatalog());hero.addView(figureButton);
        settings.addView(section("Desempenho e estabilidade"));
        performanceHud=new CheckBox(this);
        performanceHud.setText("Painel de desempenho durante o jogo (experimental)");
        performanceHud.setTextColor(Color.WHITE);
        performanceHud.setChecked(getPreferences(MODE_PRIVATE).getBoolean("performance_hud",false));
        performanceHud.setOnCheckedChangeListener((button,enabled)->getPreferences(MODE_PRIVATE).edit().putBoolean("performance_hud",enabled).apply());
        settings.addView(performanceHud);
        limitShaderWorkers=new CheckBox(this);
        limitShaderWorkers.setText("Limitar compiladores Vulkan a 2 (experimental)");
        limitShaderWorkers.setTextColor(Color.WHITE);
        limitShaderWorkers.setChecked(getPreferences(MODE_PRIVATE).getBoolean("limit_shader_workers",true));
        limitShaderWorkers.setOnCheckedChangeListener((button,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("limit_shader_workers",on).apply());
        settings.addView(limitShaderWorkers);
        lightPresentation=new CheckBox(this);
        lightPresentation.setText("Saída leve: bilinear, sem dithering (experimental)");
        lightPresentation.setTextColor(Color.WHITE);
        lightPresentation.setChecked(getPreferences(MODE_PRIVATE).getBoolean("light_presentation",true));
        lightPresentation.setOnCheckedChangeListener((button,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("light_presentation",on).apply());
        settings.addView(lightPresentation);
        trimUploadBuffers=new CheckBox(this);
        trimUploadBuffers.setText("Economia de RAM: liberar buffers Vulkan ociosos (teste A/B)");
        trimUploadBuffers.setTextColor(Color.WHITE);
        if(!getPreferences(MODE_PRIVATE).getBoolean("recovery_042_initialized",false)){
            getPreferences(MODE_PRIVATE).edit().putBoolean("trim_upload_buffers",true).putBoolean("limit_shader_workers",true).putBoolean("light_presentation",true).putBoolean("pause_background",true).putBoolean("recovery_042_initialized",true).apply();
            limitShaderWorkers.setChecked(true);lightPresentation.setChecked(true);
        }
        trimUploadBuffers.setChecked(getPreferences(MODE_PRIVATE).getBoolean("trim_upload_buffers",true));
        trimUploadBuffers.setOnCheckedChangeListener((v,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("trim_upload_buffers",on).apply());
        settings.addView(trimUploadBuffers);
        pauseBackground=new CheckBox(this);
        pauseBackground.setText("Pausar frames em segundo plano (experimental)");
        pauseBackground.setTextColor(Color.WHITE);
        pauseBackground.setChecked(getPreferences(MODE_PRIVATE).getBoolean("pause_background",true));
        pauseBackground.setOnCheckedChangeListener((v,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("pause_background",on).apply());
        settings.addView(pauseBackground);
        audioBuffer=new CheckBox(this);audioBuffer.setText("Áudio: buffer 12 quadros (teste; pode aumentar latência)");audioBuffer.setTextColor(Color.WHITE);
        audioBuffer.setChecked(getPreferences(MODE_PRIVATE).getBoolean("audio_buffer",true));
        audioBuffer.setOnCheckedChangeListener((v,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("audio_buffer",on).apply());settings.addView(audioBuffer);
        sustainedMode=new CheckBox(this);sustainedMode.setText("Modo de desempenho sustentado do Android (se suportado)");sustainedMode.setTextColor(Color.WHITE);
        sustainedMode.setChecked(getPreferences(MODE_PRIVATE).getBoolean("sustained_mode",true));
        sustainedMode.setOnCheckedChangeListener((v,on)->getPreferences(MODE_PRIVATE).edit().putBoolean("sustained_mode",on).apply());settings.addView(sustainedMode);
        TextView recovery=label("Build de estabilidade: runtime de recuperação, proteção SDL, buffer de áudio ajustável e modo sustentado opcional.",13,0xffb4c5d8,false);
        settings.addView(recovery);
        settings.addView(section("Diagnóstico e suporte"));
        TextView diagnosticInfo=label("Exporte os logs de execução, desempenho, temperatura e falhas para análise. Não precisa de Termux.",13,0xffb4c5d8,false);
        settings.addView(diagnosticInfo);
        shareLog=new Button(this);shareLog.setText("Share Log • Exportar diagnóstico");
        shareLog.setOnClickListener(v->diagnosticDialog());settings.addView(shareLog);styleButton(shareLog,false);

        play = new Button(this); play.setText("Iniciar jogo"); play.setEnabled(false);
        play.setOnClickListener(v -> check(true)); hero.addView(play);
        refresh = new Button(this); refresh.setText("Verificar arquivos");
        refresh.setOnClickListener(v -> check(false)); hero.addView(refresh);
        TextView info = new TextView(this); info.setTextColor(Color.LTGRAY);
        info.setText("A ISO será montada somente para leitura. O XEX e até dois arquivos opcionais de imagens da coleção serão armazenados no cache privado. Não é necessário extrair o disco.\n\nPasta alternativa para discos já extraídos:\n" +
            new File(root(this), "game").getAbsolutePath());
        info.setTextIsSelectable(true); settings.addView(info);

        styleButton(play,true);styleButton(selectIso,false);styleButton(figureButton,false);styleButton(refresh,false);
        styleButton(useFolder,false);styleButton(driverButton,false);
        hero.removeView(play);hero.addView(play,1);
        TextView footer=label("Portal virtual • saves locais • sem necessidade de extrair a ISO completa",12,0xffa2b5cc,false);footer.setPadding(dp(4),dp(12),dp(4),0);body.addView(footer);
        homePage=new ScrollView(this);homePage.setFillViewport(true);homePage.addView(body);
        settingsPage=new ScrollView(this);settingsPage.setFillViewport(true);settingsPage.addView(settings);settingsPage.setVisibility(View.GONE);
        pages=new FrameLayout(this);pages.addView(homePage,new FrameLayout.LayoutParams(-1,-1));pages.addView(settingsPage,new FrameLayout.LayoutParams(-1,-1));
        layout.addView(pages,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout tabs=new LinearLayout(this);tabs.setPadding(dp(8),dp(5),dp(8),dp(7));tabs.setBackgroundColor(0xff192332);
        navigation=new Button[3];String[] names={"Jogo","Skylanders","Configurações"};
        for(int i=0;i<3;i++){
            final int page=i;Button tab=new Button(this);tab.setText(names[i]);tab.setAllCaps(false);tab.setTextSize(12);
            tab.setOnClickListener(v->{if(page==0)showHome();else if(page==1)showCatalog();else showSettings();});
            navigation[i]=tab;LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.setMargins(dp(3),0,dp(3),0);tabs.addView(tab,lp);
        }
        layout.addView(tabs);setContentView(layout);selectPage(0);
        Log.i("Skylands", "Launcher ready; SDL not loaded");
        check(false);
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        if(pendingReport!=null)out.putString("pending_report",pendingReport.getName());
    }
    private void diagnosticDialog(){
        if(exportingLog)return;
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(18),dp(8),dp(18),dp(8));
        TextView explanation=label("O ZIP inclui apenas logs do aplicativo e dados técnicos. Não inclui jogo, saves ou figuras. Logs podem conter informações locais; revise antes de enviar.",14,Color.WHITE,false);
        form.addView(explanation);
        EditText note=new EditText(this);note.setHint("Descreva o erro (opcional)");note.setMaxLines(4);
        note.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2000)});form.addView(note);
        CheckBox lc=new CheckBox(this);lc.setText("Incluir logcat do próprio aplicativo");lc.setChecked(true);form.addView(lc);
        new android.app.AlertDialog.Builder(this).setTitle("Share Log").setView(form).setNegativeButton("Cancelar",null)
            .setPositiveButton("Gerar ZIP",(d,w)->makeReport(note.getText().toString(),lc.isChecked())).show();
    }
    private void makeReport(String note,boolean lc){
        if(exportingLog)return;exportingLog=true;shareLog.setEnabled(false);shareLog.setText("Gerando relatório...");
        new Thread(()->{
            File report=null;String failure=null;
            try{report=DiagnosticBundle.make(this,note,lc);}catch(Exception e){failure=e.toString();}
            final File file=report;final String error=failure;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                exportingLog=false;shareLog.setEnabled(true);shareLog.setText("Share Log • Exportar diagnóstico");
                if(file==null){Toast.makeText(this,"Falha ao gerar relatório: "+error,Toast.LENGTH_LONG).show();return;}
                pendingReport=file;
                new android.app.AlertDialog.Builder(this).setTitle("Relatório pronto")
                    .setMessage(file.getName()+"\n"+(file.length()/1024)+" KiB\nEscolha compartilhar ou salvar no dispositivo.")
                    .setNegativeButton("Fechar",null).setNeutralButton("Salvar ZIP",(d,w)->saveReport())
                    .setPositiveButton("Compartilhar",(d,w)->shareReport()).show();
            });
        },"Skylands-diagnostic-export").start();
    }
    private void shareReport(){
        if(pendingReport==null||!pendingReport.isFile())return;
        Uri uri=new Uri.Builder().scheme("content").authority(getPackageName()+".diagnostics").appendPath(pendingReport.getName()).build();
        Intent send=new Intent(Intent.ACTION_SEND);send.setType("application/zip");send.putExtra(Intent.EXTRA_STREAM,uri);
        send.setClipData(android.content.ClipData.newRawUri("Skylands logs",uri));send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send,"Compartilhar logs Skylands"));
    }
    private void saveReport(){
        if(pendingReport==null||!pendingReport.isFile())return;
        Intent create=new Intent(Intent.ACTION_CREATE_DOCUMENT);create.addCategory(Intent.CATEGORY_OPENABLE);create.setType("application/zip");
        create.putExtra(Intent.EXTRA_TITLE,pendingReport.getName());startActivityForResult(create,SAVE_REPORT);
    }
    private void copyReport(Uri uri){
        final File file=pendingReport;if(file==null||!file.isFile())return;
        new Thread(()->{
            boolean ok=false;
            try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                if(out==null)throw new IOException("Destino indisponível");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);out.flush();ok=true;
            }catch(Exception e){Log.w("Skylands","Diagnostic export failed",e);}
            final boolean saved=ok;runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,saved?"ZIP salvo":"Falha ao salvar ZIP",Toast.LENGTH_LONG).show();});
        },"Skylands-diagnostic-save").start();
    }
    private void updateFigureLabel(){
        String name=FigureLibrary.selected(this);
        figureButton.setText("Portal inicial: "+(name.isEmpty()?"Escolher no jogo":name));
    }
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));d.setStroke(dp(1),stroke);return d;
    }
    private TextView label(String text,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    private TextView section(String text){
        TextView t=label(text,16,0xffa9d8f4,true);t.setPadding(0,dp(18),0,dp(6));return t;
    }
    private void styleButton(Button b,boolean primary){
        b.setAllCaps(false);b.setTextSize(primary?17:14);b.setTextColor(primary?0xff102333:Color.WHITE);
        b.setBackgroundTintList(null);b.setBackground(shape(primary?0xff8dd9f3:0xff2a3a4c,primary?0xffb4eaff:0xff43576d,12));
        b.setMinHeight(dp(48));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(6),0,dp(6));b.setLayoutParams(p);
    }
    private void selectPage(int page){
        currentPage=page;homePage.setVisibility(page==0?View.VISIBLE:View.GONE);
        settingsPage.setVisibility(page==2?View.VISIBLE:View.GONE);
        if(catalogPage!=null)catalogPage.setVisibility(page==1?View.VISIBLE:View.GONE);
        for(int i=0;i<navigation.length;i++){
            Button b=navigation[i];b.setBackgroundTintList(null);b.setBackground(shape(i==page?0xff33566b:0xff192332,i==page?0xff75c7e7:0xff192332,12));b.setTextColor(i==page?0xffb9edff:0xffb0c0d1);
        }
        updateFigureLabel();
    }
    private void showHome(){selectPage(0);}
    private void showSettings(){selectPage(2);}
    private void showCatalog(){
        if(catalogPage==null){
            catalogPage=new FigureCatalogView(this,this::pickFigure,this::updateFigureLabel);
            pages.addView(catalogPage,new FrameLayout.LayoutParams(-1,-1));
        }else catalogPage.refresh();
        selectPage(1);
    }
    @Override protected void onResume(){
        super.onResume();
        if(catalogPage!=null)catalogPage.refresh();
    }
    private void pickFigure(){
        if(checking||importing)return;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);picker.setType("*/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(picker,PICK_FIGURE);
    }
    @Override public void onBackPressed(){
        if(currentPage!=0){showHome();return;}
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
        if(request==SAVE_REPORT){if(result==RESULT_OK&&data!=null&&data.getData()!=null)copyReport(data.getData());return;}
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
                play.setAlpha(result==null?1f:.45f);
                gameState.setText(result==null?"Pronto para jogar • Vulkan":"Disco ainda não validado");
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
                        game.putExtra("audio_buffer",audioBuffer.isChecked());
                        game.putExtra("sustained_mode",sustainedMode.isChecked());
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
