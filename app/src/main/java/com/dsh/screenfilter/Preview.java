package com.dsh.screenfilter;

import android.graphics.*;
import android.opengl.*;
import android.os.*;
import android.view.*;
import java.io.IOException;
import static android.opengl.GLES20.*;
import static android.opengl.EGL14.*;

// Only the current image is decoded. Reuse the GL context when paging.
final class Preview extends TextureView implements TextureView.SurfaceTextureListener {
    final Session state;
    final android.widget.ImageView backdrop;
    private Bitmap bitmap;
    final PhotoSet photos;
    private volatile int generation;
    Runnable loaded;
    int index;
    private boolean hasFrame;
    boolean visible,original;
    private Scene scene;
    Preview(Ui ui,Session state){
        super(ui.c);
        this.state=state;
        photos=new PhotoSet(ui.c);
        index=photos.position();
        backdrop=new android.widget.ImageView(ui.c);
        backdrop.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        setAlpha(0f);
        setSurfaceTextureListener(this);
    }
    void resume(){
        visible=true;
        if(bitmap==null && photos.count()>0)load(photos.position());
        else update();
    }
    void load(int i){
        index=i;
        photos.remember(i);
        int id=++generation;
        PhotoSet.execute(()->{
            if(id!=generation)return;
            try{
                Bitmap image=photos.decode(i);
                state.main.post(()->{
                    if(id!=generation || !visible)return;
                    hasFrame=false;setAlpha(0f);
                    bitmap=image;
                    backdrop.setImageBitmap(image);
                    if(loaded!=null)loaded.run();
                    if(scene!=null)scene.upload(image);
                    update();
                });
            }catch(IOException|RuntimeException e){
                state.main.post(()->{
                    if(id==generation && visible)
                        android.widget.Toast.makeText(state.app,"请重新选择预览图",1).show();
                });
            }
        });
    }
    float ratio(){return bitmap==null?1280f/845:bitmap.getWidth()/(float)bitmap.getHeight();}
    void pause(){
        visible=false;
        generation++;
        backdrop.setImageDrawable(null);bitmap=null;
        hasFrame=false;setAlpha(0f);
        if(scene!=null)scene.close();
        scene=null;
    }
    void update(){
        if(!visible || bitmap==null)return;
        boolean filtered=!original && !state.p.zeroLatency && !state.p.bypass && !state.p.neutral();
        if(!filtered){setAlpha(0f);return;}
        if(!hasFrame)setAlpha(.001f);
        if(!isAvailable())return;
        if(scene==null)scene=new Scene(getSurfaceTexture(),bitmap);
        setAlpha(hasFrame?1f:.001f);
        scene.request(state.p.copy());
    }
    public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){if(visible)update();}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture t){
        if(scene!=null)scene.close();
        scene=null;hasFrame=false;setAlpha(0f);return true;
    }
    public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){update();}
    public void onSurfaceTextureUpdated(SurfaceTexture t){
        if(!hasFrame && scene!=null){hasFrame=true;update();}
    }
    private final class Scene {
        final HandlerThread thread=new HandlerThread("Preview");
        final Handler handler;
        final Surface out;
        final float[] matrix=new float[16];
        final int[] size=new int[2];
        Program.Egl egl;
        Program pass;
        int width,height;
        volatile Params params;
        Scene(SurfaceTexture texture,Bitmap image){
            thread.start();
            handler=new Handler(thread.getLooper());
            out=new Surface(texture);

            handler.post(()->{
                try{
                    egl=new Program.Egl();
                    egl.init(false);
                    egl.target(out);
                    Program.texture(GL_TEXTURE_2D);

                    android.opengl.Matrix.setIdentityM(matrix,0);
                    matrix[5]=-1;matrix[13]=1;
                    pass=new Program(false,false);
                }catch(Exception e){
                    android.util.Log.e("ScreenFilter","Preview",e);
                    post(()->{if(scene==this)android.widget.Toast.makeText(state.app,"预览不可用，请运行自检",1).show();});
                }
            });
            upload(image);
        }
        void upload(Bitmap image){
            handler.removeCallbacks(render);
            handler.post(()->{
                if(pass==null)return;
                width=image.getWidth();height=image.getHeight();
                GLUtils.texImage2D(GL_TEXTURE_2D,0,image,0);
            });
        }
        private final Runnable render=this::draw;
        void request(Params p){
            params=p;
            handler.removeCallbacks(render);
            handler.post(render);
        }
        void draw(){
            if(pass==null || !out.isValid())return;
            eglQuerySurface(egl.display,egl.window,EGL_WIDTH,size,0);
            eglQuerySurface(egl.display,egl.window,EGL_HEIGHT,size,1);
            glViewport(0,0,size[0],size[1]);
            pass.draw(params,matrix,width,height,0);
            eglSwapBuffers(egl.display,egl.window);
        }
        void close(){
            handler.removeCallbacksAndMessages(null);
            handler.post(()->{
                if(egl!=null)egl.close();
                out.release();
                thread.quitSafely();
            });
        }
    }
}
