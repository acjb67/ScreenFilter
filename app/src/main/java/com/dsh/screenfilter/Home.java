package com.dsh.screenfilter;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;

// A single status instrument and one primary action. No preview resources live here.
final class Home extends LinearLayout {
    private final Ui ui;
    private final TextView status,name,mode,run;
    private final Signal signal;
    private final LinearLayout summary;

    Home(Ui u,Runnable edit,Runnable tip,Runnable menu,Runnable toggle){
        super(u.c);
        ui=u;
        setOrientation(VERTICAL);
        setPadding(u.d(28),u.d(24),u.d(28),u.d(32));
        LinearLayout top=u.box(true);
        TextView title=u.text("屏滤",28,u.ink,true);
        u.flex(top,title);
        TextView support=u.action("打赏",16,u.ink,0,tip);
        support.setCompoundDrawablePadding(u.d(4));
        android.graphics.drawable.Drawable heart=new android.graphics.drawable.Drawable(){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path shape=new Path();
            {
                paint.setColor(u.ink);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.7f);
                paint.setStrokeJoin(Paint.Join.ROUND);
                shape.moveTo(12,21);
                shape.cubicTo(9,18,2,14,2,8.5f);
                shape.cubicTo(2,3,8,1,12,6);
                shape.cubicTo(16,1,22,3,22,8.5f);
                shape.cubicTo(22,14,15,18,12,21);
                shape.close();
            }
            public void draw(Canvas canvas){
                canvas.save();
                canvas.scale(getBounds().width()/24f,getBounds().height()/24f);
                canvas.drawPath(shape,paint);
                canvas.restore();
            }
            public void setAlpha(int a){paint.setAlpha(a);}
            public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}
            public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        };
        heart.setBounds(0,0,u.d(20),u.d(20));
        support.setCompoundDrawablesRelative(heart,null,null,null);
        top.addView(support,WRAP_CONTENT,WRAP_CONTENT);
        View more=new View(u.c){
            final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onDraw(Canvas c){
                pen.setColor(u.ink);
                for(int i=0;i<3;i++)c.drawCircle(getWidth()-u.d(4+i*8),getHeight()/2f,u.d(2),pen);
            }
        };
        more.setContentDescription("更多");
        more.setOnClickListener(v->menu.run());
        top.addView(more,u.d(48),u.d(48));
        u.add(this,top,0);
        boolean wide=u.c.getResources().getConfiguration().screenWidthDp>u.c.getResources().getConfiguration().screenHeightDp;
        LinearLayout content=u.box(wide);
        content.setGravity(Gravity.CENTER);
        FrameLayout center=new FrameLayout(u.c);
        center.addView(signal=new Signal());
        status=u.text("",28,u.ink,true);
        status.setGravity(Gravity.CENTER);
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setTranslationY(u.d(wide?60:88));
        center.addView(status,new FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT,Gravity.CENTER));
        content.addView(center,new LinearLayout.LayoutParams(wide?0:MATCH_PARENT,wide?MATCH_PARENT:0,1));
        LinearLayout actions=u.box(false);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        summary=u.box(true);
        LinearLayout data=u.box(false);
        name=u.text("",20,u.ink,true);
        name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
        mode=u.text("",14,u.sub,false);
        u.add(data,name,0);u.add(data,mode,4);
        u.flex(summary,data);
        TextView change=u.text("编辑",16,u.ink,true);
        change.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        summary.addView(change,u.d(64),u.d(64));
        View arrow=new View(u.c){
            final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onDraw(Canvas c){
                pen.setColor(u.sub);pen.setStrokeWidth(u.d(1.5f));pen.setStrokeCap(Paint.Cap.ROUND);
                float x=getWidth()-u.d(4),y=getHeight()*.5f;
                c.drawLine(x-u.d(4),y-u.d(4),x,y,pen);c.drawLine(x,y,x-u.d(4),y+u.d(4),pen);
            }
        };
        summary.addView(arrow,u.d(16),u.d(48));
        summary.setOnClickListener(v->edit.run());
        u.add(actions,summary,0);
        run=u.action("开启滤镜",16,u.onAccent,u.accent,toggle);
        run.setMinimumHeight(u.d(60));
        u.add(actions,run,28);
        if(wide){
            actions.setPadding(u.d(24),0,0,0);
            content.addView(actions,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
        }else u.add(content,actions,0);
        addView(content,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
    }

    void bind(Session session,String look,boolean waiting){
        boolean active=session.active!=null;
        boolean busy=waiting||session.starting;
        boolean bypass=active&&session.p.bypass;
        String state=active?(bypass?"原画对比":"运行中"):(busy?"准备中":"未开启");
        status.setText(state);
        signal.setActive(active&&!bypass);
        status.setTextColor(ui.ink);
        run.setText(active?"停止滤镜":busy?"请稍候":"开启滤镜");
        run.setEnabled(!busy);run.setAlpha(busy?.64f:1f);
        name.setText(look);
        Params p=session.p;
        mode.setText(p.zeroLatency?"色彩叠加":("实时滤镜  ·  "+new String[]{"流畅","标准","原生"}[Math.max(0,Math.min(2,p.quality))]));
        summary.setContentDescription("编辑滤镜，"+look+"，"+mode.getText());
    }
    void stopMotion(){signal.finish();}

    // Three filter plates. Only the top plate moves, using RenderNode properties.
    private final class Signal extends FrameLayout {
        final Plate top;
        boolean active;
        Signal(){
            super(ui.c);
            boolean compact=ui.c.getResources().getConfiguration().screenHeightDp<500;
            for(int i=0;i<2;i++)mount(new Plate(i),compact);
            top=new Plate(2);mount(top,compact);
        }
        void mount(Plate plate,boolean compact){
            int size=ui.d(compact?136:200);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(size,size,Gravity.CENTER);
            lp.bottomMargin=ui.d(compact?36:64);
            addView(plate,lp);
        }
        void setActive(boolean enabled){
            if(active==enabled)return;
            active=enabled;top.invalidate();
            if(!isShown() || !ValueAnimator.areAnimatorsEnabled()){finish();return;}
            top.animate().cancel();
            top.animate().translationY(active?-ui.d(8):0).scaleX(active?1.04f:1).scaleY(active?1.04f:1)
                .setDuration(240).setInterpolator(new android.view.animation.PathInterpolator(.2f,.8f,.2f,1))
                .start();
        }
        void finish(){
            top.animate().cancel();top.setTranslationY(active?-ui.d(8):0);
            top.setScaleX(active?1.04f:1);top.setScaleY(active?1.04f:1);
        }
        @Override protected void onDetachedFromWindow(){finish();super.onDetachedFromWindow();}
        final class Plate extends View {
            final int depth;
            final Path outline=new Path();
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            final LinearGradient rest,on;
            Plate(int index){
                super(ui.c);depth=index;
                Glass.outline(outline,132,132,32);
                int[] colors=ui.night?new int[]{0xff222729,0xff383f41,0xff697578,0xffaab6b7}:
                        new int[]{0xffdce2e2,0xffc7cfcf,0xff96a2a3,0xff58676b};
                rest=new LinearGradient(0,0,132,132,colors[index],colors[index+1],Shader.TileMode.CLAMP);
                on=new LinearGradient(0,0,132,132,ui.night?0xffb0f9df:0xff4ba691,ui.accent,Shader.TileMode.CLAMP);
            }
            @Override protected void onDraw(Canvas canvas){
                float s=getWidth()/200f;
                canvas.translate(getWidth()/2f,getHeight()/2f+(1-depth)*28*s);
                canvas.scale(s,s*.55f);canvas.rotate(45);canvas.translate(-66,-66);
                paint.setShader(active && depth==2?on:rest);
                canvas.drawPath(outline,paint);
            }
        }
    }
}
