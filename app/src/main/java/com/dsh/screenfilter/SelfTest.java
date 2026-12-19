package com.dsh.screenfilter;

import static android.opengl.GLES20.*;
import android.opengl.Matrix;
import java.nio.ByteBuffer;
import java.util.Arrays;
import static com.dsh.screenfilter.Params.Spec.*;

final class SelfTest {
    private final float[] identity=new float[16];
    private final ByteBuffer pixel=ByteBuffer.allocateDirect(4);
    private int checks;
    private Program program;
    private static final int[] SAMPLE={106,68,38};

    String run(){
        Matrix.setIdentityM(identity,0);
        try(Program.Egl egl=new Program.Egl()){
            egl.init(true);
            glViewport(0,0,1,1);
            Program.texture(GL_TEXTURE_2D);
            for(boolean lite:new boolean[]{false,true}){
                new Program(true,lite);
                program=new Program(false,lite);
                verify("原色",new Params(),SAMPLE,SAMPLE);
                verify("饱和度",param(SATURATION,-100),SAMPLE,new int[]{74,74,74});
                verify("黑白",param(MONO,1),SAMPLE,new int[]{74,74,74});
                verify("反转",param(INVERT,1),SAMPLE,new int[]{149,187,217});
                verify("曝光 +",param(EXPOSURE,50),SAMPLE,new int[]{212,136,76});
                verify("曝光 −",param(EXPOSURE,-50),SAMPLE,new int[]{53,34,19});
                verify("色相中性灰",param(HUE,90),new int[]{128,128,128},new int[]{128,128,128});
                for(int i=0;i<3;i++)for(int gain:new int[]{0,200}){
                    int[] expected=SAMPLE.clone();
                    expected[i]=expected[i]*gain/100;
                    verify("通道",param(Params.BALANCE.get(i),gain),SAMPLE,expected);
                }
                int[][] colors={{150,90,90},{90,150,90},{90,90,150},{90,150,150},{150,90,150},{150,150,90}};
                for(int j=0;j<6;j++){
                    Params.Spec spec=Params.MIXER.get(j);
                    int[] c=colors[j];
                    int y=Math.round((c[0]*.2126f+c[1]*.7152f+c[2]*.0722f)*.75f);
                    verify(spec.label+"减色",param(spec,-100),c,new int[]{y,y,y});
                    int[] other=colors[(j+1)%6];
                    verify(spec.label+"隔离",param(spec,-100),other,other);
                    int[] enhanced=sample(param(spec,100),c);
                    int max=Math.max(enhanced[0],Math.max(enhanced[1],enhanced[2]));
                    int min=Math.min(enhanced[0],Math.min(enhanced[1],enhanced[2]));
                    if(max-min<95)throw new IllegalStateException(spec.label+"增强");
                    checks++;
                }
                Params heavy=new Params();
                heavy.set(SHARPEN,70).set(BLOOM,70).set(GRAIN,70).set(CLARITY,70).set(CHROMA,70).set(INVERT,1);
                heavy.bypass=true;
                verify("原画旁路",heavy,SAMPLE,SAMPLE);
                heavy=heavy.copy();
                heavy.bypass=false;
                sample(heavy,SAMPLE);
                checks++;
            }
            return checks+" 项通过\n全量与精简着色器、RGB 通道、六色、原画旁路与组合绘制均通过。";
        } catch(RuntimeException e) {
            return "自检失败 · 已通过 "+checks+" 项\n"+e.getMessage();
        }
    }
    private Params param(Params.Spec key,int value){Params p=new Params();p.set(key,value);return p;}
    private void verify(String name,Params p,int[] rgb,int[] expected){
        int[] actual=sample(p,rgb);
        for(int i=0;i<3;i++)if(Math.abs(expected[i]-actual[i])>4)
            throw new IllegalStateException(name+" 预期 "+Arrays.toString(expected)+" 实测 "+Arrays.toString(actual));
        checks++;
    }
    private int[] sample(Params p,int[] rgb){
        pixel.clear();
        for(int c:rgb)pixel.put((byte)c);
        pixel.put((byte)255).rewind();
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,1,1,0,GL_RGBA,GL_UNSIGNED_BYTE,pixel);
        program.draw(p,identity,1,1,0);
        glReadPixels(0,0,1,1,GL_RGBA,GL_UNSIGNED_BYTE,pixel);
        if(glGetError()!=GL_NO_ERROR || (pixel.get(3)&255)!=255)throw new IllegalStateException("像素回读失败");
        return new int[]{pixel.get(0)&255,pixel.get(1)&255,pixel.get(2)&255};
    }
}
