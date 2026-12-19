package com.dsh.screenfilter;

import android.annotation.SuppressLint;
import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.List;
import static android.view.ViewGroup.LayoutParams.*;

// The preview is independent of the scrolling section so it stays in view when tuning.
final class Editor extends LinearLayout {
    interface Actions {
        void back();
        void save();
        void pick();
        void delete(String name);
    }
    private final Session session;
    private final Ui ui;
    private final Preview preview;
    private final ColorOverlay overlay;
    private final FrameLayout picture;
    private final TextView count, hint;
    private final LinearLayout presets;
    private final Ui.Segments sections;
    private final Motion.Swap swap;
    private final ScrollView choices;
    private final Actions actions;
    private final Runnable hold=()->{held=true;compare(true);};
    private boolean held;
    private Ui.Controls controls;

    Editor(Ui u,Session state,Actions events,int group){
        super(u.c);
        session=state;actions=events;ui=u;
        setOrientation(VERTICAL);
        setPadding(u.d(24),u.d(8),u.d(24),0);
        LinearLayout title=u.box(true);
        TextView back=u.link("返回",events::back);
        back.setMinimumWidth(u.d(56));
        title.addView(back);
        TextView heading=u.text("编辑滤镜",20,u.ink,true);
        heading.setGravity(Gravity.CENTER);
        u.flex(title,heading);
        TextView save=u.link("保存",events::save);
        save.setMinimumWidth(u.d(56));
        save.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        title.addView(save);
        u.add(this,title,0);
        android.content.res.Configuration config=getResources().getConfiguration();
        boolean wide=config.screenWidthDp>config.screenHeightDp;
        LinearLayout content=u.box(wide);
        addView(content,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        LinearLayout media=u.box(false);
        media.setGravity(Gravity.CENTER_HORIZONTAL);
        preview=new Preview(u,state);
        picture=new FrameLayout(u.c){
            final Path clip=new Path();
            @Override protected void onSizeChanged(int w,int h,int ow,int oh){
                Glass.outline(clip,w,h,u.d(24));
            }
            @Override protected void dispatchDraw(Canvas c){
                int save=c.save();
                c.clipPath(clip);c.drawColor(u.track);
                super.dispatchDraw(c);
                c.restoreToCount(save);
            }
            @Override protected void onMeasure(int w,int h){
                int available=MeasureSpec.getSize(w);
                int heightLimit=wide?Math.max(u.d(80),content.getMeasuredHeight()-u.d(64)):u.d(Math.min(360,config.screenHeightDp*36/100));
                if(wide && MeasureSpec.getMode(h)!=MeasureSpec.UNSPECIFIED)
                    heightLimit=Math.max(u.d(64),MeasureSpec.getSize(h)-u.d(56));
                float ratio=preview.ratio();
                int width=Math.max(1,Math.min(available,Math.round(heightLimit*ratio)));
                super.onMeasure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(Math.max(1,Math.round(width/ratio)),MeasureSpec.EXACTLY));
            }
        };

        picture.addView(preview.backdrop);
        picture.addView(preview);
        picture.addView(overlay=new ColorOverlay(u.c));
        preview.loaded=()->{picture.requestLayout();caption();};
        media.addView(picture,new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT));
        count=u.text("",14,u.sub,false);
        hint=u.text("",14,u.sub,false);
        LinearLayout pager=u.box(true);
        u.flex(pager,hint);pager.addView(count);
        pager.setMinimumHeight(u.d(48));
        pager.setOnClickListener(v->step(1));
        u.add(media,pager,0);
        gestures();
        LinearLayout lower=u.box(false);
        if(wide){
            content.addView(media,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
            lower.setPadding(u.d(24),0,0,0);
            content.addView(lower,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        }else{
            u.add(content,media,16);
            content.addView(lower,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        }
        String[] titles=new String[Params.TITLES.length+1];
        titles[0]="预设";
        System.arraycopy(Params.TITLES,0,titles,1,Params.TITLES.length);
        sections=u.new Segments(titles,group,this::section);
        u.add(lower,sections,0);
        swap=new Motion.Swap(ui);
        lower.addView(swap,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        presets=u.box(false);
        choices=list(presets);
        section(group);
        caption();
    }

    private ScrollView list(View body){
        ScrollView view=new ScrollView(ui.c);
        view.setVerticalScrollBarEnabled(false);
        view.setPadding(0,ui.d(8),0,ui.d(24));
        view.addView(body);
        return view;
    }
    private void section(int tab){
        if(tab==0){
            controls=null;
            swap.replace(choices,0);
            if(isAttachedToWindow())session.refresh();
        }else{
            controls=ui.new Controls(session,false,tab-1,this::edited);
            swap.replace(list(controls.root),tab);
        }
    }
    int group(){return sections.selected;}
    void presets(List<Presets.Item> items){
        presets.removeAllViews();
        for(Presets.Item item:items){
            LinearLayout row=ui.box(true);
            TextView name=ui.text(item.name,16,ui.ink,false);
            name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
            ui.flex(row,name);
            row.addView(ui.text("✓",16,ui.accent,true));
            row.setMinimumHeight(ui.d(64));
            row.setOnClickListener(v->{
                session.p.applyLook(item.params);
                session.changed(true);
            });
            if(!item.builtin)row.setOnLongClickListener(v->{actions.delete(item.name);return true;});
            ui.add(presets,row,0);
        }
    }
    void bind(int match){
        for(int i=0;i<presets.getChildCount();i++){
            LinearLayout row=(LinearLayout)presets.getChildAt(i);
            row.setSelected(i==match);
            ((TextView)row.getChildAt(0)).setTextColor(i==match?ui.accent:ui.ink);
            row.getChildAt(1).setVisibility(i==match?VISIBLE:INVISIBLE);
        }
        if(controls!=null && group()!=0)controls.sync();
        overlay.setParams(session.p);
        compare(false);
    }
    private void edited(){
        preview.update();overlay.invalidate();
        if(session.active!=null)session.active.syncControls();
    }
    void resume(){preview.resume();caption();}
    void pause(){
        picture.removeCallbacks(hold);held=false;
        swap.finish();sections.settle();preview.pause();compare(false);
    }
    void reloadPhotos(){
        if(preview.visible)preview.load(0);
        caption();
    }
    private void step(int direction){
        int n=preview.photos.count();
        if(n==0){actions.pick();return;}
        if(n>1)preview.load((preview.index+n+direction)%n);
        caption();
    }
    private void caption(){
        int n=preview.photos.count();
        hint.setText(n==0?"选择预览图":preview.original?"原图":"按住对比");
        count.setText(n>1?(preview.index+1)+" / "+n:"");
        picture.setContentDescription(n==0?"选择预览图":"预览图 "+(preview.index+1)+"，点按切换，按住对比");
    }
    private void compare(boolean original){
        preview.original=original;
        preview.update();
        overlay.setVisibility(!original&&session.p.zeroLatency&&preview.photos.count()>0?VISIBLE:GONE);
        caption();
    }
    @SuppressLint("ClickableViewAccessibility")
    private void gestures(){
        picture.setOnClickListener(v->step(1));
        picture.setOnTouchListener(new OnTouchListener(){
            float x,y;
            boolean moved;
            public boolean onTouch(View v,MotionEvent e){
                float dx=e.getX()-x,dy=e.getY()-y;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        held=moved=false;x=e.getX();y=e.getY();
                        v.postDelayed(hold,180);return true;
                    case MotionEvent.ACTION_MOVE:
                        if(Math.abs(dx)+Math.abs(dy)>ui.d(12)){v.removeCallbacks(hold);moved=true;}
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.removeCallbacks(hold);
                        if(held)compare(false);
                        if(e.getActionMasked()==MotionEvent.ACTION_UP && !held){
                            if(Math.abs(dx)>ui.d(32) && Math.abs(dx)>Math.abs(dy))step(dx<0?1:-1);
                            else if(!moved)v.performClick();
                        }
                        return true;
                    default:return true;
                }
            }
        });
    }
}
