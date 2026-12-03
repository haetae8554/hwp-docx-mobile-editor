package io.github.haetae8554.mobileeditor.core;

import java.io.*;
import java.util.*;

/** A logical reading order of editable text blocks, independently of page layout. */
public abstract class DocumentFile {
    public static final int BLOCK_LIMIT = 32000;
    public final String format;
    private final List<String> originals = new ArrayList<>();
    private final Map<Integer,String> changes = new HashMap<>();
    private int characters;
    DocumentFile(String format) { this.format=format; }
    public static DocumentFile open(InputStream in) throws IOException {
        byte[] data=Limits.read(in,Limits.FILE);
        Limits.check(data.length>=8);
        DocumentFile file;
        if (data[0]=='P' && data[1]=='K') file=new XmlPackage(data);
        else file=new HwpDocument(data);
        if (file.size()==0) throw new IOException("편집할 수 있는 본문을 찾지 못했습니다.");
        return file;
    }
    final int add(String text) throws IOException {
        Limits.check(originals.size()<12000 && text.length()<=BLOCK_LIMIT && characters+text.length()<=600000);
        characters+=text.length(); originals.add(text); return originals.size()-1;
    }
    public final int size() { return originals.size(); }
    public final String text(int i) { return changes.containsKey(i)?changes.get(i):originals.get(i); }
    final String original(int i) { return originals.get(i); }
    public final boolean dirty() { return !changes.isEmpty(); }
    final boolean changed(int i) { return changes.containsKey(i); }
    public final void edit(int i,String value) throws IOException {
        int updated=characters+value.length()-text(i).length();
        Limits.check(value.length()<=BLOCK_LIMIT && updated<=600000);
        for (int p=0;p<value.length();) {
            int cp=value.codePointAt(p);
            Limits.check(cp>=32 && !(cp>=0xd800 && cp<=0xdfff) && cp!=0xfffe && cp!=0xffff);
            p+=Character.charCount(cp);
        }
        characters=updated;
        if (value.equals(originals.get(i))) changes.remove(i); else changes.put(i,value);
    }
    public abstract void write(OutputStream out) throws IOException;
    /** Maps old formatting/control offsets across a single contiguous replacement. */
    static final class Shift {
        final int start, end, delta;
        Shift(String old,String next) {
            int prefix=0, tail=0, n=Math.min(old.length(),next.length());
            while (prefix<n && old.charAt(prefix)==next.charAt(prefix)) prefix++;
            while (tail<n-prefix && old.charAt(old.length()-1-tail)==next.charAt(next.length()-1-tail)) tail++;
            start=prefix; end=old.length()-tail; delta=next.length()-old.length();
        }
        int map(int offset) {
            if (offset<=start) return offset;
            if (offset>=end) return offset+delta;
            return Math.min(offset,end+delta);
        }
    }
}
