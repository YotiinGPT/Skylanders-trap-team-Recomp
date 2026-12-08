package dev.skylands.nativeapp;
import android.util.Log;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
/** Make only the two verified collection archives available to the host-side
 * original game reader when booting from ISO. Bounded disk space; no full extraction. */
final class CollectionAssets {
    static final long MAX=96L*1024*1024;
    static void prepare(XdvdfsImage image,File bootRoot){
        File dir=new File(bootRoot,"misc");
        if(!dir.isDirectory()&&!dir.mkdirs())return;
        for(String name:new String[]{"UI_Collection_Champions.arc","ui_collection_traps.arc"}){
            File target=new File(dir,name),tmp=null;
            try{
                long length=image.fileLength("misc/"+name);
                if(length<=0||length>MAX){target.delete();continue;}
                if(dir.getUsableSpace()<length+32L*1024*1024)continue;
                tmp=File.createTempFile("collection-",".tmp",dir);
                try(FileOutputStream out=new FileOutputStream(tmp)){
                    image.copyFile("misc/"+name,MAX,out);out.getFD().sync();
                }
                Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            }catch(Exception e){target.delete();Log.w("Skylands","Collection art unavailable: "+name,e);}
            finally{if(tmp!=null)tmp.delete();}
        }
    }
}
