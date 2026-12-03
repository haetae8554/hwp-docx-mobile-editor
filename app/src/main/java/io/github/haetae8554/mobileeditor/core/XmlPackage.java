package io.github.haetae8554.mobileeditor.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Keep unedited package parts byte-for-byte, including styles, media and relationships. */
final class XmlPackage extends DocumentFile {
    private static final String WORD="http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String STRICT="http://purl.oclc.org/ooxml/wordprocessingml/main";
    private static final String HANGUL="http://www.hancom.co.kr/hwpml/2011/paragraph";
    private final Map<String,byte[]> entries;
    private final Map<String,Part> parts=new LinkedHashMap<>();
    private int nodesLeft=180000;
    private static final class Block {
        final int index;
        final List<Node> nodes;
        Block(int index,List<Node> nodes) { this.index=index; this.nodes=nodes; }
    }
    private static final class Part {
        final Document xml;
        final List<Block> blocks=new ArrayList<>();
        Part(Document xml) { this.xml=xml; }
    }
    XmlPackage(byte[] bytes) throws IOException { this(unzip(bytes)); }
    private XmlPackage(Map<String,byte[]> entries) throws IOException {
        super(entries.containsKey("word/document.xml")?"DOCX":"HWPX");
        this.entries=entries;
        if (format.equals("DOCX")) {
            Limits.check(entries.containsKey("[Content_Types].xml"));
            Document types=parse(entries.get("[Content_Types].xml"));
            NodeList overrides=types.getElementsByTagNameNS("*","Override");
            boolean word=false;
            for(int i=0;i<overrides.getLength();i++) {
                Element e=(Element)overrides.item(i);
                String type=e.getAttribute("ContentType");
                if(type.toLowerCase(Locale.ROOT).contains("macroenabled") || type.contains("vbaProject"))
                    throw new IOException("매크로 문서는 지원하지 않습니다.");
                if("/word/document.xml".equals(e.getAttribute("PartName")))
                    word=type.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml");
            }
            Limits.check(word);
            if (entries.containsKey("word/settings.xml")) {
                Document settings=parse(entries.get("word/settings.xml"));
                if (settings.getElementsByTagNameNS("*","documentProtection").getLength()>0)
                    throw new IOException("편집 보호된 문서입니다.");
            }
            parseBody("word/document.xml");
        } else {
            byte[] type=entries.get("mimetype");
            Limits.check(type!=null && new String(type,StandardCharsets.US_ASCII).trim().equals("application/hwp+zip"));
            List<String> names=new ArrayList<>();
            for (String name:entries.keySet()) if(name.matches("Contents/section[0-9]{1,5}\\.xml")) names.add(name);
            Limits.check(!names.isEmpty() && names.size()<=256);
            Collections.sort(names,Comparator.comparingInt(s->Integer.parseInt(s.substring(16,s.length()-4))));
            for (String name:names) parseBody(name);
        }
    }
    private static Map<String,byte[]> unzip(byte[] data) throws IOException {
        int end=data.length-22;
        while(end>=0 && end>=data.length-65557) {
            if(Limits.i32(data,end)==0x06054b50 && end+22+Limits.u16(data,end+20)==data.length)break;
            end--;
        }
        Limits.check(end>=0 && end>=data.length-65557 && Limits.u16(data,end+4)==0 && Limits.u16(data,end+6)==0);
        int expected=Limits.u16(data,end+10), central=Limits.i32(data,end+16), centralSize=Limits.i32(data,end+12);
        Limits.check(expected>0 && expected<=1024 && expected==Limits.u16(data,end+8) && central>=0 && centralSize>=46
            && (long)central+centralSize==end && Limits.i32(data,central)==0x02014b50);
        Map<String,byte[]> map=new LinkedHashMap<>(); int left=Limits.EXPANDED;
        try (ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry e; int count=0;
            while ((e=zip.getNextEntry())!=null) {
                String n=e.getName(), lower=n.toLowerCase(Locale.ROOT);
                Limits.check(++count<=1024 && n.length()<=240 && !n.startsWith("/") && !n.contains("\\")
                    && !Arrays.asList(n.split("/")).contains("..") && !map.containsKey(n));
                if (lower.contains("vbaproject") || lower.startsWith("_xmlsignatures/") ||
                    lower.contains("signatures.xml") || lower.endsWith("/signature.xml") || lower.endsWith(".exe") || lower.contains("/activex/"))
                    throw new IOException("매크로, 실행 파일 또는 서명이 포함된 문서입니다.");
                byte[] part=Limits.read(zip,Math.min(left,Limits.PART)); left-=part.length;
                map.put(n,part);
            }
        }
        Limits.check(map.size()==expected);
        return map;
    }
    private Document parse(byte[] bytes) throws IOException {
        Limits.check(bytes.length<=2*Limits.MIB);
        try {
            String s=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (s.startsWith("\ufeff")) s=s.substring(1);
            // Both parsers receive characters, so an XML encoding declaration cannot bypass this gate.
            Limits.check(s.indexOf('\0')<0 && !s.contains("<!DOCTYPE") && !s.contains("<!ENTITY"));
            for(int i=s.indexOf('<');i>=0;i=s.indexOf('<',i+1)) Limits.check(--nodesLeft>=0);
            XMLReader guard=SAXParserFactory.newInstance().newSAXParser().getXMLReader();
            EntityResolver deny=(p,u)-> { throw new SAXException("외부 엔티티"); };
            guard.setEntityResolver(deny);
            guard.setContentHandler(new DefaultHandler() {
                int depth;
                @Override public void startElement(String u,String l,String q,Attributes a) throws SAXException {
                    nodesLeft-=1+a.getLength();
                    if (++depth>64 || nodesLeft<0 || a.getLength()>128) throw new SAXException("XML 복잡도");
                }
                @Override public void endElement(String u,String l,String q) { depth--; }
                @Override public void characters(char[] c,int i,int n) throws SAXException {
                    if (--nodesLeft<0) throw new SAXException("XML 복잡도");
                }
            });
            guard.parse(new InputSource(new StringReader(s)));
            DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true); factory.setExpandEntityReferences(false);
            DocumentBuilder builder=factory.newDocumentBuilder(); builder.setEntityResolver(deny);
            return builder.parse(new InputSource(new StringReader(s)));
        } catch (ParserConfigurationException|SAXException|CharacterCodingException e) {
            throw new IOException("XML 본문을 안전하게 읽을 수 없습니다.",e);
        }
    }
    private boolean tag(Node n,String local) {
        String ns=n.getNamespaceURI();
        return local.equals(n.getLocalName()) && (format.equals("HWPX")?HANGUL.equals(ns):WORD.equals(ns)||STRICT.equals(ns));
    }
    private void parseBody(String name) throws IOException {
        Part part=new Part(parse(entries.get(name))); parts.put(name,part);
        walk(part,part.xml.getDocumentElement(),null);
    }
    private void flush(Part part,List<Node> run) throws IOException {
        if (run==null || run.isEmpty()) return;
        StringBuilder text=new StringBuilder();
        for (Node n:run) text.append(n.getNodeValue());
        String value=text.toString();
        if (!value.contains("\n") && !value.contains("\r") && !value.contains("\t")) {
            part.blocks.add(new Block(add(value),new ArrayList<>(run)));
        } else {
            // XML text may contain literal whitespace. Keep each editable line independent.
            for (Node n:run) {
                org.w3c.dom.Text t=(org.w3c.dom.Text)n;
                while (t.getLength()>0) {
                    String v=t.getData();
                    int p=0; while(p<v.length() && v.charAt(p)>=32)p++;
                    if(p>0) {
                        org.w3c.dom.Text rest=p==v.length()?null:t.splitText(p);
                        part.blocks.add(new Block(add(t.getData()),Collections.singletonList(t)));
                        if(rest==null)break;
                        t=rest;
                    } else {
                        int k=0; while(k<v.length() && v.charAt(k)<32)k++;
                        if(k==v.length())break;
                        t=t.splitText(k);
                    }
                }
            }
        }
        run.clear();
    }
    private void walk(Part part,Node node,List<Node> group) throws IOException {
        boolean paragraph=tag(node,"p");
        if (paragraph) {
            flush(part,group); group=new ArrayList<>();
            boolean empty=true;
            for(Node child=node.getFirstChild();child!=null;child=child.getNextSibling())
                if(child.getNodeType()==Node.ELEMENT_NODE && !tag(child,"pPr") && !tag(child,"linesegarray"))empty=false;
            if(empty) {
                String prefix=node.getPrefix()==null?"":node.getPrefix()+":";
                boolean hwp=format.equals("HWPX");
                Element run=part.xml.createElementNS(node.getNamespaceURI(),prefix+(hwp?"run":"r"));
                if(hwp)run.setAttribute("charPrIDRef","0");
                run.appendChild(part.xml.createElementNS(node.getNamespaceURI(),prefix+"t"));
                node.insertBefore(run,hwp?node.getFirstChild():null);
            }
        }
        if (tag(node,"del") || tag(node,"moveFrom")) { flush(part,group); return; }
        if (group!=null && tag(node,"t")) {
            if (!node.hasChildNodes()) node.appendChild(part.xml.createTextNode(""));
            for (Node child=node.getFirstChild();child!=null;child=child.getNextSibling()) {
                if (child.getNodeType()==Node.TEXT_NODE || child.getNodeType()==Node.CDATA_SECTION_NODE) group.add(child);
                else flush(part,group);
            }
            return;
        }
        boolean boundary=tag(node,"tab")||tag(node,"br")||tag(node,"lineBreak")||tag(node,"hyperlink")
                ||tag(node,"fldChar")||tag(node,"drawing")||tag(node,"tbl")||tag(node,"ctrl");
        if (boundary) flush(part,group);
        for (Node child=node.getFirstChild();child!=null;child=child.getNextSibling())
            if (child.getNodeType()==Node.ELEMENT_NODE) walk(part,child,group);
        if (paragraph || boundary) flush(part,group);
    }
    private byte[] render(Part part) throws IOException {
        // Read original run boundaries before applying changes and restore the DOM after serialization.
        Map<Node,String> restore=new LinkedHashMap<>();
        try {
            for (Block block:part.blocks) {
                if (!changed(block.index)) continue;
                String next=text(block.index);
                Shift shift=new Shift(original(block.index),next);
                int old=0,start=0;
                for (int i=0;i<block.nodes.size();i++) {
                    Node node=block.nodes.get(i); String v=node.getNodeValue(); restore.put(node,v);
                    old+=v.length(); int end=i+1==block.nodes.size()?next.length():shift.map(old);
                    if(end>0 && end<next.length() && Character.isLowSurrogate(next.charAt(end))) end++;
                    end=Math.max(end,start);
                    node.setNodeValue(next.substring(start,end)); start=end;
                    if(format.equals("DOCX")) ((Element)node.getParentNode()).setAttributeNS("http://www.w3.org/XML/1998/namespace","xml:space","preserve");
                }
            }
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            Transformer transformer=TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING,"UTF-8");
            transformer.transform(new DOMSource(part.xml),new StreamResult(new Limits.Capped(out,Limits.PART)));
            return out.toByteArray();
        } catch (TransformerException e) { throw new IOException("XML 저장에 실패했습니다.",e); }
        finally { for (Map.Entry<Node,String> e:restore.entrySet()) e.getKey().setNodeValue(e.getValue()); }
    }
    @Override public void write(OutputStream out) throws IOException {
        try (ZipOutputStream zip=new ZipOutputStream(new Limits.Capped(out,Limits.FILE))) {
            List<String> names=new ArrayList<>(entries.keySet());
            if(names.remove("mimetype")) names.add(0,"mimetype");
            for (String name:names) {
                byte[] data=entries.get(name); Part p=parts.get(name);
                if(p!=null) for(Block b:p.blocks) if(changed(b.index)) { data=render(p); break; }
                if(dirty() && format.equals("HWPX") && name.equals("Preview/PrvText.txt")) {
                    StringBuilder preview=new StringBuilder();
                    for(int i=0;i<size() && preview.length()<16000;i++) preview.append(text(i)).append("\r\n");
                    data=preview.toString().getBytes(StandardCharsets.UTF_8);
                }
                ZipEntry e=new ZipEntry(name);
                if(name.equals("mimetype")) {
                    CRC32 crc=new CRC32(); crc.update(data); e.setMethod(ZipEntry.STORED);
                    e.setSize(data.length); e.setCompressedSize(data.length); e.setCrc(crc.getValue());
                }
                zip.putNextEntry(e); zip.write(data); zip.closeEntry();
            }
        }
    }
}
