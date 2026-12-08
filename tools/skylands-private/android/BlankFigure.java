package dev.skylands.nativeapp;
import java.security.SecureRandom;
/** Independent Java implementation of the documented virtual-figure format,
 * checked against pinned skylanders-portal CreateBlankFigure. No physical NFC writing.
 */
final class BlankFigure {
    static byte[] make(int id,int variant){
        byte[] uid=new byte[4];new SecureRandom().nextBytes(uid);return make(id,variant,uid);
    }
    static byte[] make(int id,int variant,byte[] uid){
        if(uid.length!=4||!FigureVersions.valid(id,variant))throw new IllegalArgumentException("Figura/variante não catalogada");
        byte[] data=new byte[1024];
        System.arraycopy(uid,0,data,0,4);
        data[4]=(byte)(uid[0]^uid[1]^uid[2]^uid[3]);
        data[5]=(byte)0x81;data[6]=1;data[7]=15;
        put(data,16,id);put(data,28,variant);put(data,30,crc(data,30));
        for(int i=0;i<16;i++){
            int p=i*64+54;data[p]=(byte)(i==0?0x0f:0x7f);
            data[p+1]=0x0f;data[p+2]=(byte)(i==0?0x0f:0x08);data[p+3]=0x69;
        }
        return data;
    }
    static void put(byte[] b,int p,int v){b[p]=(byte)v;b[p+1]=(byte)(v>>>8);}
    static int crc(byte[] b,int n){
        int c=0xffff;
        for(int i=0;i<n;i++){
            c^=(b[i]&255)<<8;
            for(int j=0;j<8;j++)c=((c<<1)^((c&0x8000)!=0?0x1021:0))&0xffff;
        }
        return c;
    }
}
