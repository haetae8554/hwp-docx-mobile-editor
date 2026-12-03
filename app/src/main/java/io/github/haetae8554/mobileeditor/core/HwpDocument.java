package io.github.haetae8554.mobileeditor.core;

// 본 제품은 한컴의 HWP 문서 파일(.hwp) 공개 문서를 참고하여 개발하였습니다.
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import static io.github.haetae8554.mobileeditor.core.Limits.*;

/** Edits BodyText records, including nested paragraphs in table cells. */
final class HwpDocument extends DocumentFile {
    private final CompoundFile compound;
    private final Map<String,List<Record>> sections=new LinkedHashMap<>();
    private final boolean compressed;
    private int recordCount;
    private static final class Span {
        final int begin,end,index;
        Span(int begin,int end,int index) { this.begin=begin; this.end=end; this.index=index; }
    }
    private static final class Record {
        final int tag,level; final byte[] data;
        Record parent, text;
        List<Span> spans;
        Record(int tag,int level,byte[] data) { this.tag=tag; this.level=level; this.data=data; }
    }
    HwpDocument(byte[] bytes) throws IOException {
        super("HWP"); compound=new CompoundFile(bytes);
        byte[] h=compound.get("FileHeader");
        check(h!=null && h.length>=256 && h[35]==5 &&
            new String(h,0,17,StandardCharsets.US_ASCII).equals("HWP Document File"));
        int flags=i32(h,36);
        if ((flags & ~(1|0x800))!=0) throw new IOException("보호·서명·특수 기능이 있는 HWP는 지원하지 않습니다.");
        compressed=(flags&1)!=0;
        List<String> names=new ArrayList<>();
        for(String n:compound.names()) if(n.matches("BodyText/Section[0-9]{1,5}")) names.add(n);
        check(names.size()>0 && names.size()<=256);
        Collections.sort(names,Comparator.comparingInt(s->Integer.parseInt(s.substring(16))));
        int budget=EXPANDED;
        for(String name:names) {
            byte[] data=compound.get(name); check(data!=null);
            if(compressed) {
                Inflater inflater=new Inflater(true);
                try(InflaterInputStream in=new InflaterInputStream(new ByteArrayInputStream(data),inflater)) {
                    data=read(in,Math.min(budget,PART)); check(inflater.finished());
                } finally { inflater.end(); }
            }
            check(data.length<=budget); budget-=data.length;
            sections.put(name,parse(data));
        }
    }
    private List<Record> parse(byte[] data) throws IOException {
        List<Record> records=new ArrayList<>(); Record[] ancestors=new Record[64];
        int lastLevel=-1;
        for(int p=0;p<data.length;) {
            check(data.length-p>=4 && ++recordCount<=40000);
            int hdr=i32(data,p); p+=4;
            int len=hdr>>>20, level=(hdr>>>10)&1023;
            if(len==4095) { check(data.length-p>=4); len=i32(data,p); p+=4; }
            check(len>=0 && len<=data.length-p && level<ancestors.length && level<=lastLevel+1);
            Record r=new Record(hdr&1023,level,Arrays.copyOfRange(data,p,p+len)); p+=len;
            if(r.tag==66) check(len>=22);
            if(r.tag>=67 && r.tag<=70) {
                check(level>0 && ancestors[level-1]!=null && ancestors[level-1].tag==66);
                r.parent=ancestors[level-1];
                if(r.tag==67) {
                    check(r.parent.text==null && (len&1)==0); r.parent.text=r; r.spans=new ArrayList<>();
                    int at=0;
                    while(at<len/2) {
                        int c=u16(r.data,2*at);
                        if(c<32) {
                            int step=(c==0||c==10||c==13||c>=24)?1:8;
                            check(at+step<=len/2); at+=step;
                        } else {
                            int start=at++;
                            while(at<len/2 && u16(r.data,2*at)>=32)at++;
                            addSpan(r,start,at);
                        }
                    }
                    if(r.spans.isEmpty()) {
                        int insert=len>=2 && u16(r.data,len-2)==13?len/2-1:len/2;
                        addSpan(r,insert,insert);
                    }
                } else check(len%(r.tag==68?8:r.tag==69?36:12)==0);
            }
            ancestors[level]=r; lastLevel=level; records.add(r);
        }
        return records;
    }
    private void addSpan(Record r,int start,int end) throws IOException {
        String value=new String(r.data,start*2,(end-start)*2,StandardCharsets.UTF_16LE);
        r.spans.add(new Span(start,end,add(value)));
    }
    private final class Rewrite {
        final byte[] bytes;
        final int[] offsets;
        Rewrite(Record r) throws IOException {
            ByteArrayOutputStream out=new ByteArrayOutputStream(); offsets=new int[r.data.length/2+1];
            int cursor=0;
            for(Span s:r.spans) {
                for(int k=cursor;k<s.begin;k++) offsets[k]=out.size()/2+k-cursor;
                out.write(r.data,2*cursor,2*(s.begin-cursor));
                String value=text(s.index); Shift shift=new Shift(original(s.index),value);
                for(int k=s.begin;k<s.end;k++) offsets[k]=out.size()/2+shift.map(k-s.begin);
                out.write(value.getBytes(StandardCharsets.UTF_16LE)); cursor=s.end;
            }
            for(int k=cursor;k<offsets.length;k++)offsets[k]=out.size()/2+k-cursor;
            out.write(r.data,2*cursor,r.data.length-2*cursor); bytes=out.toByteArray();
        }
        int offset(int old) throws IOException { check(old>=0 && old<offsets.length); return offsets[old]; }
    }
    private byte[] section(List<Record> records) throws IOException {
        Map<Record,Rewrite> edits=new IdentityHashMap<>();
        for(Record r:records) if(r.spans!=null) for(Span s:r.spans)
            if(changed(s.index)) { edits.put(r.parent,new Rewrite(r)); break; }
        if(edits.isEmpty())return null;
        ByteArrayOutputStream result=new ByteArrayOutputStream();
        Deflater deflater=compressed?new Deflater(6,true):null;
        try(OutputStream out=compressed?new DeflaterOutputStream(result,deflater):result) {
            for(Record r:records) {
                Rewrite change=edits.get(r.tag==66?r:r.parent); byte[] d=r.data;
                if(change!=null) {
                    if(r.tag==67)d=change.bytes;
                    else if(r.tag==66) {
                        d=d.clone(); put(d,0,(i32(d,0)&Integer.MIN_VALUE)|(change.bytes.length/2));
                    } else if(r.tag>=68 && r.tag<=70) {
                        d=d.clone(); int stride=r.tag==68?8:r.tag==69?36:12;
                        for(int i=0;i<d.length;i+=stride) {
                            put(d,i,change.offset(i32(d,i)));
                            if(r.tag==70)put(d,i+4,change.offset(i32(d,i+4)));
                        }
                    }
                }
                write32(out,r.tag|(r.level<<10)|(Math.min(d.length,4095)<<20));
                if(d.length>=4095)write32(out,d.length);
                out.write(d);
            }
        } finally { if(deflater!=null)deflater.end(); }
        return result.toByteArray();
    }
    @Override public void write(OutputStream out) throws IOException {
        Map<String,byte[]> replacements=new HashMap<>();
        for(Map.Entry<String,List<Record>> e:sections.entrySet()) {
            byte[] bytes=section(e.getValue()); if(bytes!=null)replacements.put(e.getKey(),bytes);
        }
        if(dirty() && compound.get("PrvText")!=null) {
            StringBuilder preview=new StringBuilder();
            for(int i=0;i<size() && preview.length()<1000;i++)preview.append(text(i)).append("\r\n");
            replacements.put("PrvText",preview.substring(0,Math.min(1000,preview.length())).getBytes(StandardCharsets.UTF_16LE));
        }
        compound.write(out,replacements);
    }
}
