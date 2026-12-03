package io.github.haetae8554.mobileeditor.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static io.github.haetae8554.mobileeditor.core.Limits.*;

/** CFB v3/v4 sector chains. Directory indices and metadata survive a stream rewrite. */
final class CompoundFile {
    static final int END=-2, FREE=-1;
    static final byte[] MAGIC={(byte)0xd0,(byte)0xcf,17,(byte)0xe0,(byte)0xa1,(byte)0xb1,26,(byte)0xe1};
    private final int sector;
    private final byte[] header, directory;
    private final Map<String,Integer> paths=new LinkedHashMap<>();
    private final Map<Integer,byte[]> streams=new LinkedHashMap<>();
    private final Set<Integer> visited=new HashSet<>();
    CompoundFile(byte[] file) throws IOException {
        check(file.length>=512 && Arrays.equals(Arrays.copyOf(file,8),MAGIC));
        int major=u16(file,26),shift=u16(file,30);
        check(((major==3 && shift==9)||(major==4 && shift==12)) && u16(file,28)==65534
                && u16(file,32)==6 && i32(file,56)==4096);
        sector=1<<shift; check(file.length%sector==0);
        header=Arrays.copyOf(file,sector);
        int sectors=file.length/sector-1, per=sector/4;
        int nf=i32(file,44), nd=i32(file,72);
        check(nf>0 && nf<=(sectors+per-1)/per+1 && nd>=0 && nd<=sectors);
        int[] fatIds=new int[nf]; int used=0; BitSet claimed=new BitSet();
        for(int i=0;i<109 && used<nf;i++) fatIds[used++]=i32(file,76+4*i);
        int dif=i32(file,68);
        for(int k=0;k<nd;k++) {
            claim(dif,sectors,claimed); int off=(dif+1)*sector;
            for(int i=0;i<per-1 && used<nf;i++) fatIds[used++]=i32(file,off+4*i);
            dif=i32(file,off+sector-4);
        }
        check(used==nf && (dif==END || (nd==0 && dif==FREE)));
        int[] fat=new int[nf*per];
        for(int i=0;i<nf;i++) {
            int id=fatIds[i]; claim(id,sectors,claimed); int off=(id+1)*sector;
            for(int j=0;j<per;j++) fat[i*per+j]=i32(file,off+4*j);
        }
        directory=chain(file,sector,sector,i32(file,48),fat,claimed,-1,512*1024);
        check(directory.length>=128 && directory[66]==5 && i32(directory,124)==0);
        visit(i32(directory,76),"",0);
        int miniCount=i32(file,64); check(miniCount>=0 && miniCount<=sectors);
        byte[] miniAlloc=chain(file,sector,sector,i32(file,60),fat,claimed,miniCount*sector,FILE);
        int[] miniFat=new int[miniAlloc.length/4];
        for(int i=0;i<miniFat.length;i++) miniFat[i]=i32(miniAlloc,i*4);
        int rootSize=i32(directory,120); check(rootSize>=0);
        byte[] mini=chain(file,sector,sector,i32(directory,116),fat,claimed,rootSize,FILE);
        BitSet miniUsed=new BitSet();
        for(int id=1;id<directory.length/128;id++) {
            int o=id*128;
            if(directory[o+66]==0) continue;
            check(visited.contains(id));
            if(directory[o+66]!=2) continue;
            int len=i32(directory,o+120), start=i32(directory,o+116);
            check(i32(directory,o+124)==0 && len>=0 && len<=FILE);
            byte[] bytes=len<4096?chain(mini,0,64,start,miniFat,miniUsed,len,FILE):
                chain(file,sector,sector,start,fat,claimed,len,FILE);
            streams.put(id,bytes);
        }
    }
    private void visit(int id,String parent,int depth) throws IOException {
        if(id==FREE)return;
        check(depth<80 && id>0 && id<directory.length/128 && visited.add(id));
        int o=id*128, len=u16(directory,o+64);
        check(len>=4 && len<=64 && (len&1)==0 && u16(directory,o+len-2)==0);
        String name=new String(directory,o,len-2,StandardCharsets.UTF_16LE);
        check(!name.contains("/") && !name.contains("\0") && parent.length()<512);
        String path=parent+name; check(paths.put(path,id)==null);
        visit(i32(directory,o+68),parent,depth+1);
        visit(i32(directory,o+72),parent,depth+1);
        if(directory[o+66]==1) visit(i32(directory,o+76),path+"/",depth+1);
        else check(directory[o+66]==2 && i32(directory,o+76)==FREE);
    }
    private static void claim(int id,int count,BitSet used) throws IOException {
        check(id>=0 && id<count && !used.get(id)); used.set(id);
    }
    private static byte[] chain(byte[] src,int base,int unit,int first,int[] table,BitSet used,int length,int cap) throws IOException {
        check(length>=-1 && length<=cap);
        ByteArrayOutputStream result=new ByteArrayOutputStream();
        int id=first, available=(src.length-base)/unit;
        if(length==0) { check(id==END || id==FREE || id==0); return new byte[0]; }
        while(id!=END) {
            claim(id,available,used); check(id<table.length);
            int n=length<0?unit:Math.min(unit,length-result.size());
            check(n>0 && n<=cap-result.size());
            result.write(src,base+id*unit,n); id=table[id];
        }
        check(length<0 || result.size()==length); return result.toByteArray();
    }
    Set<String> names() { return Collections.unmodifiableSet(paths.keySet()); }
    byte[] get(String path) { return streams.get(paths.get(path)); }
    void write(OutputStream output,Map<String,byte[]> replacements) throws IOException {
        byte[] dir=directory.clone();
        Pool normal=new Pool(sector), mini=new Pool(64);
        Map<Integer,byte[]> data=new LinkedHashMap<>(streams);
        for(Map.Entry<String,byte[]> e:replacements.entrySet()) {
            Integer id=paths.get(e.getKey()); check(id!=null && data.containsKey(id)); data.put(id,e.getValue());
        }
        for(Map.Entry<Integer,byte[]> e:data.entrySet()) {
            int o=e.getKey()*128; byte[] b=e.getValue();
            put(dir,o+116,(b.length<4096?mini:normal).add(b)); put(dir,o+120,b.length);
        }
        byte[] miniData=mini.body.toByteArray();
        put(dir,116,normal.add(miniData)); put(dir,120,miniData.length);
        byte[] miniFat=mini.table(sector);
        int firstMini=normal.add(miniFat), firstDir=normal.add(dir);
        int ordinary=normal.links.size(), per=sector/4, fats=0, difs=0;
        while(true) {
            int next=(ordinary+fats+difs+per-1)/per;
            int nextDif=Math.max(0,(next-109+per-2)/(per-1));
            if(next==fats && nextDif==difs)break;
            fats=next; difs=nextDif;
        }
        check((long)(1+ordinary+fats+difs)*sector<=FILE);
        byte[] h=header.clone(); put(h,40,sector==4096?dir.length/sector:0);
        put(h,44,fats); put(h,48,firstDir); put(h,52,0);
        put(h,60,firstMini); put(h,64,miniFat.length/sector);
        put(h,68,difs==0?END:ordinary+fats); put(h,72,difs);
        for(int i=0;i<109;i++) put(h,76+4*i,i<fats?ordinary+i:FREE);
        output.write(h); normal.body.writeTo(output);
        for(int i=0;i<fats;i++) normal.links.add(-3);
        for(int i=0;i<difs;i++) normal.links.add(-4);
        output.write(normal.table(sector));
        int nextFat=109;
        for(int i=0;i<difs;i++) {
            for(int j=0;j<per-1;j++,nextFat++) write32(output,nextFat<fats?ordinary+nextFat:FREE);
            write32(output,i+1==difs?END:ordinary+fats+i+1);
        }
    }
    private static final class Pool {
        final int unit;
        final ByteArrayOutputStream body=new ByteArrayOutputStream();
        final List<Integer> links=new ArrayList<>();
        Pool(int unit) { this.unit=unit; }
        int add(byte[] data) throws IOException {
            int count=(data.length+unit-1)/unit, first=links.size();
            if(count==0)return END;
            check((long)body.size()+(long)count*unit<=FILE);
            body.write(data); body.write(new byte[count*unit-data.length]);
            for(int i=0;i<count;i++) links.add(i+1==count?END:first+i+1);
            return first;
        }
        byte[] table(int alignment) {
            int size=(links.size()*4+alignment-1)/alignment*alignment;
            byte[] bytes=new byte[size]; Arrays.fill(bytes,(byte)255);
            for(int i=0;i<links.size();i++) put(bytes,4*i,links.get(i));
            return bytes;
        }
    }
}
