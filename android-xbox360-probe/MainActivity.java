package dev.skylands.probe;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.widget.*;
import android.graphics.Color;
import android.view.ViewGroup;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final String PAL_SHA="f1d2373e4507e21cc371e6f22d02e909602a1b5bc4704896c3c099cc64002a35";
    private static final int PICK=42;
    private TextView status;
    private String nativeError;
    private native String testPortal();
    private void show(String message){ status.append("\n"+message+"\n"); }
    private void add(LinearLayout root,String text,Runnable callback){
        Button b=new Button(this); b.setText(text); b.setAllCaps(false);
        b.setOnClickListener(v->callback.run()); root.addView(b);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        try { System.loadLibrary("skylands_probe"); } catch (Throwable e) { nativeError=e.toString(); }
        ScrollView scroll=new ScrollView(this);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(20*getResources().getDisplayMetrics().density); root.setPadding(p,p,p,p);
        root.setBackgroundColor(Color.rgb(15,25,40)); scroll.addView(root); setContentView(scroll);
        TextView title=new TextView(this); title.setText("SKYLANDS"); title.setTextSize(34); title.setTextColor(Color.CYAN); root.addView(title);
        TextView sub=new TextView(this); sub.setText("v0.0.1-probe | Xbox 360 ARM64\nDiagnóstico experimental — não executa o jogo."); sub.setTextColor(Color.WHITE); root.addView(sub);
        add(root,"Testar portal virtual",()->{if(nativeError!=null){show(nativeError);return;}try{show(testPortal());}catch(Throwable e){show(e.toString());}});
        add(root,"Verificar default.xex",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK);});
        add(root,"Copiar diagnóstico",()->{android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);c.setPrimaryClip(android.content.ClipData.newPlainText("Skylands",status.getText()));});
        status=new TextView(this); status.setTextColor(Color.WHITE); status.setTextIsSelectable(true); root.addView(status);
        show("ABI: "+String.join(", ",android.os.Build.SUPPORTED_ABIS));
        show(nativeError==null?"Biblioteca ARM64 carregada.":"Falha JNI: "+nativeError);
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=PICK||result!=RESULT_OK||data==null||data.getData()==null)return;
        final android.net.Uri uri=data.getData(); show("Verificando arquivo local...");
        new Thread(()->{String msg; try(InputStream in=getContentResolver().openInputStream(uri)){
            if(in==null)throw new java.io.IOException("Arquivo inacessível");
            MessageDigest md=MessageDigest.getInstance("SHA-256"); byte[] b=new byte[65536]; long total=0;
            for(int n;(n=in.read(b))!=-1;){total+=n;if(total>64L*1024*1024)throw new java.io.IOException("Selecione apenas o XEX, não a ISO.");md.update(b,0,n);}
            StringBuilder hex=new StringBuilder();for(byte x:md.digest())hex.append(String.format(Locale.ROOT,"%02x",x&255));
            msg="SHA-256: "+hex+"\n"+(PAL_SHA.contentEquals(hex)?"PAL de referência confirmado.":"XEX diferente da referência PAL; compatibilidade não validada.");
        }catch(Exception e){msg="Erro: "+e.getMessage();} final String m=msg;runOnUiThread(()->show(m));}).start();
    }
}