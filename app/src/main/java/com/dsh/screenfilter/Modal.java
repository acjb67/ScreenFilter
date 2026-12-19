package com.dsh.screenfilter;

import android.animation.*;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;

// One transparent window for all app-owned sheets and prompts. Keeping the
// scrim attached while switching panels avoids a flash of the underlying page.
final class Modal extends Dialog {
    private final Ui ui;
    private final Activity owner;
    private final FrameLayout stage, safe;
    private final View scrim;
    private Panel current,previous,parent;
    private final Refresh refresh;
    private final Back back=new Back();
    private boolean dragging;
    private final ViewTreeObserver.OnScrollChangedListener scrolling=this::boost;
    private void boost(){refresh.pulse();}
    void powerChanged(){refresh.release();}
    private final Back.Target navigation=new Back.Target(){
        public void drag(float progress,boolean right){
            if(closing || current==null || !ValueAnimator.areAnimatorsEnabled())return;
            if(!dragging){
                if(motion!=null)motion.end();
                dragging=true;
                if(parent!=null){reveal(parent);parent.setAlpha(0);}
            }
            boost();
            float f=progress*.78f;
            if(parent!=null){
                transform(parent,f,ui.d(16)*(f-1),.975f+.025f*f);
                transform(current,1-f,ui.d(36)*f,1-.028f*f);
            }else{
                float distance=current.bottom?current.getHeight()+safe.getPaddingBottom():ui.d(12);
                transform(current,1-f,distance*f,current.bottom?1:1-.065f*f);
                scrim.setAlpha(1-f);
            }
        }
        public void cancelDrag(){
            if(!dragging || closing)return;
            dragging=false;
            restore(false);
        }
        public void commit(){onBackPressed();}
    };
    @Override public void onBackPressed(){
        if(closing)return;
        if(parent==null){dismiss();return;}
        if(motion!=null)motion.end();
        dragging=false;
        restore(true);
    }
    private void reveal(Panel p){
        if(p.getParent()==null)safe.addView(p,0);
        p.setVisibility(View.VISIBLE);
    }
    private void restore(boolean pop){
        boost();
        Panel top=current,under=parent;
        if(pop){
            ++serial;
            if(under.getVisibility()!=View.VISIBLE){
                reveal(under);transform(under,0,-ui.d(16),.975f);
            }
            previous=top;current=under;parent=null;
            current.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            top.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            setTitle(current.title);
            current.style();current.frost();
        }
        float a=top.getAlpha(),y=top.getTranslationY(),z=top.getScaleX(),dim=scrim.getAlpha();
        float b=under==null?0:under.getAlpha();
        play(pop?216:184,ENTER,p->{
            float f=Math.min(1,p);
            float t=a+((pop?0:1)-a)*f;
            transform(top,t,y+((pop?ui.d(36):0)-y)*f,z+((pop?.972f:1)-z)*f);
            scrim.setAlpha(dim+(1-dim)*f);
            if(under!=null){
                float u=b+((pop?1:0)-b)*f;
                transform(under,u,ui.d(16)*(u-1),.975f+.025f*u);
            }
        },()->{
            if(pop){remove(previous);previous=null;}
            else if(under!=null){under.setVisibility(View.INVISIBLE);safe.removeView(under);}
            transform(current,1,0,1);scrim.setAlpha(1);
        });
    }
    private ValueAnimator motion;
    private boolean closing;
    private Runnable afterClose;
    Runnable onClosed;
    private int serial;
    private static final PathInterpolator ENTER=new PathInterpolator(.18f,.86f,.24f,1.04f);
    private static final PathInterpolator EXIT=new PathInterpolator(.38f,0,.74f,.42f);

    Modal(Activity a,Ui u){
        super(a,android.R.style.Theme_Translucent_NoTitleBar);
        owner=a;ui=u;
        Window win=getWindow();
        refresh=new Refresh(win);
        win.setWindowAnimations(0);
        win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        win.setStatusBarColor(Color.TRANSPARENT);
        win.setNavigationBarColor(Color.TRANSPARENT);
        win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if(Build.VERSION.SDK_INT>=30)win.setDecorFitsSystemWindows(false);
        else win.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        stage=new FrameLayout(a);
        scrim=new View(a);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x3210161a,0x6b0a0e12}));
        scrim.setAlpha(0);scrim.setOnClickListener(v->cancel());
        scrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        stage.addView(scrim);
        safe=new FrameLayout(a);
        stage.addView(safe);
        safe.setOnApplyWindowInsetsListener((v,insets)->{
            int x=u.d(16),y=u.d(16);
            if(Build.VERSION.SDK_INT>=30){
                Insets b=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(x+b.left,y+b.top,x+b.right,y+b.bottom);
            }else{
                v.setPadding(x+insets.getSystemWindowInsetLeft(),y+insets.getSystemWindowInsetTop(),
                        x+insets.getSystemWindowInsetRight(),y+insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        u.pad(safe,16,16);
        setContentView(stage);
        win.setLayout(MATCH_PARENT,MATCH_PARENT);
    }
    LinearLayout present(String title,boolean bottom){return present(title,bottom,false);}
    LinearLayout present(String title,boolean bottom,boolean child){
        if(motion!=null)motion.end();
        dragging=false;
        if(parent!=null){remove(parent);parent=null;}
        if(child)parent=current;
        stopMotion();
        closing=false;afterClose=null;
        remove(previous);
        previous=current;
        if(previous!=null)previous.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        current=new Panel(bottom);
        Panel next=current;next.title=title;
        int max=ui.d(bottom?512:376);
        int width=ui.c.getResources().getDisplayMetrics().widthPixels;
        int gravity=bottom?Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM:Gravity.CENTER;
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(width>max+ui.d(32)?max:MATCH_PARENT,WRAP_CONTENT,gravity);
        next.setAlpha(0);
        safe.addView(next,lp);
        LinearLayout body=next.body;
        TextView header=ui.text(title,20,ui.ink,true);
        if(!bottom)header.setGravity(Gravity.CENTER);
        ui.add(body,header,0);
        setTitle(title);
        int ticket=++serial;
        next.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                v.removeOnLayoutChangeListener(this);
                if(ticket!=serial || closing)return;
                next.frost();
                enter(next);
            }
        });
        if(!isShowing()){
            show();
            refresh.start();
            stage.getViewTreeObserver().addOnScrollChangedListener(scrolling);
            back.bind(getWindow(),navigation);
        }
        boost();
        return body;
    }

    private void enter(Panel panel){
        boolean swap=previous!=null;
        float dim=scrim.getAlpha();
        float from=panel.bottom?(swap?ui.d(36):panel.getHeight()+safe.getPaddingBottom()):ui.d(8);
        float zoom=panel.bottom?(swap?.98f:1f):.925f;
        float oldAlpha=swap?previous.getAlpha():0;
        float oldY=swap?previous.getTranslationY():0;
        play(swap?224:panel.bottom?304:248,ENTER,f->{
            float a=Math.min(1f,f*1.18f);
            scrim.setAlpha(dim+(1-dim)*a);
            transform(panel,a,from*(1-f),zoom+(1-zoom)*f);
            if(swap)transform(previous,oldAlpha*(1-a),oldY-ui.d(16)*f,1-.025f*f);
        },()->{
            transform(panel,1,0,1);scrim.setAlpha(1);
            if(previous!=null && previous==parent){
                previous.setVisibility(View.INVISIBLE);previous.clearImage();safe.removeView(previous);
            }else remove(previous);
            previous=null;
        });
    }
    private static void transform(View v,float alpha,float y,float scale){
        v.setAlpha(alpha);v.setTranslationY(y);v.setScaleX(scale);v.setScaleY(scale);
    }
    private interface Step {void apply(float f);}
    private void play(int ms,TimeInterpolator curve,Step step,Runnable end){
        boost();
        if(!ValueAnimator.areAnimatorsEnabled()){step.apply(1);end.run();return;}
        step.apply(0);
        ValueAnimator anim=motion=ValueAnimator.ofFloat(0,1);
        anim.setInterpolator(curve);anim.setDuration(ms);
        anim.addUpdateListener(a->step.apply((float)a.getAnimatedValue()));
        anim.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator a){
                if(motion==a){motion=null;end.run();}
            }
        });
        anim.start();
    }
    private void stopMotion(){
        ValueAnimator active=motion;motion=null;
        if(active!=null){active.removeAllUpdateListeners();active.removeAllListeners();active.cancel();}
    }
    @Override public void cancel(){dismiss();}
    @Override public void dismiss(){closeThen(null);}
    void closeThen(Runnable after){
        if(!isShowing()){if(after!=null)after.run();return;}
        if(closing)return;
        closing=true;dragging=false;afterClose=after;
        if(parent!=null && parent!=previous){remove(parent);}
        parent=null;
        ++serial;stopMotion();
        Panel p=current;
        if(p==null || !p.isLaidOut()){complete();return;}
        float alpha=p.getAlpha(),scale=p.getScaleX(),dy=p.getTranslationY(),dim=scrim.getAlpha();
        float destination=p.bottom?p.getHeight()+safe.getPaddingBottom():ui.d(12);
        float targetScale=p.bottom?1:.945f;
        float old=previous==null?0:previous.getAlpha();
        play(p.bottom?216:188,EXIT,f->{
            scrim.setAlpha(dim*(1-f));
            transform(p,alpha*(1-f),dy+(destination-dy)*f,scale+(targetScale-scale)*f);
            if(previous!=null)previous.setAlpha(old*(1-f));
        },this::complete);
    }
    private void complete(){
        Runnable task=afterClose;
        release();
        if(task!=null && !owner.isFinishing() && !owner.isDestroyed())task.run();
    }
    void release(){
        ++serial;stopMotion();afterClose=null;
        back.clear();refresh.stop();dragging=false;
        if(stage.getViewTreeObserver().isAlive())stage.getViewTreeObserver().removeOnScrollChangedListener(scrolling);
        if(parent!=previous)remove(parent);
        parent=null;
        remove(previous);remove(current);
        current=previous=null;
        scrim.setAlpha(0);
        if(isShowing()){super.dismiss();if(onClosed!=null)onClosed.run();}
        closing=false;
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        boost();return closing || dragging || super.dispatchTouchEvent(e);
    }
    private void remove(Panel panel){
        if(panel==null)return;
        ui.settle(panel);
        panel.clearImage();
        safe.removeView(panel);
    }
    void refreshGlass(){
        if(current!=null){current.style();current.frost();}
        if(previous!=null)previous.style();
    }

    // Capture only the dialog's footprint from our own Activity. The small texture
    // is blurred on a separate layer. No frame loop or screen permission is involved.
    final class Panel extends FrameLayout {
        String title;
        final boolean bottom;
        final LinearLayout body=ui.box(false);
        final ImageView image=new ImageView(owner);
        final View skin=new View(owner);
        final Path path=new Path();
        final ScrollView scroll=new ScrollView(owner);
        final Runnable resizeFrost=this::frost;
        int request;
        Panel(boolean sheet){
            super(owner);
            bottom=sheet;
            setClickable(true);
            image.setScaleType(ImageView.ScaleType.FIT_XY);
            addView(image,new FrameLayout.LayoutParams(MATCH_PARENT,MATCH_PARENT));
            addView(skin,new FrameLayout.LayoutParams(MATCH_PARENT,MATCH_PARENT));

            scroll.setVerticalScrollBarEnabled(false);
            scroll.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
            ui.pad(body,24,28);
            scroll.addView(body);
            addView(scroll,new FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
            style();
        }
        void clearImage(){
            removeCallbacks(resizeFrost);
            request++;
            image.setImageDrawable(null);
            if(Build.VERSION.SDK_INT>=31)image.setRenderEffect(null);
        }
        void style(){
            clearImage();skin.setBackground(ui.glass());ui.refreshGlass(body);
        }
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            return current!=this || super.dispatchTouchEvent(event);
        }
        // A MATCH_PARENT backdrop must never determine the height of a wrap-content panel.
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            scroll.measure(widthSpec,heightSpec);
            int w=scroll.getMeasuredWidth(),h=scroll.getMeasuredHeight();
            int exactW=MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY);
            int exactH=MeasureSpec.makeMeasureSpec(h,MeasureSpec.EXACTLY);
            image.measure(exactW,exactH);
            skin.measure(exactW,exactH);
            setMeasuredDimension(w,h);
        }
        @Override protected void onSizeChanged(int w,int h,int ow,int oh){
            Glass.outline(path,w,h,ui.d(24));
            if(ow>0 && oh>0 && !closing){
                removeCallbacks(resizeFrost);
                post(resizeFrost);
            }
        }
        @Override protected void dispatchDraw(Canvas c){
            int save=c.save();c.clipPath(path);super.dispatchDraw(c);c.restoreToCount(save);
        }
        void frost(){
            if(Build.VERSION.SDK_INT<31 || !Glass.enabled(owner) || closing || current!=this ||
                    !isAttachedToWindow() || !isHardwareAccelerated())return;
            int[] loc=new int[2];
            safe.getLocationOnScreen(loc);
            int x=loc[0]+getLeft(),y=loc[1]+getTop();
            View decor=owner.getWindow().getDecorView();
            decor.getLocationOnScreen(loc);
            x-=loc[0];y-=loc[1];
            Rect area=new Rect(x,y,x+getWidth(),y+getHeight());
            if(area.isEmpty() || !area.intersect(0,0,decor.getWidth(),decor.getHeight()))return;
            int id=++request;
            Bitmap copy=Bitmap.createBitmap(Math.max(1,area.width()/5),Math.max(1,area.height()/5),Bitmap.Config.ARGB_8888);
            try{
                PixelCopy.request(owner.getWindow(),area,copy,result->{
                    if(result!=PixelCopy.SUCCESS || id!=request || !isAttachedToWindow() || closing || current!=this){
                        copy.recycle();return;
                    }
                    image.setRenderEffect(RenderEffect.createBlurEffect(ui.d(18),ui.d(18),Shader.TileMode.CLAMP));
                    image.setImageBitmap(copy);
                },new Handler(Looper.getMainLooper()));
            }catch(IllegalArgumentException | IllegalStateException e){copy.recycle();}
        }
    }
}
