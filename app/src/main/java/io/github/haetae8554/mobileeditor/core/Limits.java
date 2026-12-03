package io.github.haetae8554.mobileeditor.core;

import java.io.*;
import java.util.*;

final class Limits {
    static final int MIB = 1024 * 1024;
    static final int FILE = 8 * MIB, EXPANDED = 12 * MIB, PART = 4 * MIB;
    static void check(boolean ok) throws IOException {
        if (!ok) throw new IOException("지원 범위를 벗어났거나 손상된 문서입니다.");
    }
    static byte[] read(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            check(n > 0 && n <= limit - out.size());
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
    static int u16(byte[] d, int i) { return (d[i]&255) | ((d[i+1]&255)<<8); }
    static int i32(byte[] d, int i) { return u16(d,i) | (u16(d,i+2)<<16); }
    static void put(byte[] d, int i, int v) {
        for (int j=0;j<4;j++) d[i+j]=(byte)(v >>> (j*8));
    }
    static void write32(OutputStream out,int v) throws IOException {
        for (int j=0;j<4;j++) out.write(v >>> (j*8));
    }
    static final class Capped extends FilterOutputStream {
        final int max;
        int count;
        Capped(OutputStream out,int max) { super(out); this.max=max; }
        @Override public void write(int b) throws IOException { check(count < max); out.write(b); count++; }
        @Override public void write(byte[] b,int off,int len) throws IOException {
            check(len <= max-count); out.write(b,off,len); count+=len;
        }
    }
    private Limits() {}
}
