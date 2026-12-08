package dev.skylands.nativeapp;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import java.io.File;
import java.util.List;

/** Full body local splash art takes precedence. Official game collection cards are
 * a separate fallback; they are not advertised as full body splash art. */
final class FigureArtwork {
    static final class Picture {
        final Bitmap bitmap;final boolean splash;
        Picture(Bitmap b,boolean s){bitmap=b;splash=s;}
    }
    private static final LruCache<String,Picture> CACHE=new LruCache<String,Picture>(12*1024*1024){
        protected int sizeOf(String key,Picture p){return p.bitmap.getAllocationByteCount();}
    };
    static Picture get(Activity a,int id,int variant,boolean splashOnly){
        if(FigureCatalog.lowerHalf(id))id+=1000;
        File root=LauncherActivity.root(a);
        File local=new File(root,"SplashArt");
        for(String ext:new String[]{".png",".webp",".jpg"}){
            Picture p=read(new File(local,id+"-"+variant+ext),true);
            if(p==null)p=read(new File(local,id+ext),true);
            if(p!=null)return p;
        }
        if(splashOnly)return null;
        File[] roots={new File(root,"Skylanders/Pictures/Trap Team"),new File(root,"Pictures/Trap Team"),new File(root,"saves/Pictures/Trap Team"),new File(root,"saves/Skylanders/Pictures/Trap Team")};
        for(File d:roots){
            Picture p=read(new File(d,id+"-"+variant+".png"),false);
            if(p!=null)return p;
            List<FigureVersions.Version> vs=FigureVersions.forId(id);
            for(FigureVersions.Version v:vs){
                p=read(new File(d,id+"-"+v.variant+".png"),false);
                if(p!=null)return p;
            }
        }
        return null;
    }
    static int defaultVariant(int id){
        List<FigureVersions.Version> v=FigureVersions.forId(id);
        return v.isEmpty()?0:v.get(0).variant;
    }
    private static Picture read(File f,boolean splash){
        if(!f.isFile()||f.length()<=0||f.length()>12*1024*1024)return null;
        String key=f.getAbsolutePath()+":"+f.lastModified()+":"+f.length();
        Picture found=CACHE.get(key);if(found!=null)return found;
        try{
            BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(f.getAbsolutePath(),o);
            if(o.outWidth<=0||o.outHeight<=0||o.outWidth>8192||o.outHeight>8192)return null;
            o.inSampleSize=1;
            while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>512)o.inSampleSize*=2;
            o.inJustDecodeBounds=false;
            Bitmap b=BitmapFactory.decodeFile(f.getAbsolutePath(),o);
            if(b==null)return null;
            Picture p=new Picture(b,splash);CACHE.put(key,p);return p;
        }catch(RuntimeException|OutOfMemoryError e){return null;}
    }
}
