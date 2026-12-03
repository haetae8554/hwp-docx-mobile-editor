package io.github.haetae8554.mobileeditor.storage;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;
import io.github.haetae8554.mobileeditor.core.DocumentFile;

public final class DocumentStorage {
    private final Context app;
    public DocumentStorage(Context context) { app=context.getApplicationContext(); }
    public static final class Opened {
        public final DocumentFile document;
        public final String name;
        public final Uri uri;
        Opened(DocumentFile file,String name,Uri uri) { document=file; this.name=name; this.uri=uri; }
    }
    private static void checkUri(Uri uri) throws IOException {
        if(uri==null || !"content".equals(uri.getScheme()))throw new IOException("파일 선택기에서 문서를 선택해 주세요.");
    }
    public Opened open(Uri uri) throws IOException {
        checkUri(uri);
        try(InputStream in=app.getContentResolver().openInputStream(uri)) {
            if(in==null)throw new IOException("문서를 열 수 없습니다.");
            DocumentFile file=DocumentFile.open(in);
            return new Opened(file,name(uri,file.format),uri);
        }
    }
    public Opened sample() throws IOException {
        try(InputStream in=app.getAssets().open("guide.docx")) {
            return new Opened(DocumentFile.open(in),"사용 안내.docx",null);
        }
    }
    private String name(Uri uri,String fallback) {
        try(Cursor c=app.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(c!=null && c.moveToFirst() && c.getString(0)!=null) {
                String raw=c.getString(0);
                return raw.substring(0,Math.min(raw.length(),180)).replaceAll("[\\p{Cc}\\p{Cf}/\\\\]","_");
            }
        } catch(RuntimeException ignored) { /* Display names are optional provider metadata. */ }
        return "문서."+fallback.toLowerCase(Locale.ROOT);
    }
    private boolean same(Uri a,Uri b) {
        if(a==null)return false;
        if(a.equals(b))return true;
        if(!Objects.equals(a.getAuthority(),b.getAuthority()))return false;
        if(DocumentsContract.isDocumentUri(app,a) && DocumentsContract.isDocumentUri(app,b))
            return DocumentsContract.getDocumentId(a).equals(DocumentsContract.getDocumentId(b));
        return false;
    }
    public Opened save(Opened source,Uri target) throws IOException {
        checkUri(target);
        if(same(source.uri,target))throw new IOException("원본과 다른 파일 이름을 선택해 주세요.");
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        source.document.write(buffer);
        byte[] bytes=buffer.toByteArray();
        DocumentFile verified=DocumentFile.open(new ByteArrayInputStream(bytes));
        int left=0,right=0;
        // Empty text runs may coalesce in a word processor. Compare all visible text in order.
        while(true) {
            while(left<source.document.size() && source.document.text(left).isEmpty())left++;
            while(right<verified.size() && verified.text(right).isEmpty())right++;
            if(left==source.document.size() || right==verified.size())break;
            if(!source.document.text(left++).equals(verified.text(right++))) throw new IOException("저장 전 본문 검증에 실패했습니다.");
        }
        if(left!=source.document.size() || right!=verified.size())throw new IOException("저장 전 문단 검증에 실패했습니다.");
        try(OutputStream out=app.getContentResolver().openOutputStream(target,"wt")) {
            if(out==null)throw new IOException("저장 위치를 열 수 없습니다.");
            out.write(bytes);
        }
        try(InputStream input=app.getContentResolver().openInputStream(target)) {
            if(input==null)throw new IOException("저장 결과를 읽을 수 없습니다.");
            byte[] chunk=new byte[8192]; int n,pos=0;
            while((n=input.read(chunk))!=-1) {
                if(n==0 || n>bytes.length-pos)throw new IOException("저장 파일의 크기가 다릅니다.");
                for(int i=0;i<n;i++)if(chunk[i]!=bytes[pos+i])throw new IOException("저장 파일의 내용이 다릅니다.");
                pos+=n;
            }
            if(pos!=bytes.length)throw new IOException("저장이 끝나지 않았습니다.");
        }
        return new Opened(verified,name(target,verified.format),target);
    }
}
