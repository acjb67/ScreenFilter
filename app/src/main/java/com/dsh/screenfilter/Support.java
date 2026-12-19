package com.dsh.screenfilter;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.Gravity;
import android.widget.*;
import java.io.*;

final class Support {
    private static final String ASSET="support.png";
    private static final Handler main=new Handler(Looper.getMainLooper());

    static void fill(Ui ui,LinearLayout body,Modal modal,Runnable save){
        TextView message=ui.text("如果屏滤帮你调出了喜欢的色彩，欢迎请我喝杯咖啡。你的支持会陪我打磨下一版。",16,ui.ink,false);
        message.setLineSpacing(0,1.28f);
        ui.add(body,message,16);

        ImageView code=new ImageView(ui.c);
        code.setContentDescription("微信打赏收款码");
        code.setScaleType(ImageView.ScaleType.FIT_CENTER);
        code.setAdjustViewBounds(true);
        code.setMaxWidth(ui.d(208));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,ui.d(208));
        lp.gravity=Gravity.CENTER_HORIZONTAL;
        lp.topMargin=ui.d(16);
        body.addView(code,lp);
        TextView hint=ui.text("微信扫码 · 所有功能免费，打赏随心",14,ui.sub,false);
        hint.setGravity(Gravity.CENTER);
        ui.add(body,hint,8);
        TextView button=ui.action("保存收款码",16,ui.onAccent,ui.accent,save);
        button.setEnabled(false);
        ui.add(body,button,24);
        ui.add(body,ui.action("关闭",16,ui.ink,0,modal::dismiss),4);

        Context app=ui.c.getApplicationContext();
        PhotoSet.execute(()->{
            Bitmap image=null;
            try(InputStream in=app.getAssets().open(ASSET)){
                image=BitmapFactory.decodeStream(in);
            }catch(IOException ignored){}
            Bitmap result=image;
            main.post(()->{
                if(!modal.isShowing())return;
                if(result==null){
                    code.setVisibility(android.view.View.GONE);
                    button.setVisibility(android.view.View.GONE);
                    hint.setText("收款码加载失败，请稍后再试");
                    return;
                }
                code.setImageBitmap(result);
                button.setEnabled(true);
            });
        });
    }

    static void save(Context app,Uri uri){
        PhotoSet.execute(()->{
            try(InputStream in=app.getAssets().open(ASSET);
                OutputStream out=app.getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException();
                byte[] buffer=new byte[4096];
                int n;
                while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
            }catch(IOException|RuntimeException failure){
                notify(app,"保存失败，请更换目录或截图");
                return;
            }
            notify(app,"已保存，可用微信「扫一扫」从相册识别");
        });
    }
    private static void notify(Context app,String message){
        main.post(()->Toast.makeText(app,message,Toast.LENGTH_LONG).show());
    }
}
