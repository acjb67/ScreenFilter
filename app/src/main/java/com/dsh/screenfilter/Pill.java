package com.dsh.screenfilter;

import android.graphics.PixelFormat;
import android.animation.ValueAnimator;
import android.content.*;
import android.os.PowerManager;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import static android.view.WindowManager.LayoutParams.*;

// Collapsed mode retains a single TextView. The editor exists only while expanded.
final class Pill {
    private final FilterService service;
    private final Session session;
    private final WindowManager wm;
    private final Ui ui;
    private final WindowManager.LayoutParams lp;
    private final FrameLayout root;
    private final Refresh refresh;
    private final int w,h;
    private int savedX,savedY,group;
    private Ui.Controls controls;
    private TextView info,compare;
    private LinearLayout panel;
    private boolean observing,closing;
    private final BroadcastReceiver powerChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){refresh.release();refreshGlass();}
    };
    private void observe(boolean visible){
        if(observing==visible)return;
        if(visible)service.registerReceiver(powerChanges,new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
        else service.unregisterReceiver(powerChanges);
        observing=visible;
    }
    void refreshGlass(){
        if(panel!=null)panel.setBackground(ui.glass());
        ui.refreshGlass(root);
    }
    private void releasePanel(){
        observe(false);closing=false;
        if(panel!=null)ui.settle(panel);
        panel=null;
    }
    Pill(FilterService s,Session state,WindowManager windows){
        service=s;session=state;wm=windows;
        ui=new Ui(s);
        DisplayMetrics m=new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(m);
        w=m.widthPixels; h=m.heightPixels;
        root=new FrameLayout(s){
            @Override public boolean dispatchTouchEvent(MotionEvent e){
                refresh.pulse();return super.dispatchTouchEvent(e);
            }
        };
        lp=new WindowManager.LayoutParams(ui.d(48),ui.d(48),TYPE_APPLICATION_OVERLAY,
                FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCH_MODAL|FLAG_SECURE|FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.START;
        refresh=new Refresh(root,lp,()->move(lp.x,lp.y));refresh.start();
        savedX=w-ui.d(56);savedY=h/3;
        collapse();
        wm.addView(root,lp);
    }
    private void move(int x,int y){
        lp.x=Math.max(0,Math.min(x,w-lp.width));
        lp.y=Math.max(0,Math.min(y,h-lp.height));
        if(root.isAttachedToWindow())try{wm.updateViewLayout(root,lp);}
        catch(RuntimeException e){service.finish("悬浮窗不可用");}
    }
    private void draggable(View v){
        v.setOnTouchListener(new View.OnTouchListener(){
            float downX,downY;
            int x,y;
            boolean moved;
            public boolean onTouch(View view,MotionEvent e){
                float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        downX=e.getRawX();downY=e.getRawY();x=lp.x;y=lp.y;moved=false;break;
                    case MotionEvent.ACTION_MOVE:
                        if(Math.abs(dx)+Math.abs(dy)>ui.d(7))moved=true;
                        if(moved)move(x+(int)dx,y+(int)dy);
                        break;
                    case MotionEvent.ACTION_UP:
                        if(controls==null){savedX=lp.x;savedY=lp.y;}
                        if(!moved)view.performClick();
                }
                return true;
            }
        });
    }
    private void fold(){
        if(panel==null || closing)return;
        if(!ValueAnimator.areAnimatorsEnabled()){collapse();return;}
        closing=true;
        panel.animate().cancel();
        panel.animate().alpha(0f).scaleX(.9f).scaleY(.9f).translationY(ui.d(12))
            .setDuration(184).withLayer().withEndAction(this::collapse).start();
    }
    void collapse(){
        refresh.release();releasePanel();
        if(controls!=null)group=controls.group;
        controls=null;info=compare=null;
        root.removeAllViews();
        root.setBackground(null);
        lp.width=lp.height=ui.d(48);
        TextView ball=ui.action("滤",16,ui.onAccent,0,this::expand);
        ball.setBackground(ui.round(ui.alpha(ui.accent,246),24,0));
        ball.setMinimumHeight(ui.d(48));
        ball.setContentDescription("点开调色，拖动移位");
        draggable(ball);root.addView(ball);
        move(savedX,savedY);
    }
    private void expand(){
        refresh.pulse();root.removeAllViews();
        lp.width=Math.min(w-ui.d(12),ui.d(352));
        lp.height=Math.min(h-ui.d(24),ui.d(464));
        panel=ui.box(false);observe(true);
        panel.setBackground(ui.glass());
        ui.pad(panel,20,16);
        LinearLayout header=ui.box(true);
        info=ui.text(session.p.zeroLatency?"色彩叠加":"实时滤镜",14,ui.sub,true);
        info.setOnClickListener(v->fold());draggable(info);ui.flex(header,info);
        compare=ui.action("",14,ui.ink,0,()->{session.p.bypass=!session.p.bypass;session.changed(true);});
        header.addView(compare);
        header.addView(ui.action("收起",14,ui.ink,0,this::fold));
        ui.add(panel,header,0);
        ScrollView scroll=new ScrollView(service);
        scroll.setOnScrollChangeListener((v,x,y,ox,oy)->refresh.pulse());
        controls=ui.new Controls(session,true,group,()->{});
        scroll.addView(controls.root);
        panel.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        ui.add(panel,ui.action("停止滤镜",14,ui.onAccent,ui.accent,()->service.finish(null)),4);
        if(ValueAnimator.areAnimatorsEnabled()){
            panel.setAlpha(0);panel.setScaleX(.91f);panel.setScaleY(.91f);panel.setTranslationY(ui.d(12));
            panel.animate().alpha(1).scaleX(1).scaleY(1).translationY(0).setDuration(252)
                .setInterpolator(new android.view.animation.PathInterpolator(.18f,.82f,.26f,1.04f)).withLayer().start();
        }
        root.addView(panel);
        move(savedX,savedY);
        sync();
    }
    void stats(int sampled,int fps,int latency){
        if(info!=null)info.setText(fps==0?"等待画面":sampled+" → "+fps+" fps  ·  "+latency+" ms");
    }
    void sync(){
        if(controls!=null){
            controls.sync();
            compare.setText(session.p.bypass?"恢复":"原画");
        }
    }
    void close(){refresh.stop();releasePanel();if(root.isAttachedToWindow())wm.removeViewImmediate(root);}
}
