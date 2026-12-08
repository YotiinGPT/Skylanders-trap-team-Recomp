package dev.skylands.nativeapp;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class XdvdfsImageTest {
    private static final long SECTOR=2048;
    private static void require(boolean value) { if(!value) throw new AssertionError(); }
    private static void write(RandomAccessFile f,long offset,byte[] b) throws IOException { f.seek(offset); f.write(b); }
    private static void node(ByteBuffer b,int pos,int right,int sector,int length,int attr,String name) {
        byte[] bytes=name.getBytes(StandardCharsets.US_ASCII);
        b.position(pos); b.putShort((short)0).putShort((short)right).putInt(sector).putInt(length).put((byte)attr).put((byte)bytes.length).put(bytes);
    }
    private static void expectBad(RandomAccessFile f) throws Exception {
        try { new XdvdfsImage(f.getChannel()).find("default.xex"); throw new AssertionError("malformed image accepted"); }
        catch(IOException expected) {}
    }
    public static void main(String[] args) throws Exception {
        Path path=Files.createTempFile("skylands-xdvdfs-test-", ".iso");
        try(RandomAccessFile f=new RandomAccessFile(path.toFile(),"rw")) {
            // Synthetic sparse ISO: title data beyond 4 GiB, no copyrighted bytes.
            int large=0x200001;
            f.setLength(large*SECTOR+8);
            ByteBuffer header=ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN);
            header.put("MICROSOFT*XBOX*MEDIA".getBytes(StandardCharsets.US_ASCII)).putInt(33).putInt(64);
            write(f,32*SECTOR,header.array());
            ByteBuffer dir=ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
            node(dir,0,8,35,3,0,"default.xex");
            node(dir,32,0,34,32,0x10,"level");
            write(f,33*SECTOR,dir.array());
            ByteBuffer level=ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
            node(level,0,0,large,3,0,"TITLE.ARC");
            write(f,34*SECTOR,level.array());
            write(f,35*SECTOR,new byte[]{97,98,99});
            write(f,large*SECTOR,new byte[]{97,98,99});
            XdvdfsImage iso=new XdvdfsImage(f.getChannel());
            require(iso.find("missing")==null);
            require(iso.find("level/title.arc").offset>4294967296L);
            require(iso.sha256(iso.find("DEFAULT.XEX")).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
            require(iso.sha256(iso.find("level/title.arc")).equals(iso.sha256(iso.find("default.xex"))));
            require(iso.validateTrapTeam()!=null);
            // Cycle in the directory tree.
            dir.putShort(34,(short)8);
            write(f,33*SECTOR,dir.array()); expectBad(f);
            dir.putShort(34,(short)0);
            dir.putInt(4,-1); write(f,33*SECTOR,dir.array()); expectBad(f);
            f.setLength(32*SECTOR+19); expectBad(f);
        } finally { Files.deleteIfExists(path); }
        System.out.println("XDVDFS synthetic tests passed: random reads, >4 GiB, SHA-256, cycle, bounds, truncated header.");
    }
}
