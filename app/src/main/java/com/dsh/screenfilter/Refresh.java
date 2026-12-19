package com.dsh.screenfilter;

import android.os.*;
import android.view.*;

// Window votes are short leases. Reset to zero lets Android pick the idle rate.
final class Refresh {
    private final Window window;
    private final WindowManager.LayoutParams overlay;
    private final Runnable update;
    private final View decor;
    private final PowerManager power;
    private boolean enabled,boosted;
    private long until;
    private final Runnable idle=new Runnable(){
        public void run(){
            long delay=until-SystemClock.uptimeMillis();
            if(delay>0)decor.postDelayed(this,delay);else release();
        }
    };
    Refresh(Window w){
        overlay=null;update=null;window=w;decor=w.getDecorView();
        power=w.getContext().getSystemService(PowerManager.class);
        if(Build.VERSION.SDK_INT>=35)w.setFrameRateBoostOnTouchEnabled(true);
    }
    Refresh(View view,WindowManager.LayoutParams lp,Runnable apply){
        window=null;decor=view;overlay=lp;update=apply;
        power=view.getContext().getSystemService(PowerManager.class);
    }
    static float peak(Display d){
        if(d==null)return 0;
        float hz=d.getRefreshRate();
        Display.Mode current=d.getMode();
        if(current==null)return hz;
        for(Display.Mode mode:d.getSupportedModes()){
            if(mode.getPhysicalWidth()==current.getPhysicalWidth() &&
               mode.getPhysicalHeight()==current.getPhysicalHeight())
                hz=Math.max(hz,mode.getRefreshRate());
        }
        return hz;
    }
    void start(){enabled=true;}
    void stop(){enabled=false;release();}
    void release(){
        decor.removeCallbacks(idle);
        if(boosted){boosted=false;apply(0);}
    }
    private void apply(float rate){
        WindowManager.LayoutParams lp=window==null?overlay:window.getAttributes();
        if(lp.preferredRefreshRate!=rate){
            lp.preferredRefreshRate=rate;
            if(window!=null)window.setAttributes(lp);else update.run();
        }
    }
    void pulse(){
        if(!enabled)return;
        until=SystemClock.uptimeMillis()+480;
        if(boosted || !decor.isAttachedToWindow() || power==null || power.isPowerSaveMode())return;
        float hz=peak(decor.getDisplay());
        if(hz<=0)return;
        boosted=true;
        apply(hz);
        decor.postDelayed(idle,480);
    }
}
