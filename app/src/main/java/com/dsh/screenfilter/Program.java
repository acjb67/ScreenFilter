package com.dsh.screenfilter;

import static android.opengl.GLES20.*;
import static android.opengl.EGL14.*;
import android.opengl.*;
import java.nio.*;
import java.util.HashMap;

final class Program {
    private final int id;
    private final HashMap<String,Integer> uniforms = new HashMap<>();
    private final FloatBuffer quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final FloatBuffer uv = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private Params previous;

    static final class Egl implements AutoCloseable {
        final EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        EGLContext context = EGL_NO_CONTEXT;
        EGLSurface scratch = EGL_NO_SURFACE, window = EGL_NO_SURFACE;
        EGLConfig config;
        void init(boolean offscreen) {
            int[] count = new int[2];
            EGLConfig[] configs = new EGLConfig[1];
            check(eglInitialize(display,count,0,count,1));
            check(eglChooseConfig(display,new int[]{EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,
                    EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_PBUFFER_BIT | (offscreen?0:EGL_WINDOW_BIT),EGL_NONE},
                    0, configs,0,1,count,0) && count[0]>0);
            config=configs[0];
            context=eglCreateContext(display,config,EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
            scratch=eglCreatePbufferSurface(display,config,new int[]{EGL_WIDTH,4,EGL_HEIGHT,4,EGL_NONE},0);
            check(context!=EGL_NO_CONTEXT && scratch!=EGL_NO_SURFACE && eglMakeCurrent(display,scratch,scratch,context));
        }
        void target(android.view.Surface surface) {
            check(eglMakeCurrent(display,scratch,scratch,context));
            if(window!=EGL_NO_SURFACE) eglDestroySurface(display,window);
            window=EGL_NO_SURFACE;
            if(surface==null)return;
            window=eglCreateWindowSurface(display,config,surface,new int[]{EGL_NONE},0);
            check(window!=EGL_NO_SURFACE && eglMakeCurrent(display,window,window,context));
            eglSwapInterval(display,0);
        }
        static void check(boolean ok) {
            if(!ok)throw new IllegalStateException("EGL 0x"+Integer.toHexString(eglGetError()));
        }
        public void close(){
            if(display==EGL_NO_DISPLAY)return;
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if(window!=EGL_NO_SURFACE)eglDestroySurface(display,window);
            if(scratch!=EGL_NO_SURFACE)eglDestroySurface(display,scratch);
            if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
            eglReleaseThread();
            eglTerminate(display);
        }
    }
    static int texture(int target) {
        int[] handles = new int[1];
        glGenTextures(1,handles,0);
        glBindTexture(target,handles[0]);
        glTexParameteri(target,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(target,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(target,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(target,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        return handles[0];
    }
    static int compile(int kind,String source){
        int shader=glCreateShader(kind);
        glShaderSource(shader,source);
        glCompileShader(shader);
        int[] ok=new int[1];
        glGetShaderiv(shader,GL_COMPILE_STATUS,ok,0);
        if(ok[0]==0)throw new IllegalStateException(glGetShaderInfoLog(shader));
        return shader;
    }
    Program(boolean external, boolean lite){
        int v=compile(GL_VERTEX_SHADER,Shaders.VERTEX);
        int f=compile(GL_FRAGMENT_SHADER,Shaders.fragment(external,lite));
        id=glCreateProgram();
        glAttachShader(id,v);
        glAttachShader(id,f);
        glBindAttribLocation(id,0,"aPos");
        glBindAttribLocation(id,1,"aTex");
        glLinkProgram(id);
        glDeleteShader(v);
        glDeleteShader(f);
        int[] ok=new int[1];
        glGetProgramiv(id,GL_LINK_STATUS,ok,0);
        if(ok[0]==0)throw new IllegalStateException(glGetProgramInfoLog(id));
        quad.put(new float[]{-1,-1,1,-1,-1,1,1,1}).rewind();
        uv.put(new float[]{0,0,1,0,0,1,1,1}).rewind();
    }
    void draw(Params p,float[] matrix,int w,int h,float seconds) {
        glUseProgram(id);
        glUniformMatrix4fv(get("uMatrix"),1,false,matrix,0);
        // Transform the two one-pixel vectors with the same producer matrix as the UVs.
        glUniform2f(get("uStepX"),matrix[0]/w,matrix[1]/w);
        glUniform2f(get("uStepY"),matrix[4]/h,matrix[5]/h);
        glUniform2f(get("uCenter"),matrix[12]+.5f*(matrix[0]+matrix[4]),matrix[13]+.5f*(matrix[1]+matrix[5]));
        if(p.get(Params.Spec.GRAIN)>0) f("uTime",seconds);
        if(previous!=p){ upload(p); previous=p; }
        glEnableVertexAttribArray(0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(0,2,GL_FLOAT,false,0,quad);
        glVertexAttribPointer(1,2,GL_FLOAT,false,0,uv);
        glDrawArrays(GL_TRIANGLE_STRIP,0,4);
    }
    int get(String name) {
        Integer loc=uniforms.get(name);
        if(loc==null)uniforms.put(name,loc=glGetUniformLocation(id,name));
        return loc;
    }
    void f(String name,float value){glUniform1f(get(name),value);}
    private void upload(Params params) {
        for(Params.Spec s:Params.ALL)f(s.uniform,s.shaderValue(params.get(s)));
        f("uBypass",params.bypass?1f:0f);
    }
}
