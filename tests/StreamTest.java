package com.dsh.screenfilter;

import android.graphics.*;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import java.nio.ByteBuffer;

// Device test with an asymmetric OES source. Never requests a projection token.
public final class StreamTest {
    static GlRenderer renderer;
    static ImageReader reader;
    static Handler main;
    static int phase;
    static boolean done;
    static final int[] colors={0xff643c1e,0xff20a342,0xff211eeb,0xffedad2c};
    static void end(String message,int status){
        if(done)return;
        done=true;
        System.out.println(message);
        if(renderer!=null)renderer.stop();
        main.postDelayed(()->{reader.close();System.exit(status);},500);
    }
    static void pixel(Image image,int x,int y,int color){
        Image.Plane plane=image.getPlanes()[0];
        ByteBuffer b=plane.getBuffer();
        int base=b.position()+plane.getRowStride()*y+plane.getPixelStride()*x;
        for(int i=0;i<4;i++){
            int expected=color >>> (i==3?24:16-8*i) & 255;
            int actual=b.get(base+i)&255;
            if(Math.abs(actual-expected)>4)
                throw new AssertionError("phase "+phase+" ("+x+","+y+") channel "+i+" got "+actual+" expected "+expected);
        }
    }
    static void pattern(Surface input){
        Canvas c=input.lockCanvas(null);
        Paint paint=new Paint();
        int w=c.getWidth()/2,h=c.getHeight()/2;
        for(int n=0;n<4;n++){
            int x=(n%2)*w,y=(n/2)*h;
            paint.setColor(colors[n]);
            c.drawRect(x,y,x+w,y+h,paint);
        }
        input.unlockCanvasAndPost(c);
    }
    public static void main(String[] args){
        Looper.prepareMainLooper();
        main=new Handler(Looper.getMainLooper());
        reader=ImageReader.newInstance(64,96,PixelFormat.RGBA_8888,3);
        Params p=new Params();
        reader.setOnImageAvailableListener(source->{
            try(Image image=source.acquireLatestImage()){
                if(image==null || done)return;
                for(int n=0;n<4;n++){
                    int x=n%2==0?12:52,y=phase==2?(n<2?36:60):(n<2?16:80);
                    pixel(image,x,y,colors[n]^(phase==0?0:0xffffff));
                }
                if(phase==0){
                    phase=1;p.set(Params.Spec.INVERT,1).set(Params.Spec.SHARPEN,50);renderer.update(p);
                }else if(phase==1){
                    phase=2;renderer.resize(96,64);
                    renderer.viewport(64,96,96,64,0,0,64,96);
                }else{
                    pixel(image,32,5,0);pixel(image,32,90,0);
                    end("PASS portrait OES, four corners, full pass, rotated input and transparent margins",0);
                }
            }catch(AssertionError | RuntimeException e){end(e.toString(),1);}
        },main);
        renderer=new GlRenderer(p,64,96,new GlRenderer.Listener(){
            public void ready(Surface input){
                if(phase==0){
                    renderer.viewport(64,96,64,96,0,0,64,96);
                    renderer.attach(reader.getSurface());
                }
                pattern(input);
            }
            public void error(String e){end(e,1);}
        });
        main.postDelayed(()->end("Frame timeout",1),90000);
        Looper.loop();
    }
}
