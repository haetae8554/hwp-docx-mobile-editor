package io.github.haetae8554.mobileeditor.core;

import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.haetae8554.mobileeditor.core.Fixtures.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class DocumentTest {
    static DocumentFile open(byte[] b)throws IOException {return DocumentFile.open(new ByteArrayInputStream(b));}
    static byte[] save(DocumentFile d)throws IOException {ByteArrayOutputStream out=new ByteArrayOutputStream();d.write(out);return out.toByteArray();}
    static void rejects(byte[] b){assertThrows(IOException.class,()->open(b));}
    @Test public void wordStyledTextAndOpaqueAsset()throws Exception {
        Map<String,byte[]> parts=doc("<w:p><w:r><w:t>가나</w:t></w:r><w:r><w:rPr><w:b/></w:rPr><w:t>다라</w:t></w:r></w:p>"+p("둘째"));
        byte[] media={1,52,3,44};parts.put("word/media/sample.bin",media);
        DocumentFile d=open(zip(parts)); assertEquals("가나다라",d.text(0));d.edit(0," 가😀나다라 ");
        byte[] result=save(d);assertEquals(" 가😀나다라 ",open(result).text(0));
        assertEquals("둘째",open(result).text(1));
        try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(result))) {
            ZipEntry e;boolean seen=false;
            while((e=z.getNextEntry())!=null)if(e.getName().equals("word/media/sample.bin")){
                assertArrayEquals(media,Limits.read(z,1024));seen=true;
            }assertTrue(seen);
        }
        assertEquals(" 가😀나다라 ",open(save(d)).text(0));
    }
    @Test public void editsBlankParagraphAndTable()throws Exception {
        DocumentFile d=open(zip(doc("<w:p/><w:tbl><w:tr><w:tc>"+p("표 셀")+"</w:tc></w:tr></w:tbl>")));
        assertEquals(2,d.size());d.edit(0,"처음");d.edit(1,"새 셀");DocumentFile copy=open(save(d));
        assertEquals("처음",copy.text(0));assertEquals("새 셀",copy.text(1));
    }
    @Test public void hwpxOrdersSectionsNumerically()throws Exception {
        Map<String,byte[]> m=new LinkedHashMap<>();m.put("mimetype",utf("application/hwp+zip"));
        for(int i:new int[]{10,2,0})m.put("Contents/section"+i+".xml",utf("<section xmlns:h='"+HP+"'><h:p><h:run><h:t>"+i+"</h:t></h:run></h:p></section>"));
        DocumentFile d=open(zip(m));assertEquals("0",d.text(0));assertEquals("2",d.text(1));
        d.edit(1,"& <본문>");assertEquals("& <본문>",open(save(d)).text(1));
    }
    @Test public void compressedHwpRoundTrip()throws Exception {hwpRoundTrip(true);}
    @Test public void plainHwpRoundTrip()throws Exception {hwpRoundTrip(false);}
    private void hwpRoundTrip(boolean compression)throws Exception {
        DocumentFile d=open(hwp(compression,0));assertEquals("서울",d.text(0));
        char[] longText=new char[8000];Arrays.fill(longText,'한');String value=new String(longText)+"😀";
        d.edit(0,value);DocumentFile copy=open(save(d));assertEquals(value,copy.text(0));
        copy.edit(0,"짧게");assertEquals("짧게",open(save(copy)).text(0));
    }
    @Test public void hwpSectorBounds()throws Exception {
        byte[] b=hwp(false,0);Arrays.fill(b,48,52,(byte)125);rejects(b);
    }
    @Test public void rejectProtectedHwp()throws Exception {for(int f:new int[]{2,4,16,128,256})rejects(hwp(false,f));}
    @Test public void truncatedContainers()throws Exception {
        byte[] z=zip(doc(p("text")));rejects(Arrays.copyOf(z,z.length-19));
        byte[] b=hwp(false,0);rejects(Arrays.copyOf(b,b.length-10));rejects(new byte[17]);
    }
    @Test public void rejectDocumentType()throws Exception {
        Map<String,byte[]> d=doc(p("a"));d.put("word/document.xml",utf("<!DOCTYPE document><document/>"));rejects(zip(d));
    }
    @Test public void rejectActiveOrProtectedDocuments()throws Exception {
        for(String name:new String[]{"word/vbaProject.bin","_xmlsignatures/sig1.xml","word/activeX/control.xml","../outside"}) {
            Map<String,byte[]> d=doc(p("a"));d.put(name,new byte[1]);rejects(zip(d));
        }
        Map<String,byte[]> d=doc(p("a"));d.put("word/settings.xml",utf("<w:settings xmlns:w='"+W+"'><w:documentProtection/></w:settings>"));rejects(zip(d));
    }
    @Test public void rejectInvalidPackageType()throws Exception {
        Map<String,byte[]> d=doc(p("a"));d.put("[Content_Types].xml",utf("<Types/>"));rejects(zip(d));
    }
    @Test public void enforceInputAndExpansionLimits()throws Exception {
        rejects(new byte[Limits.FILE+1]);
        Map<String,byte[]> d=doc(p("a"));d.put("asset",new byte[Limits.PART+1]);rejects(zip(d));
    }
    @Test public void editLimitsAndUndo()throws Exception {
        DocumentFile d=open(zip(doc(p("원문"))));d.edit(0,"새 문장");assertTrue(d.dirty());
        d.edit(0,"원문");assertFalse(d.dirty());
        assertThrows(IOException.class,()->d.edit(0,"a\0b"));assertThrows(IOException.class,()->d.edit(0,"\ud800"));
        assertThrows(IOException.class,()->d.edit(0,new String(new char[32001])));
    }
    @Test public void rejectExcessiveXmlDepth()throws Exception {
        StringBuilder s=new StringBuilder();for(int i=0;i<70;i++)s.append("<x>");s.append(p("x"));
        for(int i=0;i<70;i++)s.append("</x>");rejects(zip(doc(s.toString())));
    }
}
