package io.github.haetae8554.mobileeditor.ui;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import android.window.OnBackInvokedDispatcher;
import io.github.haetae8554.mobileeditor.R;
import io.github.haetae8554.mobileeditor.core.DocumentFile;
import io.github.haetae8554.mobileeditor.storage.DocumentStorage;
import io.github.haetae8554.mobileeditor.storage.DocumentStorage.Opened;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class DeskActivity extends Activity {
    private static final int OPEN=10,SAVE=11;
    private DeskSession session;
    private DocumentStorage storage;
    private DeskStyle style;
    private LinearLayout root;
    private ListView list;
    private EditText edit;
    private TextView status;
    private BlockAdapter adapter;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        session=(DeskSession)getLastNonConfigurationInstance();
        if(session==null)session=new DeskSession();
        storage=new DocumentStorage(this); style=new DeskStyle(this);
        if(Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        session.listener=this::render; render();
    }
    @Override public Object onRetainNonConfigurationInstance() { remember(); return session; }
    @Override protected void onDestroy() {
        if(!isChangingConfigurations())session.close(); else session.listener=null;
        super.onDestroy();
    }
    private void remember() { if(list!=null)session.position=list.getFirstVisiblePosition(); }
    private void render() {
        list=null; edit=null; adapter=null;
        root=style.column(); root.setBackgroundColor(style.canvas); root.setSaveFromParentEnabled(false);
        // Opt in to edge-to-edge on every supported release and consume system/keyboard insets once.
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(getWindow().getDecorView().getSystemUiVisibility()
            |View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30) {
                android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,i.bottom);
            } else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(root); root.requestApplyInsets();
        if(!session.busy.isEmpty()) {
            root.setGravity(Gravity.CENTER); root.addView(new ProgressBar(this)); style.gap(root,16);
            root.addView(style.heading(session.busy,18));
        } else if(session.opened==null)home();
        else if(session.editing>=0)editor();
        else reader();
        if(!session.message.isEmpty()) {
            String m=session.message; session.message="";
            new AlertDialog.Builder(this).setMessage(m).setPositiveButton("확인",null).show();
        }
    }
    private LinearLayout bodyScroll() {
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); root.addView(scroll,-1,-1);
        LinearLayout col=style.column(); style.pad(col,24,20); scroll.addView(col); return col;
    }
    private void home() {
        LinearLayout page=bodyScroll(), top=style.row(); page.addView(top);
        ImageView logo=new ImageView(this); logo.setImageResource(R.drawable.ic_book); top.addView(logo,style.dp(42),style.dp(42));
        style.weighted(top,new Space(this)); top.addView(style.button("앱 정보",false,this::about));
        style.gap(page,38);
        TextView title=style.heading("HWP & DOCX\nMobile Editor",40); title.setLetterSpacing(-0.035f);
        page.addView(title); style.gap(page,12); page.addView(style.text("한글과 워드 문서를 열고, 필요한 문단을 고치세요.",17,style.mutedInk));
        style.gap(page,32);
        LinearLayout card=style.column(); style.pad(card,20,23); card.setBackground(style.surface(style.page,20)); page.addView(card);
        card.addView(style.heading("문서 열기",23)); style.gap(card,6); card.addView(style.text("HWP 5  ·  HWPX  ·  DOCX",15,style.mutedInk));
        style.gap(card,20); card.addView(style.button("파일 선택",true,this::pickOpen),-1,-2);
        style.gap(page,14); page.addView(style.button("예제 문서로 사용해 보기",false,()->{
            DocumentStorage s=storage; session.run("예제를 여는 중",s::sample,"");
        }),-1,-2);
    }
    private void reader() {
        LinearLayout top=style.row(); style.pad(top,16,10); root.addView(top);
        TextView file=style.heading(session.opened.name,19); file.setMaxLines(2); file.setEllipsize(TextUtils.TruncateAt.END);
        style.weighted(top,file); style.gap(top,8);
        Button menu=style.button("도구",false,()->{}); menu.setOnClickListener(v->menu(v)); top.addView(menu);
        LinearLayout details=style.row(); style.pad(details,18,4); root.addView(details);
        status=style.text("",14,style.mutedInk); style.weighted(details,status);
        if(session.searching) {
            LinearLayout search=style.row(); style.pad(search,16,4); root.addView(search);
            EditText q=new EditText(this); q.setSingleLine(); q.setHint("본문에서 찾기"); q.setText(session.query);
            style.weighted(search,q); search.addView(style.button("닫기",false,()->{session.searching=false; session.query=""; render();}));
            watch(q,()->{session.query=q.getText().toString(); if(adapter!=null)adapter.refresh();});
        }
        list=new ListView(this); list.setDivider(null); list.setCacheColorHint(style.canvas); list.setBackgroundColor(style.canvas);
        style.pad(list,16,6); list.setClipToPadding(false); root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        adapter=new BlockAdapter(); list.setAdapter(adapter); adapter.refresh(); list.setSelection(session.position);
        list.setOnItemClickListener((p,v,pos,id)->beginEdit(adapter.index(pos)));
        LinearLayout foot=style.row(); style.pad(foot,16,10); root.addView(foot);
        style.weighted(foot,style.button("찾기",false,()->{remember(); session.searching=true; render();}));
        style.gap(foot,8); style.weighted(foot,style.button("복사본 저장",true,this::pickSave));
    }
    private final class BlockAdapter extends BaseAdapter {
        final ArrayList<Integer> ids=new ArrayList<>();
        void refresh() {
            ids.clear(); DocumentFile doc=session.opened.document;
            String key=session.query.toLowerCase(Locale.ROOT);
            for(int i=0;i<doc.size();i++) if(key.isEmpty()||doc.text(i).toLowerCase(Locale.ROOT).contains(key))ids.add(i);
            status.setText(getString(R.string.reading_status,doc.format,
                getString(key.isEmpty()?R.string.block_count:R.string.match_count,ids.size()),doc.dirty()?"  ·  변경됨":""));
            notifyDataSetChanged();
        }
        int index(int i){return ids.get(i);}
        @Override public int getCount(){return ids.size();}
        @Override public Object getItem(int pos){return session.opened.document.text(index(pos));}
        @Override public long getItemId(int pos){return index(pos);}
        @Override public View getView(int pos,View recycled,ViewGroup parent) {
            TextView t=recycled instanceof TextView?(TextView)recycled:style.text("",session.font,style.ink);
            style.pad(t,16,14); t.setBackgroundColor(style.page); t.setMinHeight(style.dp(48));
            t.setTextSize(session.font); t.setLineSpacing(style.dp(3),1.12f);
            String value=(String)getItem(pos); t.setText(value.isEmpty()?"빈 문단":value);
            t.setTextColor(value.isEmpty()?style.mutedInk:style.ink); return t;
        }
    }
    private void menu(View anchor) {
        PopupMenu menu=new PopupMenu(this,anchor);
        String[] items={"글자 크기","다른 문서 열기","문서 닫기","앱 정보"};
        for(int i=0;i<items.length;i++)menu.getMenu().add(0,i,0,items[i]);
        menu.setOnMenuItemClickListener(item->{
            switch(item.getItemId()) {
                case 0: new AlertDialog.Builder(this).setTitle("읽기 글자 크기")
                    .setSingleChoiceItems(new String[]{"작게","기본","크게","아주 크게"},(session.font-16)/3,(d,i)->{
                        remember(); session.font=16+3*i; d.dismiss(); render();}).show(); break;
                case 1: confirmDiscard(this::pickOpen); break;
                case 2: confirmDiscard(this::closeDoc); break;
                default: about();
            }
            return true;
        }); menu.show();
    }
    private void beginEdit(int i) {
        remember(); session.editing=i; session.draft=session.opened.document.text(i); render();
        edit.requestFocus(); edit.setSelection(edit.length());
        edit.post(()->{if(edit!=null)getSystemService(android.view.inputmethod.InputMethodManager.class)
            .showSoftInput(edit,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);});
    }
    private void editor() {
        LinearLayout top=style.row(); style.pad(top,16,10); root.addView(top);
        top.addView(style.button("취소",false,this::cancelEdit)); style.gap(top,10);
        style.weighted(top,style.heading("문단 편집",20)); top.addView(style.button("적용",true,this::applyEdit));
        TextView label=style.text(session.opened.name+"  ·  "+(session.editing+1)+" / "+session.opened.document.size(),14,style.mutedInk);
        style.pad(label,20,6); root.addView(label);
        edit=new EditText(this); edit.setGravity(Gravity.TOP|Gravity.START); edit.setTextSize(session.font);
        edit.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|
            android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        edit.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        edit.setHint("문단 내용"); edit.setTextColor(style.ink); edit.setBackground(style.surface(style.page,14)); style.pad(edit,16,15);
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(DocumentFile.BLOCK_LIMIT),
            (src,start,end,dest,dstart,dend)->{
                String plain=src.subSequence(start,end).toString(); String clean=plain.replaceAll("[\\r\\n\\t]+"," ");
                return clean.equals(plain)?null:clean;
            }});
        edit.setText(session.draft); edit.setSaveEnabled(false); watch(edit,()->session.draft=edit.getText().toString());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,0,1); lp.setMargins(style.dp(16),style.dp(6),style.dp(16),style.dp(12));
        root.addView(edit,lp);
    }
    private static void watch(EditText e,Runnable update) {
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){update.run();}
            public void afterTextChanged(Editable s){}
        });
    }
    private void applyEdit() {
        try {session.opened.document.edit(session.editing,session.draft); finishEdit();}
        catch(IOException e){new AlertDialog.Builder(this).setMessage("문단 길이 또는 입력 문자를 확인해 주세요.").setPositiveButton("확인",null).show();}
    }
    private void finishEdit() {
        if(edit!=null)getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(edit.getWindowToken(),0);
        session.editing=-1; session.draft=""; render();
    }
    private void cancelEdit() {
        if(session.draft.equals(session.opened.document.text(session.editing)))finishEdit();
        else new AlertDialog.Builder(this).setMessage("이 문단의 수정을 취소할까요?")
            .setNegativeButton("계속 편집",null).setPositiveButton("수정 취소",(d,w)->finishEdit()).show();
    }
    private void pickOpen() { launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),OPEN); }
    private void pickSave() {
        remember(); String format=session.opened.document.format.toLowerCase(Locale.ROOT);
        String name=session.opened.name.replaceFirst("(?i)\\.(hwp|hwpx|docx)$","");
        String mime=format.equals("docx")?"application/vnd.openxmlformats-officedocument.wordprocessingml.document":
            format.equals("hwpx")?"application/hwp+zip":"application/x-hwp";
        launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime)
                .putExtra(Intent.EXTRA_TITLE,name+" (편집)."+format),SAVE);
    }
    private void launch(Intent picker,int code) {
        try {startActivityForResult(picker,code);}
        catch(ActivityNotFoundException e){new AlertDialog.Builder(this).setMessage("시스템 파일 선택기를 열 수 없습니다.").setPositiveButton("확인",null).show();}
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK || data==null || data.getData()==null)return;
        Uri uri=data.getData(); DocumentStorage s=storage;
        if(code==OPEN)session.run("본문을 여는 중",()->s.open(uri),"");
        if(code==SAVE && session.opened!=null) {
            Opened source=session.opened;
            session.run("복사본을 저장하는 중",()->s.save(source,uri),"복사본을 저장하고 내용을 확인했습니다.");
        }
    }
    private void confirmDiscard(Runnable next) {
        if(session.opened!=null && session.opened.document.dirty())
            new AlertDialog.Builder(this).setMessage("저장하지 않은 변경사항이 있습니다. 계속할까요?")
                .setNegativeButton("돌아가기",null).setPositiveButton("계속",(d,w)->next.run()).show();
        else next.run();
    }
    private void closeDoc(){session.opened=null; session.query=""; session.searching=false; session.position=0; render();}
    private void back(){
        if(!session.busy.isEmpty())return;
        if(session.editing>=0)cancelEdit();
        else if(session.searching){session.searching=false; session.query=""; render();}
        else if(session.opened!=null)confirmDiscard(this::closeDoc);
        else finish();
    }
    // Android 13+ uses the platform dispatcher registered in onCreate. This handles API 26–32.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed(){back();}
    private void about() {
        String message="기기에서 HWP 5, HWPX, DOCX 본문을 읽고 편집합니다. 문단을 누르면 수정할 수 있습니다. 변경한 내용은 복사본으로 저장하세요.\n\n본 제품은 한컴의 HWP 문서 파일(.hwp) 공개 문서를 참고하여 개발하였습니다.";
        new AlertDialog.Builder(this).setTitle(R.string.app_name).setMessage(message)
            .setPositiveButton("확인",null).setNeutralButton("라이선스",(d,w)->licenses()).show();
    }
    private void licenses() {
        try(BufferedReader r=new BufferedReader(new InputStreamReader(getAssets().open("LICENSE.txt"),StandardCharsets.UTF_8))) {
            StringBuilder s=new StringBuilder("앱 소스 · MIT License\n앱에 포함된 외부 런타임 라이브러리 0개\n\n");
            String line; while((line=r.readLine())!=null)s.append(line).append('\n');
            new AlertDialog.Builder(this).setTitle("오픈소스 라이선스").setMessage(s).setPositiveButton("닫기",null).show();
        } catch(IOException e){throw new IllegalStateException(e);}
    }
}
