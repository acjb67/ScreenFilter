package com.dsh.screenfilter;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

// A single user-initiated start owns a local Activity request, never a global setting.
final class RotationScope {
    private static final String KEY="landscape_on_start";
    private final Activity owner;
    private boolean pending,held,observing;
    private int previous;
    private final ContentObserver locks=new ContentObserver(new Handler(Looper.getMainLooper())){
        @Override public void onChange(boolean self){
            if(held && !permitted())restore();
        }
    };
    RotationScope(Activity a){owner=a;}
    static boolean enabled(Context c){
        return c.getSharedPreferences("appearance",0).getBoolean(KEY,true);
    }
    void enabled(boolean value){
        owner.getSharedPreferences("appearance",0).edit().putBoolean(KEY,value).apply();
        if(!value)restore();
    }
    private boolean permitted(){
        try{
            return !owner.isFinishing() && !owner.isDestroyed() &&
                !owner.isInMultiWindowMode() && !owner.isInPictureInPictureMode() &&
                Settings.System.getInt(owner.getContentResolver(),Settings.System.ACCELEROMETER_ROTATION,0)==1;
        }catch(RuntimeException e){return false;}
    }
    void arm(){
        if(held || pending || !enabled(owner))return;
        previous=owner.getRequestedOrientation();
        pending=true;
    }
    void ready(){
        if(!pending)return;
        pending=false;
        if(!enabled(owner) || !permitted())return;
        try{
            owner.getContentResolver().registerContentObserver(
                Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),false,locks);
            observing=true;
            held=true;
            owner.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }catch(RuntimeException e){restore();}
    }
    void restore(){
        pending=false;
        if(observing){
            observing=false;
            try{owner.getContentResolver().unregisterContentObserver(locks);}
            catch(RuntimeException ignored){}
        }
        if(!held)return;
        held=false;
        try{owner.setRequestedOrientation(previous);}
        catch(RuntimeException e){Diagnostic.record("系统未接受方向恢复");}
    }
}
