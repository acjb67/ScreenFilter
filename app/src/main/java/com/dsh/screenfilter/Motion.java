package com.dsh.screenfilter;

import android.animation.*;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

// One interruptible timeline per region. Per-frame work only changes RenderNode properties.
final class Motion {
    interface Frame {void at(float p);}
    private static final PathInterpolator EASE=new PathInterpolator(.2f,.76f,.24f,1);
    private ValueAnimator animator;
    void stop(){
        ValueAnimator old=animator;animator=null;
        if(old!=null){old.removeAllListeners();old.removeAllUpdateListeners();old.cancel();}
    }
    void run(int duration,Frame frame,Runnable end){
        stop();
        if(!ValueAnimator.areAnimatorsEnabled() || duration<=0){frame.at(1);end.run();return;}
        ValueAnimator a=animator=ValueAnimator.ofFloat(0,1);
        a.setDuration(duration);a.setInterpolator(EASE);
        frame.at(0);
        a.addUpdateListener(v->frame.at(v.getAnimatedFraction()));
        a.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator done){
                if(animator==done){animator=null;end.run();}
            }
        });
        a.start();
    }
    static void place(View v,float x,float scale,float alpha){
        v.setTranslationX(x);v.setScaleX(scale);v.setScaleY(scale);v.setAlpha(alpha);
    }
    // Push: exitTransition(home), enterTransition(editor). Pop uses the exact inverse.
    static void pages(View home,View editor,float fraction,float dx){
        place(home,-dx*.52f*fraction,1-.024f*fraction,1-fraction);
        place(editor,dx*(1-fraction),.977f+.023f*fraction,fraction);
    }

    // Keep the editor opaque while the finger is down. A partially transparent page
    // makes both sets of controls readable at once when the user pauses a gesture.
    static void peek(View home,View editor,float p,float direction){
        float width=editor.getWidth();
        place(home,-direction*width*.04f*p,1-.028f*p,Math.min(1,(1-p)*2.5f));
        place(editor,direction*width*.46f*(1-p),.942f+.058f*p,Math.min(1,p/.399f));
    }

    static final class Swap extends FrameLayout {
        private final Motion move=new Motion();
        private View front,old;
        private int selected;
        Swap(Ui u){super(u.c);}
        void replace(View next,int index){
            finish();
            if(front==next)return;
            int dir=index>=selected?1:-1;
            selected=index;
            old=front;front=next;
            addView(next);
            if(old==null || !isAttachedToWindow()){finish();return;}
            old.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            float dx=dir*getResources().getDisplayMetrics().density*20;
            move.run(208,p->{
                place(old,-dx*.6f*p,1-.012f*p,Math.max(0,1-1.65f*p));
                place(next,dx*(1-p),.987f+.013f*p,p);
            },this::finish);
        }
        void finish(){
            move.stop();
            if(old!=null){
                removeView(old);
                old.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
                place(old,0,1,1);old=null;
            }
            if(front!=null)place(front,0,1,1);
        }
        @Override protected void onDetachedFromWindow(){finish();super.onDetachedFromWindow();}
    }
}
