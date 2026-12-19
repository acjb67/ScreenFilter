package com.dsh.screenfilter;

import java.util.Arrays;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;
import static com.dsh.screenfilter.Params.Spec.*;

// The JSON key is stable across upgrades. Ordinals are used only for RAM access.
final class Params {
    enum Spec {
        EXPOSURE("exposure","曝光","uExposure",-100,100),
        BRIGHTNESS("brightness","明亮度","uBrightness",-100,100),
        CONTRAST("contrast","对比度","uContrast",-100,100),
        HIGHLIGHTS("highlights","亮点","uHighlights",-100,100),
        SHADOWS("shadows","阴影","uShadows",-100,100),
        GRAYSCALE("grayscale","灰度","uGrayscale",0,100),
        GAMMA("gamma","Gamma","uGamma",-100,100),
        SATURATION("saturation","饱和度","uSat",-100,100),
        SAT_BOOST("satBoost","饱和度增强","uSatBoost",0,100),
        VIVID("vivid","亮丽","uVivid",-100,100),
        DYN_VIVID("dynVivid","动态亮丽","uDynVivid",0,100),
        TEMPERATURE("temperature","温度","uTemp",-100,100),
        TINT_HUE("tintHue","色调","uTintHue",0,360),
        TINT_STRENGTH("tintStrength","色调强度","uTintAmt",0,100),
        HUE("hue","色相","uHueShift",-180,180),
        GAIN_R("gainR","红色通道","uGainR",0,200,100,"%"),
        GAIN_G("gainG","绿色通道","uGainG",0,200,100,"%"),
        GAIN_B("gainB","蓝色通道","uGainB",0,200,100,"%"),
        MIX_R("mixR","红","uMixR",-100,100),
        MIX_G("mixG","绿","uMixG",-100,100),
        MIX_B("mixB","蓝","uMixB",-100,100),
        MIX_C("mixC","青","uMixC",-100,100),
        MIX_M("mixM","洋红","uMixM",-100,100),
        MIX_Y("mixY","黄","uMixY",-100,100),
        SHARPEN("sharpen","锐化","uSharpen",0,100),
        CLARITY("clarity","清晰度","uClarity",0,100),
        BLOOM("bloom","泛光","uBloom",0,100),
        VIGNETTE("vignette","暗角","uVignette",0,100),
        GRAIN("grain","颗粒","uGrain",0,100),
        CHROMA("chroma","色差","uChroma",0,100),
        HDR("hdr","HDR 调色","uHDR",0,100),
        MONO("mono","黑白","uMono",0,1),
        INVERT("invert","反转色","uInvert",0,1);

        final String key,label,uniform,unit;
        final int min,max,neutral;
        Spec(String key,String label,String uniform,int min,int max){
            this(key,label,uniform,min,max,0,"");
        }
        Spec(String key,String label,String uniform,int min,int max,int neutral,String unit){
            this.key=key;this.label=label;this.uniform=uniform;
            this.min=min;this.max=max;this.neutral=neutral;this.unit=unit;
        }
        float shaderValue(int value){
            float percent=value/100f;
            return switch(this){
                case GAMMA -> Math.max(.1f,percent+1f);
                case SATURATION -> percent+1f;
                case DYN_VIVID -> percent*1.2f;
                case TINT_HUE -> value/360f;
                case HUE, MONO, INVERT -> value;
                case SHARPEN -> percent*2.5f;
                case CLARITY -> percent*1.5f;
                default -> percent;
            };
        }
    }

    static final Spec[] ALL=Spec.values();
    static final String[] TITLES={"光效","色彩","通道","六色","质感","电影"};
    static final List<Spec> BALANCE=Arrays.asList(GAIN_R,GAIN_G,GAIN_B);
    static final List<Spec> MIXER=Arrays.asList(MIX_R,MIX_G,MIX_B,MIX_C,MIX_M,MIX_Y);
    static final List<List<Spec>> GROUPS=Arrays.asList(
        Arrays.asList(EXPOSURE,BRIGHTNESS,CONTRAST,HIGHLIGHTS,SHADOWS,GRAYSCALE,GAMMA),
        Arrays.asList(SATURATION,SAT_BOOST,VIVID,DYN_VIVID,TEMPERATURE,TINT_HUE,TINT_STRENGTH,HUE),
        BALANCE,MIXER,Arrays.asList(SHARPEN,CLARITY,BLOOM,VIGNETTE,GRAIN,CHROMA),
        Arrays.asList(HDR,MONO,INVERT));

    private static final int[] NEUTRAL=new int[ALL.length];
    static { for(Spec s:ALL)NEUTRAL[s.ordinal()]=s.neutral; }
    private final int[] values;
    int quality=2,fpsCap;
    boolean bypass,zeroLatency;

    Params(){values=NEUTRAL.clone();}
    private Params(Params p){
        values=p.values.clone();
        quality=p.quality;fpsCap=p.fpsCap;bypass=p.bypass;zeroLatency=p.zeroLatency;
    }
    Params copy(){return new Params(this);}
    int get(Spec spec){return values[spec.ordinal()];}
    Params set(Spec spec,int value){
        values[spec.ordinal()]=Math.min(spec.max,Math.max(spec.min,value));
        return this;
    }
    boolean sameLook(Params other){return Arrays.equals(values,other.values);}
    boolean neutral(){return Arrays.equals(values,NEUTRAL);}
    boolean needsFullPass(){return (get(SHARPEN)|get(CLARITY)|get(BLOOM)|get(CHROMA)|get(GRAIN))!=0;}
    void applyLook(Params look){
        System.arraycopy(look.values,0,values,0,values.length);
        bypass=false;
    }
    JSONObject toJson(){
        try{
            JSONObject out=new JSONObject();
            for(Spec s:ALL){
                if(s.max==1)out.put(s.key,get(s)!=0);
                else out.put(s.key,get(s));
            }
            return out.put("quality",quality).put("fpsCap",fpsCap)
                .put("bypass",bypass).put("zeroLatency",zeroLatency);
        }catch(JSONException e){throw new IllegalStateException(e);}
    }
    static Params fromJson(JSONObject data){
        Params p=new Params();
        if(data==null)return p;
        for(Spec s:ALL){
            if(s.max==1)p.set(s,data.optBoolean(s.key)?1:0);
            else p.set(s,data.optInt(s.key,s.neutral));
        }
        p.quality=Math.max(0,Math.min(2,data.optInt("quality",2)));
        p.fpsCap=data.optInt("fpsCap");
        p.bypass=data.optBoolean("bypass");p.zeroLatency=data.optBoolean("zeroLatency");
        return p;
    }
}
