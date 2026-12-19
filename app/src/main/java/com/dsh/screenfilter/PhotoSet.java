package com.dsh.screenfilter;

import android.content.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

// The picker returns read grants for the selected documents only. Copy original bytes
// to a new private directory and publish it only after every image has been validated.
final class PhotoSet {
    private static final Executor io=new ThreadPoolExecutor(0,1,10,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    private static final String PREF="preview_files";
    private final Context app;
    private final SharedPreferences prefs;
    private static final String[] bundled={"0.webp","1.webp","2.webp"};

    PhotoSet(Context context){
        app=context.getApplicationContext();
        prefs=app.getSharedPreferences(PREF,Context.MODE_PRIVATE);
    }
    boolean custom(){return prefs.contains("dir");}
    void restore(){
        String previous=prefs.getString("dir",null);
        prefs.edit().clear().apply();
        if(previous!=null)discard(new File(app.getFilesDir(),previous));
    }
    int count(){return prefs.getString("dir",null)==null?Math.min(3,bundled.length):prefs.getInt("count",0);}
    int position(){return Math.max(0,Math.min(count()-1,prefs.getInt("index",0)));}
    void remember(int index){prefs.edit().putInt("index",index).apply();}
    static void execute(Runnable r){io.execute(r);}
    private InputStream open(int i)throws IOException{
        String dir=prefs.getString("dir",null);
        if(dir==null){
            if(i>=bundled.length)throw new FileNotFoundException();
            return app.getAssets().open("preview/"+bundled[i]);
        }
        return new FileInputStream(new File(new File(app.getFilesDir(),dir),Integer.toString(i)));
    }
    static int sample(int w,int h){
        int n=1;
        while(Math.max(w,h)/n>4096 || ((long)w*h)/(n*n)>8500000L)n*=2;
        return n;
    }
    Bitmap decode(int index)throws IOException{
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try(InputStream input=open(index)){BitmapFactory.decodeStream(input,null,opts);}
        opts.inSampleSize=sample(opts.outWidth,opts.outHeight);
        opts.inJustDecodeBounds=false;opts.inScaled=false;
        try(InputStream input=open(index)){
            Bitmap b=BitmapFactory.decodeStream(input,null,opts);
            if(b==null)throw new IOException("无法读取图片");
            return b;
        }
    }
    static List<Uri> picks(Intent result){
        LinkedHashSet<Uri> uris=new LinkedHashSet<>();
        ClipData clip=result.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount();i++)uris.add(clip.getItemAt(i).getUri());
        else uris.add(result.getData());
        uris.remove(null);
        return new ArrayList<>(uris);
    }
    void replace(List<Uri> files)throws IOException{
        if(files.isEmpty() || files.size()>3)throw new IOException("请选择 1 至 3 张图片");
        File target=new File(app.getFilesDir(),"photos-"+UUID.randomUUID());
        if(!target.mkdir())throw new IOException("无法保存图片");
        String previous=prefs.getString("dir",null);
        boolean committed=false;
        try{
            byte[] buf=new byte[32768];
            for(int i=0;i<files.size();i++){
                Uri uri=files.get(i);
                if(!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()))throw new IOException("无效的图片地址");
                File file=new File(target,Integer.toString(i));
                try(InputStream in=app.getContentResolver().openInputStream(uri);
                    OutputStream out=new FileOutputStream(file)){
                    if(in==null)throw new IOException("无法读取图片");
                    int n;
                    while((n=in.read(buf))!=-1)out.write(buf,0,n);
                }
                BitmapFactory.Options bounds=new BitmapFactory.Options();
                bounds.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(file.getPath(),bounds);
                if(bounds.outWidth<=0 || bounds.outHeight<=0)throw new IOException("图片格式无法识别");
            }
            prefs.edit().putString("dir",target.getName()).putInt("count",files.size()).putInt("index",0).apply();
            committed=true;
        }finally{
            if(!committed)discard(target);
        }
        if(previous!=null)discard(new File(app.getFilesDir(),previous));
    }
    private static void discard(File dir){
        for(int i=0;i<3;i++)new File(dir,Integer.toString(i)).delete();
        dir.delete();
    }
}
