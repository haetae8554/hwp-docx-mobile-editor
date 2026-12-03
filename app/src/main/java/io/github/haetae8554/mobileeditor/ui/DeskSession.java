package io.github.haetae8554.mobileeditor.ui;

import android.os.Handler;
import android.os.Looper;
import io.github.haetae8554.mobileeditor.storage.DocumentStorage.Opened;
import java.io.IOException;
import java.util.concurrent.*;

/** Retained across configuration changes. Workers never retain an Activity. */
final class DeskSession {
    Opened opened;
    String busy="",message="",query="",draft="";
    int editing=-1, position, font=19;
    boolean searching;
    Runnable listener;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    void run(String status,Callable<Opened> work,String success) {
        if(!busy.isEmpty())return;
        busy=status; signal();
        io.execute(()->{
            try {
                Opened result=work.call();
                main.post(()->{opened=result; editing=-1; query=""; searching=false; position=0; complete(success);});
            } catch(Exception e) {
                String reason=e instanceof IOException?e.getMessage():null;
                main.post(()->complete(reason==null?"파일 작업에 실패했습니다. 위치와 접근 권한을 확인해 주세요.":reason));
            }
        });
    }
    private void complete(String value) { busy=""; message=value; signal(); }
    private void signal() { if(listener!=null)listener.run(); }
    void close() { listener=null; io.shutdown(); }
}
