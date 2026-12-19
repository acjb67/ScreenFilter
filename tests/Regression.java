package com.dsh.screenfilter;

import java.util.HashSet;
import org.json.JSONObject;

public class Regression {
    static void check(boolean ok,String name) {
        if(!ok)throw new AssertionError(name);
    }
    static boolean equalSettings(JSONObject actual,JSONObject expected)throws Exception{
        if(actual.length()!=expected.length())return false;
        for(var it=expected.keys();it.hasNext();){
            String key=it.next();
            if(!expected.get(key).equals(actual.get(key)))return false;
        }
        return true;
    }
    public static void main(String[] args)throws Exception {
        FrameGeometry model=new FrameGeometry();
        FrameGeometry.Port port=new FrameGeometry.Port();
        for(int n=0;n<200;n++){
            int w=n%2==0?1080:2400,h=n%2==0?2400:1080;
            model.display(w,h);
            check(model.contentW==w && model.contentH==h,"full display resize");
            check(port.fit(w,h,w,h,0,0,w,h),"full viewport");
            check(port.width==w && port.height==h && port.x==0 && port.y==0,"no stretch");
            check(!port.fit(w,h,w,h,0,0,h,w),"old orientation suppressed");
            model.capture(w,h);
        }
        model.capture(1080,2016);
        model.display(1080,2400);
        check(model.contentW==1080 && model.contentH==2016,"single-app dimensions preserved");
        model.capture(0,0);
        check(model.contentH==2016,"ignore zero");
        check(port.fit(1080,2016,1080,2400,0,0,1080,2400) && port.x==0 && port.y==192,"letterbox");
        check(port.fit(1080,2400,1080,2400,0,80,1080,2160) &&
            port.y==-160 && port.height==2400,"asymmetric insets");
        check(port.fit(1920,1080,1080,2400,0,0,1080,2400) &&
            port.height==608 && port.width==1080 && port.y==896,"landscape in portrait");
        check(port.fit(1080,2400,2400,1080,0,0,2400,1080) &&
            port.width==486 && port.height==1080 && port.x==957,"portrait in landscape");
        check(!port.fit(1080,2400,1080,2400,0,0,0,0),"surface unavailable");
        for(int n=15;n<4096;n+=2) {
            check(FrameGeometry.pixels(n,2)==n,"native odd resolution");
            check(Math.abs(FrameGeometry.pixels(n,1)-n*.7)<1.01,"standard rounding");
            check(Math.abs(FrameGeometry.pixels(n,0)-n*.5)<1.01,"half rounding");
        }
        System.out.println("PASS 200 geometry changes, old orientation rejection, asymmetric insets, fit and scaling");
        Params p=new Params();
        HashSet<String> fields=new HashSet<>();
        for(var group:Params.GROUPS)for(Params.Spec spec:group){
            String key=spec.key;
            check(fields.add(key),key);
            check(p.get(spec)==spec.neutral,"default "+key);
            for(int value:new int[]{spec.min,spec.max,spec.neutral}){
                p.set(spec,value);
                Params restored=Params.fromJson(new JSONObject(p.toJson().toString()));
                check(p.copy().get(spec)==value && restored.get(spec)==value,"save "+key);
            }
        }
        check(fields.size()==33,"count");
        p.zeroLatency=true;p.fpsCap=165;p.quality=0;p.bypass=true;
        Params q=Params.fromJson(new JSONObject(p.toJson().toString()));
        check(q.zeroLatency&&q.fpsCap==165&&q.quality==0&&q.bypass,"state");
        check(Presets.builtin().size()==9,"presets");
        for(Presets.Item item:Presets.builtin()){
            q.applyLook(item.params);
            check(q.zeroLatency&&q.fpsCap==165&&q.quality==0&&!q.bypass,"preset overrides runtime");
            for(Params.Spec spec:Params.ALL)check(q.get(spec)==item.params.get(spec),spec.key);
        }
        JSONObject fixture=new JSONObject(java.nio.file.Files.readString(java.nio.file.Path.of("tests/fixtures/v15.json")));
        var legacy=fixture.getJSONObject("current");
        Params old=Params.fromJson(legacy);
        check(equalSettings(old.toJson(),legacy),"v1.5 current parameters");
        int iLook=0;
        for(var item:Presets.builtin()){
            check(item.name.equals(fixture.getJSONArray("names").getString(iLook)),"old name");
            check(equalSettings(item.params.toJson(),fixture.getJSONArray("looks").getJSONObject(iLook)),item.name);
            iLook++;
        }
        check(Params.fromJson(new JSONObject()).neutral(),"missing field defaults");
        check(old.needsFullPass(),"full pass");
        Params independent=old.copy();
        independent.applyLook(new Params());
        check(!independent.needsFullPass() && independent.neutral() && !old.neutral(),"separate render snapshot");
        check(equalSettings(old.toJson(),legacy),"unchanged after copy");
        String shader=java.nio.file.Files.readString(java.nio.file.Path.of("app/src/main/java/com/dsh/screenfilter/Shaders.java"));
        HashSet<String> uniforms=new HashSet<>();
        for(var spec:Params.ALL){
            check(uniforms.add(spec.uniform) && shader.contains(spec.uniform),spec.uniform);
            for(int v: new int[]{spec.min,spec.max,spec.neutral}){
                float expected=switch(spec.key){
                    case "gamma" -> Math.max(.1f,v/100f+1);
                    case "saturation" -> v/100f+1;
                    case "dynVivid" -> v/100f*1.2f;
                    case "tintHue" -> v/360f;
                    case "hue","mono","invert" -> v;
                    case "sharpen" -> v/100f*2.5f;
                    case "clarity" -> v/100f*1.5f;
                    default -> v/100f;
                };
                check(Math.abs(spec.shaderValue(v)-expected)<.000001f,"shader mapping "+spec.key);
            }
        }
        System.out.println("PASS v1.5 settings and all 9 original looks, independent snapshots and 99 shader mapping checks");
        for(int fps:new int[]{0,15,30,60,90,120,144,165}){
            FramePacer limiter=new FramePacer();
            int frames=0;
            for(int i=0;i<1650;i++){
                long t=1000000000L+i*1000000000L/165;
                if(limiter.delay(t,fps)==0){frames++;limiter.presented(t,fps);}
            }
            check(Math.abs(frames-(fps==0?1650:fps*10))<=1,"cap "+fps+" count "+frames);
            limiter.reset();check(limiter.delay(0,fps)==0,"reset");
        }
        Cadence clock=new Cadence();
        long stamp=1_000_000_000L;
        float measured=clock.sample(stamp);
        for(float hz:new float[]{59.94f,90,120,144,165,60,30,120,240}){
            for(int i=0;i<12;i++){
                stamp+=Math.round(1_000_000_000f/hz);
                measured=clock.sample(stamp);
                check(clock.sample(stamp)==measured,"duplicate");
                if(i>=2)check(Math.abs(measured-hz)<.1,"switch to "+hz+" measured "+measured);
            }
            check(Math.abs(Cadence.vote(measured,0,240,false)-hz)<.11,"auto "+hz);
            check(Cadence.vote(measured,0,240,true)==0,"power");
            check(Cadence.vote(measured,60,240,false)<=60,"manual");
            check(Cadence.vote(measured,0,90,false)<=90,"panel");
            stamp+=Math.round(2_000_000_000f/hz);
            check(Math.abs(clock.sample(stamp)-hz)<.1,"one missed frame");
            System.out.println("cadence "+hz+" Hz -> "+measured+" fps");
        }
        check(clock.sample(stamp+500_000_000L)==0,"idle");
        check(clock.sample(1)==0,"clock discontinuity");
        clock.reset();
        check(clock.sample(2_000_000_000L)==0,"surface reattach");
        System.out.println("PASS 9 cadence changes, jitter, idle, discontinuity, power policy and display ceiling");
        System.out.println("PASS 33 fields x min/max/default + JSON & copy, mode flags, 9 looks, 8 pacing simulations");
    }
}
