package com.dsh.screenfilter;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.*;
import static com.dsh.screenfilter.Params.Spec.*;

final class Presets {
    private static final String KEY="user_presets";
    static final class Item {
        final boolean builtin;
        final String name;
        final Params params;
        Item(String name,Params params,boolean builtin){
            this.name=name;this.params=params;this.builtin=builtin;
        }
    }
    static List<Item> builtin(){
        return Arrays.asList(
            new Item("原色",new Params(),true),
            new Item("鲜明",new Params().set(SATURATION,22).set(VIVID,35).set(CONTRAST,8).set(SHARPEN,18),true),
            new Item("夜战",new Params().set(EXPOSURE,28).set(SHADOWS,30).set(BRIGHTNESS,10)
                .set(DYN_VIVID,45).set(HDR,40).set(VIGNETTE,12),true),
            new Item("电影",new Params().set(CONTRAST,14).set(SHADOWS,18).set(HIGHLIGHTS,-20)
                .set(SATURATION,-8).set(TINT_HUE,210).set(TINT_STRENGTH,26).set(HDR,30).set(VIGNETTE,22),true),
            new Item("冷调",new Params().set(TEMPERATURE,-35).set(SATURATION,18).set(CONTRAST,12).set(CLARITY,25),true),
            new Item("胶片",new Params().set(SATURATION,-18).set(CONTRAST,12).set(TEMPERATURE,28)
                .set(GRAIN,35).set(VIGNETTE,30).set(HIGHLIGHTS,-12),true),
            new Item("超清",new Params().set(SHARPEN,45).set(CLARITY,40).set(CONTRAST,10).set(SAT_BOOST,20),true),
            new Item("黑白",new Params().set(MONO,1).set(CONTRAST,28).set(CLARITY,30).set(GRAIN,15),true),
            new Item("反转",new Params().set(INVERT,1).set(SATURATION,-10),true));
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("screenfilter",0);}

    static List<Item> user(Context c){
        List<Item> items=new ArrayList<>();
        try{
            JSONArray saved=new JSONArray(prefs(c).getString(KEY,"[]"));
            for(int i=0;i<saved.length();i++){
                JSONObject entry=saved.optJSONObject(i);
                if(entry!=null)items.add(new Item(entry.optString("name"),Params.fromJson(entry.optJSONObject("p")),false));
            }
        }catch(JSONException ignored){}
        return items;
    }
    static void save(Context c,String name,Params replacement){
        List<Item> items=user(c);
        items.removeIf(item->item.name.equals(name));
        if(replacement!=null)items.add(new Item(name,replacement,false));
        JSONArray saved=new JSONArray();
        try{
            for(Item item:items)saved.put(new JSONObject().put("name",item.name).put("p",item.params.toJson()));
        }catch(JSONException e){throw new IllegalStateException(e);}
        prefs(c).edit().putString(KEY,saved.toString()).apply();
    }
    static void delete(Context c,String name){save(c,name,null);}
    static void saveCurrent(Context c,Params p){prefs(c).edit().putString("current",p.toJson().toString()).apply();}
    static Params loadCurrent(Context c){
        try{return Params.fromJson(new JSONObject(prefs(c).getString("current","{}")));}
        catch(JSONException ignored){return new Params();}
    }
}
