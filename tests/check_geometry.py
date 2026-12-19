"""Linux headless EGL test. Run with EGL_PLATFORM=surfaceless and Mesa GLESv2."""
from ctypes import *
from pathlib import Path
import re
E=CDLL('libEGL.so.1')
G=CDLL('libGLESv2.so.2')
I,U,F,P,S=c_int,c_uint,c_float,c_void_p,c_char_p
def ints(*a):return (I*len(a))(*a)
def floats(*a):return (F*len(a))(*a)
def bind(lib,n,ret,*args):
    f=getattr(lib,n)
    f.restype=ret;f.argtypes=args
    return f
d=bind(E,'eglGetDisplay',P,P)(None)
assert bind(E,'eglInitialize',U,P,P,P)(d,None,None)
end=0x3038
cfg=P();num=I()
assert bind(E,'eglChooseConfig',U,P,P,P,I,P)(d,ints(0x3033,1,0x3040,4,0x3024,8,0x3023,8,0x3022,8,0x3021,8,end),byref(cfg),1,byref(num)) and num.value
surface=bind(E,'eglCreatePbufferSurface',P,P,P,P)(d,cfg,ints(0x3057,128,0x3056,128,end))
ctx=bind(E,'eglCreateContext',P,P,P,P,P)(d,cfg,None,ints(0x3098,2,end))
assert bind(E,'eglMakeCurrent',U,P,P,P,P)(d,surface,surface,ctx)
print(bind(G,'glGetString',S,U)(0x1F01).decode(),flush=True)
proc=bind(E,'eglGetProcAddress',P,S)
def ext(name,r,*a):return CFUNCTYPE(r,*a)(proc(name.encode()))
image=ext('eglCreateImageKHR',P,P,P,U,P,P)
destroy=ext('eglDestroyImageKHR',U,P,P)
target=ext('glEGLImageTargetTexture2DOES',None,U,P)
src=(Path(__file__).resolve().parents[1]/'app/src/main/java/com/dsh/screenfilter/Shaders.java').read_text()
vert,body=re.findall('"""(.*?)"""',src,re.S)
def shader(kind,source):
    sh=G.glCreateShader(kind)
    G.glShaderSource(sh,1,byref(S(source.encode())),None)
    G.glCompileShader(sh)
    ok=I();G.glGetShaderiv(sh,0x8B81,byref(ok))
    if not ok.value:
        b=create_string_buffer(8192);G.glGetShaderInfoLog(sh,8192,None,b);raise Exception(b.value)
    return sh
def program(lite,oes):
    fragment=('#extension GL_OES_EGL_image_external : require\n' if oes else '')+('#define LIGHT_PASS 1\n' if lite else '')+(body if oes else body.replace('samplerExternalOES','sampler2D'))
    p=G.glCreateProgram()
    G.glAttachShader(p,shader(0x8b31,vert));G.glAttachShader(p,shader(0x8b30,fragment))
    G.glBindAttribLocation(p,0,b'aPos');G.glBindAttribLocation(p,1,b'aTex')
    G.glLinkProgram(p)
    ok=I();G.glGetProgramiv(p,0x8b82,byref(ok));assert ok.value
    return p
def texture(t):
    name=U();G.glGenTextures(1,byref(name));G.glBindTexture(t,name)
    for k,v in [(0x2800,0x2601),(0x2801,0x2601),(0x2802,0x812F),(0x2803,0x812F)]:
        G.glTexParameteri(t,k,v)
    return name
pos=floats(-1,-1,1,-1,-1,1,1,1)
uv=floats(0,0,1,0,0,1,1,1)
for i,v in enumerate((pos,uv)):
    G.glEnableVertexAttribArray(i);G.glVertexAttribPointer(i,2,0x1406,0,0,v)
# Matrix columns include the OES producer transform, never a second flip.
matrices=[(1,0,0,1,0,0),(1,0,0,-1,0,1),(0,1,-1,0,1,0),(-1,0,0,-1,1,1),(0,-1,1,0,0,1)]
cases=0
for oes in (False,True):
 for lite in (True,False):
    p=program(lite,oes);G.glUseProgram(p)
    def loc(s):return G.glGetUniformLocation(p,s.encode())
    for s in ['uGamma','uSat','uGainR','uGainG','uGainB']:
        G.glUniform1f(loc(s),F(1))
    for w,h in ((48,96),(96,48),(63,93)):
        for a,b,c,e,x,y in matrices:
            tw,th=(h,w) if b else (w,h)
            buf=(c_ubyte*(4*tw*th))()
            colors=[(221,21,32,255),(4,225,51,255),(27,44,212,255),(239,164,42,255)]
            for j in range(th):
                for i in range(tw):
                    k=4*(j*tw+i);buf[k:k+4]=colors[int(i>=tw//2)+2*int(j>=th//2)]
            tex=texture(0xde1);G.glTexImage2D(0xde1,0,0x1908,tw,th,0,0x1908,0x1401,buf)
            if oes:
                img=image(d,ctx,0x30b1,tex.value,ints(0x30d2,1,end));assert img
                external=texture(0x8d65);target(0x8d65,img)
            G.glViewport(0,0,w,h)
            G.glUniformMatrix4fv(loc('uMatrix'),1,0,floats(a,b,0,0,c,e,0,0,0,0,1,0,x,y,0,1))
            G.glUniform2f(loc('uStepX'),F(a/w),F(b/w))
            G.glUniform2f(loc('uStepY'),F(c/h),F(e/h))
            for sharp in ([0] if lite else [0,0.75]):
                G.glUniform1f(loc('uSharpen'),F(sharp))
                G.glDrawArrays(5,0,4)
                result=(c_ubyte*(4*w*h))()
                G.glReadPixels(0,0,w,h,0x1908,0x1401,result)
                assert G.glGetError()==0
                for j in (0,h//4,3*h//4,h-1):
                    for i in (0,w//4,3*w//4,w-1):
                        u=(i+.5)/w;v=(j+.5)/h
                        ix=int(tw*(a*u+c*v+x));iy=int(th*(b*u+e*v+y))
                        expected=colors[int(ix>=tw//2)+2*int(iy>=th//2)]
                        k=4*(w*j+i)
                        assert max(abs(m-n) for m,n in zip(result[k:k+4],expected))<=3,(oes,lite,w,h,i,j,result[k:k+4],expected)
                cases+=1
            if oes:
                G.glDeleteTextures(1,byref(external));destroy(d,img)
            G.glDeleteTextures(1,byref(tex))
    print('PASS', 'OES' if oes else '2D','lite' if lite else 'full',flush=True)
print('PASS',cases,'renders;',cases*16,'RGBA probes')
