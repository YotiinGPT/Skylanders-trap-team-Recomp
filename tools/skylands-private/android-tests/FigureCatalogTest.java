package dev.skylands.nativeapp;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
public final class FigureCatalogTest {
    static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);}
    public static void main(String[] args)throws Exception{
        int masters=0,traps=0;Set<Integer> ids=new HashSet<>();
        for(FigureCatalog.Entry e:FigureCatalog.all()){
            check(ids.add(e.id),"duplicate ID");
            if(e.group==0)masters++;if(e.trap())traps++;
        }
        check(masters==18&&traps==11,"catalog counts");
        check(FigureCatalog.all().iterator().next().group==0,"Trap Masters first");
        check(FigureCatalog.find(462).name.equals("Snap Shot"),"Snap Shot ID");
        check(FigureCatalog.find(211).elementName().equals("Água"),"water trap");
        check(FigureCatalog.find(2009).name.equals("Trap Shadow"),"SWAP not trap");
        check(FigureCatalog.find(28).elementName().equals("Magia"),"Dark Spyro");
        check(FigureCatalog.find(3006).elementName().equals("Vida"),"Bumble Blast");
        check(FigureCatalog.lowerHalf(1015)&&!FigureCatalog.lowerHalf(2015),"SWAP lower/upper");
        File f=File.createTempFile("figure-test",".dump");
        try{
            byte[] data=new byte[1024];data[16]=(byte)206;data[17]=1;data[28]=0;data[29]=48;
            Files.write(f.toPath(),data);check(FigureCatalog.id(f)==462&&FigureCatalog.variant(f)==12288,"LE identity");
            check(!FigureCatalog.isTrap(f),"figure not trap");
            data[16]=(byte)211;data[17]=0;Files.write(f.toPath(),data);check(FigureCatalog.isTrap(f),"trap detection");
            Files.write(f.toPath(),new byte[31]);check(!FigureCatalog.isTrap(f),"reject short file");
            check(!FigureCatalog.isTrap(null),"null safe");
        }finally{f.delete();}
        System.out.println("FigureCatalog tests passed: "+ids.size()+" entries");
    }
}
