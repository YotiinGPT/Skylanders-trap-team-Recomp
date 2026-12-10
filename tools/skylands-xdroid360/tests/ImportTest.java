// SPDX-License-Identifier: MIT
package com.udarmolota.xdroid360;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.nio.file.attribute.FileTime;
import java.util.HexFormat;

public final class ImportTest {
    static final int S = 2048;
    static void require(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }
    static void entry(ByteBuffer b, int off, int next, int sector, int len, int attr, String name) {
        byte[] n = name.getBytes(StandardCharsets.ISO_8859_1);
        b.position(off);
        b.putShort((short)0).putShort((short)(next/4)).putInt(sector).putInt(len);
        b.put((byte)attr).put((byte)n.length).put(n);
    }
    static byte[] fixture(String firstName) {
        ByteBuffer b = ByteBuffer.allocate(40*S).order(ByteOrder.LITTLE_ENDIAN);
        b.position(32*S); b.put("MICROSOFT*XBOX*MEDIA".getBytes(StandardCharsets.US_ASCII));
        b.putInt(33).putInt(128);
        // Three sibling entries; the update directory has a child, ignored by upstream.
        entry(b,33*S,0,35,64,0,firstName);
        b.putShort(33*S+2,(short)8);
        entry(b,33*S+32,0,36,4,0,"asset.bin");
        b.putShort(33*S+32+2,(short)16);
        entry(b,33*S+64,0,34,64,0x10,"$SystemUpdate");
        entry(b,34*S,0,37,3,0,"update.bin");
        ByteBuffer x = b.duplicate().order(ByteOrder.BIG_ENDIAN);
        x.putInt(35*S,0x58455832); x.putInt(35*S+20,1);
        x.putInt(35*S+24,0x00040006); x.putInt(35*S+28,32);
        x.putInt(35*S+44,0x41560911);
        b.putInt(36*S,0x12345678);
        return b.array();
    }
    public static void main(String[] args) throws Exception {
        Path root=Path.of(args[0]); Files.createDirectories(root);
        byte[] data=fixture("default.xex");
        Path iso=root.resolve("game.iso"); Files.write(iso,data);
        Path out=root.resolve("game");
        try (FileChannel channel=FileChannel.open(iso,StandardOpenOption.READ)) {
            Xiso x=new Xiso(channel);
            Xiso.Entry e=x.find("default.xex");
            require(e!=null,"missing XEX");
            require("41560911".equals(Xiso.xexTitleId(x.head(e,64))),"wrong title");
            byte[] expected=java.util.Arrays.copyOfRange(data,35*S,35*S+64);
            require(x.sha256(e).equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(expected))),"hash");
            require(x.gameBytes()==68,"unexpected extracted size");
            // Cancel during the second file; retain completed XEX and resume.
            try { x.extract(out.toFile(),(done,total)->done<=64); throw new AssertionError("cancel not respected"); }
            catch (Recipe.Failure f) { require("cancelled".equals(f.code),"wrong failure"); }
            Path saved=out.resolve("default.xex");
            require(Files.isRegularFile(saved),"completed file lost");
            FileTime marker=FileTime.fromMillis(1600000000000L); Files.setLastModifiedTime(saved,marker);
            x.extract(out.toFile(),(done,total)->true);
            require(Files.getLastModifiedTime(saved).equals(marker),"completed file was rewritten");
            require(java.util.Arrays.equals(Files.readAllBytes(saved),expected),"XEX bytes changed");
            require(Files.size(out.resolve("asset.bin"))==4,"asset missing");
            require(!Files.exists(out.resolve("$SystemUpdate")),"system update extracted");
            require(!Files.exists(out.resolve("asset.bin.part")),"temporary file not cleared");
        }
        Path bad=root.resolve("unsafe.iso"); Files.write(bad,fixture("../bad.xex"));
        try(FileChannel c=FileChannel.open(bad,StandardOpenOption.READ)) {
            try { new Xiso(c); throw new AssertionError("unsafe path accepted"); }
            catch(Recipe.Failure f) { require("extract_failed".equals(f.code),"wrong path failure"); }
        }
        System.out.println("PASS: upstream Xiso title/hash, extraction, cancellation/resume, skipped system update, unsafe path rejection");
    }
}
