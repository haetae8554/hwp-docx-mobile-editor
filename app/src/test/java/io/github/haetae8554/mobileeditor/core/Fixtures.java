package io.github.haetae8554.mobileeditor.core;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

final class Fixtures {
    static final String W="http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    static final String HP="http://www.hancom.co.kr/hwpml/2011/paragraph";
    static byte[] utf(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static byte[] zip(Map<String,byte[]> entries)throws IOException {
        ByteArrayOutputStream result=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(result)) {
            for(Map.Entry<String,byte[]> e:entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));z.write(e.getValue());z.closeEntry();
            }
        }return result.toByteArray();
    }
    static Map<String,byte[]> doc(String inner) {
        Map<String,byte[]> m=new LinkedHashMap<>();
        m.put("[Content_Types].xml",utf("<Types xmlns='http://schemas.openxmlformats.org/package/2006/content-types'><Override PartName='/word/document.xml' ContentType='application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml'/></Types>"));
        m.put("word/document.xml",utf("<w:document xmlns:w='"+W+"'><w:body>"+inner+"</w:body></w:document>"));
        return m;
    }
    static String p(String t){return "<w:p><w:r><w:t>"+t+"</w:t></w:r></w:p>";}
    static void entry(ByteBuffer b,int id,String name,int type,int right,int child,int first,int len) {
        int o=512+id*128; byte[] n=(name+"\0").getBytes(StandardCharsets.UTF_16LE);
        b.position(o);b.put(n);b.putShort(o+64,(short)n.length);b.put(o+66,(byte)type);b.put(o+67,(byte)1);
        b.putInt(o+68,-1);b.putInt(o+72,right);b.putInt(o+76,child);b.putInt(o+116,first);b.putInt(o+120,len);
    }
    static byte[] hwp(boolean compressed,int extraFlags)throws IOException {
        ByteArrayOutputStream raw=new ByteArrayOutputStream();
        byte[] text="서울\r".getBytes(StandardCharsets.UTF_16LE);
        ByteBuffer header=ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(0,0x80000003); header.putShort(12,(short)1);
        record(raw,66,0,header.array());record(raw,67,1,text);record(raw,68,1,new byte[8]);
        byte[] body=raw.toByteArray();
        if(compressed) {
            raw.reset(); Deflater d=new Deflater(6,true);
            try(DeflaterOutputStream z=new DeflaterOutputStream(raw,d)){z.write(body);}finally{d.end();}
            body=raw.toByteArray();
        }
        ByteBuffer b=ByteBuffer.allocate(5*512).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{(byte)208,(byte)207,17,(byte)224,(byte)161,(byte)177,26,(byte)225});
        b.putShort(24,(short)62);b.putShort(26,(short)3);b.putShort(28,(short)-2);
        b.putShort(30,(short)9);b.putShort(32,(short)6);b.putInt(44,1);
        b.putInt(48,0);b.putInt(56,4096);b.putInt(60,2);b.putInt(64,1);b.putInt(68,-2);
        for(int i=0;i<109;i++)b.putInt(76+4*i,i==0?3:-1);
        entry(b,0,"Root Entry",5,-1,2,1,320);
        entry(b,1,"FileHeader",2,-1,-1,0,256);b.put(512+128+67,(byte)0);
        entry(b,2,"BodyText",1,1,3,0,0);entry(b,3,"Section0",2,-1,-1,4,body.length);
        b.position(1024);b.put(utf("HWP Document File"));b.put(1024+35,(byte)5);b.putInt(1060,extraFlags|(compressed?1:0));
        b.position(1280);b.put(body);
        for(int i=0;i<128;i++) {
            b.putInt(1536+4*i,i<3?i+1:i<5?-2:-1);
            b.putInt(2048+4*i,i<3?-2:i==3?-3:-1);
        }return b.array();
    }
    private static void record(ByteArrayOutputStream out,int tag,int level,byte[] data)throws IOException {
        ByteBuffer h=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(tag|level<<10|data.length<<20);out.write(h.array());out.write(data);
    }
}
