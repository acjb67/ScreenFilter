package com.dsh.screenfilter;

import android.content.Context;
import android.os.*;

// Main-thread state shared by the foreground editor and overlay. No capture token is persisted.
final class Session {
    private static Session instance;
    static Session get(Context context){
        if(instance==null || instance.app!=context.getApplicationContext())instance=new Session(context.getApplicationContext());
        return instance;
    }
    final Params p;
    final Context app;
    final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable persist;
    FilterService active;
    Runnable editor;
    boolean starting;
    private boolean dirty;
    private Session(Context app){
        this.app=app;
        p=Presets.loadCurrent(app);
        p.bypass=false;
        persist=()->{ Presets.saveCurrent(app,p);dirty=false; };
    }
    void changed(boolean sync){
        dirty=true;
        main.removeCallbacks(persist);
        main.postDelayed(persist,400);
        if(active!=null)active.update(sync);
        if(sync)refresh();
    }
    void refresh(){ if(editor!=null)editor.run(); }
    void flush(){
        main.removeCallbacks(persist);
        if(dirty)Presets.saveCurrent(app,p);
        dirty=false;
    }
}
