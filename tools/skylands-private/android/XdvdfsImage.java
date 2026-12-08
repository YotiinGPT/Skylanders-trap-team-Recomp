package dev.skylands.nativeapp;

import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Read-only, random-access XDVDFS preflight. Does not extract any file. */
final class XdvdfsImage {
    private static final long SECTOR = 2048;
    // Same game partition candidates as the pinned ReXGlue DiscImageDevice.
    private static final long[] OFFSETS = {0, 0xfb20, 0x20600, 0x2080000, 0xfd90000};
    private static final byte[] MAGIC = "MICROSOFT*XBOX*MEDIA".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_DIR = 32 * 1024 * 1024;
    private final FileChannel input;
    private final long size, partition;
    private final Entry root;
    static final class Entry {
        final long offset, length;
        final boolean directory;
        Entry(long o, long n, boolean d) { offset=o; length=n; directory=d; }
    }
    XdvdfsImage(FileChannel channel) throws IOException {
        input = channel;
        size = channel.size();
        long found = -1;
        ByteBuffer header = null;
        for (long candidate : OFFSETS) {
            long pos = candidate + 32 * SECTOR;
            if (pos > size || 28 > size - pos) continue;
            ByteBuffer b = read(pos, 28);
            boolean match = true;
            for (int i=0; i<MAGIC.length; i++) if (b.get(i)!=MAGIC[i]) { match=false; break; }
            if (match) { found=candidate; header=b; break; }
        }
        if (found < 0) throw new IOException("Imagem Xbox 360 XDVDFS não reconhecida (ou sem acesso aleatório).");
        partition = found;
        root = entry(header.getInt(20), header.getInt(24), true);
        if (root.length < 14 || root.length > MAX_DIR) throw new IOException("Diretório raiz inválido.");
    }
    private ByteBuffer read(long pos, int n) throws IOException {
        if (pos < 0 || n < 0 || pos > size || n > size-pos) throw new EOFException("Leitura fora dos limites da ISO.");
        ByteBuffer out=ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
        while (out.hasRemaining()) {
            int count=input.read(out,pos+out.position());
            if (count<=0) throw new EOFException("ISO truncada ou provedor sem leitura aleatória.");
        }
        out.flip();
        return out;
    }
    private Entry entry(int sector, int length, boolean dir) throws IOException {
        long start=partition+Integer.toUnsignedLong(sector)*SECTOR;
        long bytes=Integer.toUnsignedLong(length);
        if (start>size || bytes>size-start || (dir && bytes>MAX_DIR)) throw new IOException("Entrada XDVDFS fora dos limites.");
        return new Entry(start,bytes,dir);
    }
    Entry find(String path) throws IOException {
        Entry dir=root;
        String[] pieces=path.split("/",-1);
        for (String piece : pieces) {
            if (piece.isEmpty() || piece.equals(".") || piece.equals("..") || !dir.directory) return null;
            dir=child(dir,piece);
            if (dir==null) return null;
        }
        return dir;
    }
    private Entry child(Entry dir, String target) throws IOException {
        if (dir.length==0) return null;
        ByteBuffer b=read(dir.offset,(int)dir.length);
        Set<Integer> visited=new HashSet<>();
        Set<String> names=new HashSet<>();
        ArrayDeque<Integer> pending=new ArrayDeque<>();
        pending.push(0);
        Entry result=null;
        while (!pending.isEmpty()) {
            int p=pending.pop();
            if (!visited.add(p) || p>b.limit()-14 || visited.size()>65536) throw new IOException("Árvore XDVDFS inválida.");
            int left=Short.toUnsignedInt(b.getShort(p)), right=Short.toUnsignedInt(b.getShort(p+2));
            int count=Byte.toUnsignedInt(b.get(p+13));
            if (count==0 || count>b.limit()-p-14) throw new IOException("Nome XDVDFS inválido.");
            byte[] raw=new byte[count];
            for (int i=0;i<count;i++) raw[i]=b.get(p+14+i);
            String name=new String(raw,StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
            if (name.equals(".") || name.equals("..") || name.indexOf('/')>=0 || name.indexOf('\\')>=0 || name.indexOf(0)>=0 || !names.add(name))
                throw new IOException("Nome XDVDFS duplicado ou inválido.");
            Entry e=entry(b.getInt(p+4),b.getInt(p+8),(b.get(p+12)&0x10)!=0);
            if (name.equals(target.toLowerCase(Locale.ROOT))) result=e;
            if (left!=0) pending.push(left*4);
            if (right!=0) pending.push(right*4);
        }
        return result;
    }
    String sha256(Entry file) throws IOException {
        if (file==null || file.directory) throw new IOException("Arquivo inválido.");
        try {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            for (long p=0; p<file.length;) {
                int n=(int)Math.min(65536,file.length-p);
                digest.update(read(file.offset+p,n));
                p+=n;
            }
            StringBuilder hex=new StringBuilder();
            for(byte b:digest.digest()) hex.append(String.format(Locale.ROOT,"%02x",b&255));
            return hex.toString();
        } catch(NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    // Copy only the executable needed by the upstream host-path XEX verifier.
    // The actual game data continues to be read from the ISO.
    void writeBootXex(OutputStream output) throws IOException {
        Entry file=find("default.xex");
        if (file==null || file.directory || file.length!=9252864L)
            throw new IOException("XEX inválido.");
        for(long pos=0;pos<file.length;) {
            int count=(int)Math.min(65536,file.length-pos);
            output.write(read(file.offset+pos,count).array());
            pos+=count;
        }
    }
    long fileLength(String path)throws IOException{
        Entry e=find(path);return e==null||e.directory?-1:e.length;
    }
    void copyFile(String path,long max,OutputStream output)throws IOException{
        Entry e=find(path);
        if(e==null||e.directory||e.length<=0||e.length>max)throw new IOException("Arquivo de arte indisponível ou excede limite.");
        for(long pos=0;pos<e.length;){
            int n=(int)Math.min(65536,e.length-pos);
            output.write(read(e.offset+pos,n).array());pos+=n;
        }
    }
    String validateTrapTeam() throws IOException {
        Entry xex=find("default.xex"), title=find("level/title.arc");
        if (xex==null || xex.directory || xex.length!=9252864L) return "default.xex ausente ou incompatível.";
        if (title==null || title.directory || title.length==0) return "level/title.arc ausente.";
        String hash=sha256(xex);
        if (!hash.equals("f1d2373e4507e21cc371e6f22d02e909602a1b5bc4704896c3c099cc64002a35") &&
            !hash.equals("81459e26a7663697d2979e9340c399b5e564d76f23adc255bc76b5fdaae4342f"))
            return "Disco incompatível com o código recompilado (SHA-256 do XEX).";
        return null;
    }
}
