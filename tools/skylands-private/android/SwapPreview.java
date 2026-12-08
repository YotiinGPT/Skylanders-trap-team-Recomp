package dev.skylands.nativeapp;
import android.app.Activity;
import android.graphics.*;
import android.view.View;
import java.io.File;
/** Optional locally supplied splash art, composited in two clipped halves.
 * No remote requests; no copyrighted images packaged in the launcher.
 */
final class SwapPreview extends View {
    private final Activity activity;private final Paint paint=new Paint(3);
    private Bitmap top,bottom;private int tc,bc,ti=-1,bi=-1;
    SwapPreview(Activity a){super(a);activity=a;}
    static Bitmap load(Activity a,int id){
        File dir=new File(LauncherActivity.root(a),"SplashArt");
        for(String ext:new String[]{".png",".webp",".jpg"}){
            File f=new File(dir,id+ext);if(!f.isFile()||f.length()>12*1024*1024)continue;
            BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(f.getAbsolutePath(),opt);
            if(opt.outWidth<=0||opt.outHeight<=0)continue;
            opt.inSampleSize=1;while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>512)opt.inSampleSize*=2;
            opt.inJustDecodeBounds=false;
            return BitmapFactory.decodeFile(f.getAbsolutePath(),opt);
        }
        return null;
    }
    void setPair(int t,int b,int tColor,int bColor){
        if(ti!=t){top=load(activity,t);ti=t;}
        if(bi!=b){bottom=load(activity,b);bi=b;}
        tc=tColor;bc=bColor;invalidate();
    }
    private void half(Canvas c,Bitmap bitmap,int color,boolean upper){
        float w=getWidth(),h=getHeight(),y=upper?0:h/2f;
        c.save();c.clipRect(0,y,w,y+h/2);
        paint.setColor(0xff242e3b);c.drawRect(0,y,w,y+h/2,paint);
        if(bitmap!=null){
            float scale=Math.min(w/bitmap.getWidth(),h/bitmap.getHeight()),bw=bitmap.getWidth()*scale,bh=bitmap.getHeight()*scale;
            paint.setColor(Color.WHITE);
            c.drawBitmap(bitmap,null,new RectF((w-bw)/2,(h-bh)/2,(w+bw)/2,(h+bh)/2),paint);
        }else{
            paint.setColor(color);c.drawRoundRect(new RectF(w*.32f,y+4,w*.68f,y+h/2-4),12,12,paint);
            paint.setColor(0xff14181f);paint.setTextSize(Math.min(w*.045f,h*.10f));paint.setTextAlign(Paint.Align.CENTER);
            c.drawText(upper?"TOPO":"BASE",w/2,y+h/4,paint);
        }
        c.restore();
    }
    protected void onDraw(Canvas c){
        super.onDraw(c);half(c,top,tc,true);half(c,bottom,bc,false);
        paint.setColor(0xffa8b8cd);paint.setStrokeWidth(1);c.drawLine(0,getHeight()/2f,getWidth(),getHeight()/2f,paint);
    }
}
