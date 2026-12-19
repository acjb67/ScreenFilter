package com.dsh.screenfilter;

import android.animation.*;
import android.app.ActivityManager;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import java.util.*;
import java.util.function.IntConsumer;
import static android.view.ViewGroup.LayoutParams.*;

final class Ui {
    final Context c;
    final boolean night;
    final int bg, surface, ink, sub, accent, onAccent, tint, line, track;
    final float density;
    Ui(Context context){
        c=context;
        density=c.getResources().getDisplayMetrics().density;
        night=(c.getResources().getConfiguration().uiMode&48)==32;
        bg=night?0xff111315:0xfffafaf9;
        surface=night?0xff1b2022:0xffffffff;
        ink=night?0xfff2f6f5:0xff181c1e;
        sub=night?0xffaebbb9:0xff63696b;
        accent=night?0xff96e6cf:0xff14685d;
        onAccent=night?0xff103d34:Color.WHITE;
        tint=night?0xff29423e:0xffdcefe9;
        line=night?0x25ffffff:0x14132d27;
        track=night?0xff343d40:0xffe1e7e7;
    }
    int d(float n){return Math.round(n*density);}
    int alpha(int color,int alpha){return color & 0xffffff | (alpha<<24);}
    GradientDrawable round(int fill,int radius,int edge){
        GradientDrawable g=new GradientDrawable();
        g.setColor(fill);g.setCornerRadius(d(radius));
        if(edge!=0)g.setStroke(Math.max(1,d(.65f)),edge);
        return g;
    }
    Drawable glass(){return new Glass.Finish(this,surface,false,Glass.enabled(c));}
    final class Primary extends TextView {
        final int fill;
        Primary(int fill){super(c);this.fill=fill;refresh();}
        void refresh(){
            Drawable base=new Glass.Finish(Ui.this,fill,true,Glass.enabled(c));
            setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(ink,28)),base,round(Color.WHITE,512,0)));
        }
    }
    void refreshGlass(View v){
        if(v instanceof Primary p)p.refresh();
        if(v instanceof ViewGroup group)
            for(int i=0;i<group.getChildCount();i++)refreshGlass(group.getChildAt(i));
    }
    void settle(View v){
        v.animate().cancel();
        if(v instanceof Segments s)s.settle();
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)settle(group.getChildAt(i));
    }
    void pad(View v,int x,int y){v.setPadding(d(x),d(y),d(x),d(y));}
    LinearLayout box(boolean row){
        LinearLayout l=new LinearLayout(c);
        l.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(row)l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    TextView text(String s,int size,int color,boolean medium){
        return style(new TextView(c),s,size,color,medium);
    }
    private TextView style(TextView t,String s,int size,int color,boolean medium){
        t.setText(s);t.setTextColor(color);t.setTextSize(size);
        t.setTypeface(Typeface.create(medium?"sans-serif-medium":"sans-serif",0));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0,1.12f);
        t.setFontFeatureSettings("tnum");
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    TextView action(String s,int size,int color,int fill,Runnable run){
        TextView t=fill==0?text(s,size,color,true):style(new Primary(fill),s,size,color,true);
        t.setGravity(Gravity.CENTER);
        if(fill==0)t.setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(ink,20)),null,round(Color.WHITE,14,0)));
        t.setOnClickListener(v->run.run());
        t.setMinimumHeight(d(fill==0?48:56));pad(t,12,4);
        return t;
    }
    void add(LinearLayout parent,View child,int top){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        lp.topMargin=d(top);
        parent.addView(child,lp);
    }
    void flex(LinearLayout row,View child){row.addView(child,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));}
    TextView link(String title,Runnable run){
        TextView t=action(title,16,ink,0,run);
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        pad(t,0,4);
        t.setMinimumHeight(d(56));
        return t;
    }

    // Only the underline moves. The group labels stay on a flat surface.
    final class Segments extends HorizontalScrollView {
        final LinearLayout labels=box(true);
        final View indicator=new View(c);
        final FrameLayout rail=new FrameLayout(c);
        int selected;
        ValueAnimator motion;
        Segments(String[] titles,int initial,IntConsumer select){
            super(c);
            setFillViewport(true);
            setHorizontalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
            addView(rail,new FrameLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT));
            rail.addView(labels,new FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
            indicator.setBackground(round(accent,4,0));
            rail.addView(indicator,new FrameLayout.LayoutParams(d(24),Math.max(2,d(2)),Gravity.BOTTOM|Gravity.START));
            for(int i=0;i<titles.length;i++){
                int index=i;
                TextView t=text(titles[i],14,sub,true);
                t.setGravity(Gravity.CENTER);
                t.setSingleLine();t.setMinimumHeight(d(48));
                t.setMinWidth(d(48));
                pad(t,8,0);
                t.setOnClickListener(v->{if(selected!=index){choose(index,true);select.accept(index);}});
                labels.addView(t,new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT,1));
            }
            choose(initial,false);
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            super.onLayout(changed,l,t,r,b);
            if(motion==null || !motion.isRunning())indicator.setTranslationX(destination());
            if(changed)reveal(false);
        }
        float destination(){
            View v=labels.getChildAt(selected);
            return (v.getLeft()+v.getRight()-indicator.getWidth())*.5f;
        }
        void reveal(boolean animate){
            View v=labels.getChildAt(selected);
            int left=v.getLeft(), right=v.getRight();
            int x=left<getScrollX()?left:Math.max(getScrollX(),right-getWidth());
            scrollTo(x,0);
        }
        void settle(){
            if(motion!=null)motion.cancel();
            indicator.setTranslationX(destination());indicator.setScaleX(1);
        }
        void choose(int i,boolean animate){
            if(motion!=null)motion.cancel();
            selected=i;
            for(int j=0;j<labels.getChildCount();j++){
                TextView t=(TextView)labels.getChildAt(j);
                t.setTextColor(i==j?accent:sub);t.setSelected(i==j);
            }
            boolean move=animate && ValueAnimator.areAnimatorsEnabled() && isAttachedToWindow();
            reveal(move);
            if(!move){settle();return;}
            float start=indicator.getTranslationX(),delta=destination()-start;
            motion=ValueAnimator.ofFloat(0,1);
            motion.setDuration(224);
            motion.setInterpolator(new PathInterpolator(.2f,.76f,.24f,1));
            motion.addUpdateListener(a->{
                float f=a.getAnimatedFraction();
                indicator.setTranslationX(start+delta*f);
                indicator.setScaleX(1+.24f*(float)Math.sin(f*Math.PI));
            });
            motion.start();
        }
        @Override protected void onDetachedFromWindow(){settle();super.onDetachedFromWindow();}
    }
    final class Controls {
        final LinearLayout root=box(false);
        LinearLayout rows;
        final Motion.Swap groups;
        final Session session;
        final Segments tabs;
        final boolean compact;
        final ArrayList<Runnable> binders=new ArrayList<>();
        final Runnable changed;
        int group;
        boolean binding;
        Controls(Session state,boolean small,int selected,Runnable notify){
            compact=small;session=state;changed=notify;
            tabs=small?new Segments(Params.TITLES,selected,this::show):null;
            if(small)add(root,tabs,0);
            groups=small?new Motion.Swap(Ui.this):null;
            if(small)add(root,groups,8);
            show(selected);
        }
        void show(int index){
            group=index;
            rows=box(false);
            binders.clear();
            for(Params.Spec spec:Params.GROUPS.get(index))row(spec);
            if(compact)groups.replace(rows,index);else add(root,rows,8);
            sync();
        }
        void sync(){
            binding=true;
            for(Runnable b:binders)b.run();
            binding=false;
        }
        void set(Params.Spec spec,int v){
            if(binding || session.p.get(spec)==v)return;
            session.p.set(spec,v);
            session.changed(false);
            changed.run();
        }
        void row(Params.Spec spec){
            LinearLayout title=box(true);
            TextView name=text(spec.label,14,ink,true);
            name.setMinHeight(d(compact?32:40));
            flex(title,name);
            add(rows,title,compact?4:8);
            if(spec.max==1){
                Switch toggle=new Switch(c);
                toggle.setContentDescription(spec.label);
                toggle.setMinHeight(d(48));
                title.addView(toggle);
                toggle.setOnCheckedChangeListener((v,b)->set(spec,b?1:0));
                binders.add(()->toggle.setChecked(session.p.get(spec)!=0));
                return;
            }
            TextView number=text("",14,ink,true);
            number.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            title.addView(number,d(72),MATCH_PARENT);
            SeekBar bar=new SeekBar(c);
            bar.setMax(spec.max-spec.min);
            bar.setContentDescription(spec.label);
            bar.setSplitTrack(false);
            bar.setPadding(d(12),0,d(12),0);
            bar.setProgressTintList(ColorStateList.valueOf(ink));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(night?0xffb2c5c2:0xff5b7771));
            bar.setThumbTintList(null);
            GradientDrawable knob=round(ink,12,0);
            knob.setStroke(d(2),surface);
            knob.setSize(d(24),d(24));
            bar.setThumb(knob);
            bar.setThumbOffset(d(12));
            rows.addView(bar,MATCH_PARENT,d(compact?40:48));
            Runnable reset=()->bar.setProgress(spec.neutral-spec.min);
            title.setOnClickListener(v->reset.run());
            title.setContentDescription("重置"+spec.label);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar b,int progress,boolean user){
                    int value=spec.min+progress;
                    number.setText(value+spec.unit);
                    set(spec,value);
                }
                public void onStartTrackingTouch(SeekBar b){}
                public void onStopTrackingTouch(SeekBar b){if(compact)session.refresh();}
            });
            binders.add(()->{
                int v=session.p.get(spec);
                bar.setProgress(v-spec.min);
                number.setText(v+spec.unit);
            });
        }
    }
}
