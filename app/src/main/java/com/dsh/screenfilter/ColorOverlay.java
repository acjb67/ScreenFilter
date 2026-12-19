package com.dsh.screenfilter;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import static com.dsh.screenfilter.Params.Spec.*;

final class ColorOverlay extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] tint={0,.85f,1};
    private Params params;
    ColorOverlay(Context c){super(c);}
    void setParams(Params value){params=value;invalidate();}

    private void wash(Canvas canvas,int color,int alpha){
        paint.setColor(color);
        paint.setAlpha(alpha);
        canvas.drawRect(0,0,getWidth(),getHeight(),paint);
    }
    @Override protected void onDraw(Canvas canvas){
        if(params==null || params.bypass)return;
        float light=(params.get(BRIGHTNESS)+params.get(EXPOSURE)*.7f)/100f;
        if(light<0)wash(canvas,Color.BLACK,(int)Math.min(225,-light*200));
        if(light>0)wash(canvas,Color.WHITE,(int)(light*90));
        int temp=params.get(TEMPERATURE),strength=params.get(TINT_STRENGTH);
        if(Math.abs(temp)>2)wash(canvas,temp>0?-30165:-13927425,(int)(Math.abs(temp)/100f*80));
        if(strength>2){
            tint[0]=params.get(TINT_HUE)%360;
            wash(canvas,Color.HSVToColor(tint),(int)(strength/100f*70));
        }
        int vignette=params.get(VIGNETTE);
        if(vignette>2){
            float x=getWidth()/2f,y=getHeight()/2f;
            int edge=Color.argb((int)(vignette/100f*220),0,0,0);
            paint.setShader(new RadialGradient(x,y,(float)Math.hypot(x,y),
                new int[]{0,0,edge},new float[]{0,.55f,1},Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,getWidth(),getHeight(),paint);
            paint.setShader(null);
        }
    }
}
