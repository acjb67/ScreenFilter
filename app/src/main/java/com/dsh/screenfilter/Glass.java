package com.dsh.screenfilter;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.PowerManager;

// Explicit On relaxes the automatic headroom check, never the device safety limits.
final class Glass {
    static final int AUTO=0, ON=1, OFF=2;
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("appearance",Context.MODE_PRIVATE);
    }
    static int mode(Context c){return prefs(c).getInt("glass",AUTO);}
    static void mode(Context c,int choice){prefs(c).edit().putInt("glass",choice).apply();}
    static boolean eligible(int choice,int sdk,boolean low,boolean saving,int heap,int cores){
        if(choice==OFF || sdk<31 || low || saving || heap<128 || cores<4)return false;
        return choice==ON || (heap>=192 && cores>=6);
    }
    static boolean enabled(Context c){
        ActivityManager am=c.getSystemService(ActivityManager.class);
        PowerManager power=c.getSystemService(PowerManager.class);
        return am!=null && power!=null && eligible(mode(c),Build.VERSION.SDK_INT,
            am.isLowRamDevice(),power.isPowerSaveMode(),am.getMemoryClass(),Runtime.getRuntime().availableProcessors());
    }

    // Two mirrored cubics per corner. The first two controls are collinear
    // with the side, giving zero curvature at each junction with a straight edge.
    static void outline(Path p,float w,float h,float radius){
        float r=Math.min(radius,Math.min(w,h)*.5f),t=r/6;
        p.rewind();
        p.moveTo(r,0);p.lineTo(w-r,0);
        p.cubicTo(w-4*t,0,w-2*t,0,w-t,t);
        p.cubicTo(w,2*t,w,4*t,w,r);
        p.lineTo(w,h-r);
        p.cubicTo(w,h-4*t,w,h-2*t,w-t,h-t);
        p.cubicTo(w-2*t,h,w-4*t,h,w-r,h);
        p.lineTo(r,h);
        p.cubicTo(4*t,h,2*t,h,t,h-t);
        p.cubicTo(0,h-2*t,0,h-4*t,0,h-r);
        p.lineTo(0,r);
        p.cubicTo(0,4*t,0,2*t,t,t);
        p.cubicTo(2*t,0,4*t,0,r,0);
        p.close();
    }

    // A short, blurred specular strip is cached separately from the sharp foreground.
    // API-specific types stay inside this implementation on older Android releases.
    private static final class Shine {
        final RenderNode light=new RenderNode("filter-highlight");
        Shine(int w,int h,int radius,boolean dark){
            int band=Math.min(h,4*radius);
            light.setPosition(0,0,w,band);
            light.setRenderEffect(RenderEffect.createBlurEffect(radius,radius,Shader.TileMode.DECAL));
            RecordingCanvas canvas=light.beginRecording();
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(dark?0x35ffffff:0x4fffffff);
            canvas.drawOval(-w*.15f,-radius,w*.78f,radius*.85f,paint);
            light.endRecording();
        }
    }
    static final class Finish extends Drawable {
        private final boolean pill,rich,dark;
        private final float density;
        private final int color;
        private final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG),edge=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape=new Path();
        private Shine shine;
        Finish(Ui ui,int color,boolean pill,boolean rich){
            this.pill=pill;this.color=color;this.rich=rich;this.dark=ui.night;density=ui.density;
            edge.setStrokeWidth(2);edge.setStyle(Paint.Style.STROKE);
        }
        private int opacity(int a){return (color&0xffffff)|(a<<24);}
        @Override protected void onBoundsChange(Rect b){
            int w=b.width(),h=b.height();
            shine=null;
            if(w<=0 || h<=0)return;
            if(pill){
                shape.rewind();shape.addRoundRect(0,0,w,h,h*.5f,h*.5f,Path.Direction.CW);
            }else outline(shape,w,h,24*density);
            if(!rich){fill.setColor(opacity(pill?248:250));return;}
            int base=pill?236:220;
            int top=Color.argb(base,Math.min(255,Color.red(color)+12),Math.min(255,Color.green(color)+12),Math.min(255,Color.blue(color)+12));
            fill.setShader(new LinearGradient(0,0,0,h,top,opacity(pill?250:237),Shader.TileMode.CLAMP));
            edge.setShader(new LinearGradient(0,0,0,h,dark?0x75ffffff:0xdeffffff,0x1affffff,Shader.TileMode.CLAMP));
        }
        @Override public void draw(Canvas c){
            Rect b=getBounds();
            if(b.isEmpty())return;
            int save=c.save();
            c.translate(b.left,b.top);
            c.drawPath(shape,fill);
            if(rich){
                c.clipPath(shape);
                if(Build.VERSION.SDK_INT>=31 && c.isHardwareAccelerated()){
                    if(shine==null)shine=new Shine(b.width(),b.height(),Math.round((pill?8:14)*density),dark);
                    c.drawRenderNode(shine.light);
                }
                c.drawPath(shape,edge);
            }
            c.restoreToCount(save);
        }
        @Override public void setAlpha(int a){fill.setAlpha(a);invalidateSelf();}
        @Override public void setColorFilter(ColorFilter cf){fill.setColorFilter(cf);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
