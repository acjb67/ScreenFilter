package com.dsh.screenfilter;

import android.graphics.SurfaceTexture;
import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;
import android.opengl.GLES11Ext;
import android.os.*;
import android.view.Surface;
import java.util.concurrent.atomic.AtomicBoolean;

// Only this looper touches EGL or the input queue. It never blocks waiting for a frame.
final class GlRenderer {
    interface Listener {
        void ready(Surface input);
        void error(String reason);
        default void resumed(){}
    }
    private final Listener listener;
    private final HandlerThread thread = new HandlerThread("ScreenFilter-GL",android.os.Process.THREAD_PRIORITY_DISPLAY);
    private final Handler worker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean queued = new AtomicBoolean();
    private final Cadence cadence=new Cadence();
    private Surface output;
    private float maxRate,vote;
    private boolean saving;
    private long lastVote,activeAt;
    private boolean watching;
    private final FramePacer pacer = new FramePacer();
    private final float[] matrix = new float[16];
    private final int[] size = new int[2];
    private volatile boolean closed;
    private volatile Params params;
    private Program.Egl egl;
    private Program full,lite;
    private SurfaceTexture input;
    private Surface source;
    private int width,height,texture,count;
    private final FrameGeometry.Port port=new FrameGeometry.Port();
    private int displayW,displayH,contentW,contentH,left,top,expectedW,expectedH;
    private volatile int requested,producer;
    private int applied;
    private volatile int submitted=-1;
    long currentFrame(){return submitted==requested?lastFrame:0;}
    private long stamp,start;
    private boolean dirty,received,first=true;
    private int geometryRetry=-1;
    volatile long lastFrame;
    volatile int fps, latency;
    volatile float sampled;
    private final Runnable idle=new Runnable(){
        public void run(){
            if(closed)return;
            long left=400-(SystemClock.uptimeMillis()-activeAt);
            if(left>0){worker.postDelayed(this,left);return;}
            resetRate();
        }
    };
    private void resetRate(){
        worker.removeCallbacks(idle);watching=false;
        cadence.reset();sampled=0;start=0;count=0;fps=0;
        request(0);
    }
    void policy(float max,boolean saver){
        worker.post(()->{
            if(closed)return;
            maxRate=max;saving=saver;
            request(Cadence.vote(sampled,params.fpsCap,max,saver));
        });
    }
    private void request(float rate){
        if(Build.VERSION.SDK_INT<30 || vote==rate)return;
        Surface surface=output;
        if(surface==null || !surface.isValid()){vote=0;return;}
        long now=SystemClock.uptimeMillis();
        // Avoid mode oscillation. Releases take effect immediately.
        if(rate>0 && vote>0 && now-lastVote<120)return;
        lastVote=now;
        try{
            if(Build.VERSION.SDK_INT>=31)
                surface.setFrameRate(rate,Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS);
            else surface.setFrameRate(rate,Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
            vote=rate;
        }catch(IllegalArgumentException | IllegalStateException | UnsupportedOperationException e){
            // Some compositors and TextureView producers do not accept votes.
            vote=rate;
        }
    }
    private final Runnable drawTask = () -> {
        queued.set(false);
        if(closed || input==null)return;
        try { render(); } catch(RuntimeException e){ if(!closed && applied==requested && output!=null && output.isValid())fail(e); }
    };

    GlRenderer(Params p,int w,int h,Listener callback) {
        listener=callback;
        params=p.copy();
        width=w;
        height=h;
        thread.start();
        worker=new Handler(thread.getLooper());
        worker.post(()->{
            if(closed)return;
            try {
                egl=new Program.Egl();
                egl.init(false);
                full=new Program(true,false);
                try { lite=new Program(true,true); } catch(IllegalStateException ignored){lite=full;}
                if(producer==0)createInput(0,w,h);
            } catch(RuntimeException e){ fail(e); }
        });
    }

    void update(Params p){
        params=p.copy();
        worker.removeCallbacks(redraw);
        worker.post(redraw);
    }
    private final Runnable redraw = ()->{
        if(closed)return;
        if(params.bypass)resetRate();
        dirty=true;queue(0);
    };
    private void queue(long delay){
        if(!closed && queued.compareAndSet(false,true))worker.postDelayed(drawTask,delay);
    }
    private void createInput(int id,int w,int h){
        // Only the capture queue changes size. Keep EGL, programs, output and projection.
        if(input!=null){
            input.setOnFrameAvailableListener(null);
            source.release();input.release();
            glDeleteTextures(1,new int[]{texture},0);
        }
        width=w;height=h;stamp=0;received=false;first=true;
        texture=Program.texture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES);
        input=new SurfaceTexture(texture);
        input.setDefaultBufferSize(w,h);
        input.setOnFrameAvailableListener(t->{
            if(t==input && id==producer){received=true;queue(0);}
        },worker);
        Surface next=source=new Surface(input);
        main.post(()->{if(!closed && producer==id)listener.ready(next);});
    }
    // Changes are issued by the main thread. Invalidate the old frame before posting to GL.
    void resize(int w,int h){
        int id=++producer,version=++requested;
        worker.post(()->{
            if(closed || egl==null || id!=producer)return;
            try{
                resetRate();pacer.reset();size[0]=0;
                createInput(id,w,h);
                applied=version;
            }catch(RuntimeException e){fail(e);}
        });
    }
    void viewport(int sw,int sh,int cw,int ch,int x,int y,int ow,int oh){
        int version=++requested;
        worker.post(()->{
            if(closed)return;
            displayW=sw;displayH=sh;contentW=cw;contentH=ch;
            left=x;top=y;expectedW=ow;expectedH=oh;
            size[0]=0;applied=version;
            redraw.run();
        });
    }
    void attach(Surface out) {
        int version=++requested;
        worker.post(()->{
            if(closed || egl==null)return;
            try{
                resetRate();output=null;vote=0;
                egl.target(out);
                output=out;
                size[0]=0;applied=version;
                pacer.reset();
                if(out!=null)redraw.run();
            }catch(RuntimeException e){
                if(out!=null && out.isValid() && version==requested)fail(e);
            }
        });
    }
    private boolean configurePort(){
        if(!eglQuerySurface(egl.display,egl.window,EGL_WIDTH,size,0) ||
           !eglQuerySurface(egl.display,egl.window,EGL_HEIGHT,size,1) ||
           !port.fit(contentW>0?contentW:width,contentH>0?contentH:height,
                   displayW,displayH,left,top,size[0],size[1])){
            size[0]=0;return false;
        }
        glViewport(port.x,port.y,port.width,port.height);
        return true;
    }
    private void render(){
        int version=applied;
        if(!received || version!=requested || egl.window==EGL_NO_SURFACE || output==null || !output.isValid())return;
        Params p=params;
        long now=System.nanoTime();
        long wait=pacer.delay(now,p.fpsCap);
        if(wait>0){queue(wait);return;}
        glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture);
        input.updateTexImage();
        long ts=input.getTimestamp();
        // Frame availability is authoritative. Some producers begin at timestamp zero.
        if(!first && ts!=0 && ts==stamp && !dirty)return;
        boolean fresh=first || stamp!=ts;
        first=false;
        stamp=ts;dirty=false;
        if(p.bypass)return; // Keep draining the input without rendering an invisible layer.
        if(fresh)sampled=cadence.sample(ts);
        request(Cadence.vote(sampled,p.fpsCap,maxRate,saving));
        input.getTransformMatrix(matrix);
        if((size[0]==0 && !configurePort()) ||
                (expectedW>0 && (expectedW!=size[0] || expectedH!=size[1]))){
            // A resize may take effect on the next dequeue. Never publish the clear.
            glClearColor(0,0,0,0);glClear(GL_COLOR_BUFFER_BIT);
            eglSwapBuffers(egl.display,egl.window);
            size[0]=0;
            if(geometryRetry!=version){geometryRetry=version;dirty=true;queue(0);}
            return;
        }
        if(port.x!=0 || port.y!=0 || port.width!=size[0] || port.height!=size[1]){
            glClearColor(0,0,0,0);glClear(GL_COLOR_BUFFER_BIT);
        }
        Program pass=p.needsFullPass()?full:lite;
        pass.draw(p,matrix,width,height,(now%100000000000L)*1e-9f);
        if(version!=requested || !eglSwapBuffers(egl.display,egl.window) || version!=requested)return;
        pacer.presented(now,p.fpsCap);
        long end=System.nanoTime();
        if(fresh && ts>0)latency=(int)Math.max(0,Math.min(999,(end-ts)/1000000));
        activeAt=lastFrame=SystemClock.uptimeMillis();
        boolean notify=!watching || submitted!=version;
        submitted=version;
        if(!watching){watching=true;worker.postDelayed(idle,400);}
        if(notify)main.post(()->{if(!closed && requested==version)listener.resumed();});
        if(start==0){start=end;count=0;}
        else {
            count++;
            if(end-start<250_000_000L)return;
            fps=Math.round(count*1_000_000_000f/(end-start));
            start=end;count=0;
        }
    }
    private void fail(RuntimeException e) {
        android.util.Log.e("ScreenFilter","GL",e);
        main.post(()->{if(!closed)listener.error("图形初始化或绘制失败，请切换到叠加模式");});
    }
    void retire(Surface surface,SurfaceTexture texture){
        // The TextureView transfers ownership in onSurfaceTextureDestroyed. Wait for
        // pending swaps on this looper without blocking the main thread.
        ++requested;
        Runnable release=()->{
            try{
                if(output==surface && egl!=null){
                    resetRate();output=null;egl.target(null);
                }
            }catch(RuntimeException e){android.util.Log.w("ScreenFilter","detach",e);}
            finally{surface.release();texture.release();}
        };
        if(!worker.post(release)){surface.release();texture.release();}
    }
    void stop(){
        if(closed)return;
        closed=true;
        worker.removeCallbacks(drawTask);worker.removeCallbacks(idle);worker.removeCallbacks(redraw);
        worker.post(()->{
            resetRate();output=null;
            if(input!=null)input.setOnFrameAvailableListener(null);
            if(source!=null)source.release();
            if(input!=null)input.release();
            if(egl!=null)egl.close();
            thread.quitSafely();
        });
    }
}
