package com.dsh.screenfilter;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.*;
import android.hardware.display.*;
import android.hardware.input.InputManager;
import android.media.projection.*;
import android.os.*;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.Toast;
import static android.view.WindowManager.LayoutParams.*;

public final class FilterService extends Service {
    static final String CHANNEL="filters", STOP="stop";
    static final int ID=41;
    private Session state;
    private WindowManager windows;
    private View layer;
    private WindowManager.LayoutParams lp;
    private ColorOverlay color;
    private Pill pill;
    private MediaProjection projection;
    private VirtualDisplay mirror;
    private GlRenderer renderer;
    private final Handler main=new Handler(Looper.getMainLooper());
    private Surface textureOutput;
    private boolean closing, receiverAdded, fallback, hidden, watchingPermission;
    private final AppOpsManager.OnOpChangedListener permissionChange=(operation,packageName)->{
        if(getPackageName().equals(packageName))main.post(()->{
            if(!closing && !Settings.canDrawOverlays(this))finish("悬浮窗权限已关闭");
        });
    };
    private int width,height,dpi,outputW,outputH;
    private final FrameGeometry geometry=new FrameGeometry();
    private final int[] location=new int[2];
    private boolean firstFrame,contentVisible=true;
    boolean ready(){return !closing && (color!=null || firstFrame);}
    boolean stopping(){return closing;}
    private final Runnable layoutChanged=()->{
        if(!closing && layer!=null && renderer!=null)viewport();
    };
    private float opacity;
    private DisplayManager displays;
    private float displayHz;
    private final DisplayManager.DisplayListener displayChanges=new DisplayManager.DisplayListener(){
        public void onDisplayAdded(int id){}
        public void onDisplayRemoved(int id){}
        public void onDisplayChanged(int id){
            if(id==Display.DEFAULT_DISPLAY && !closing){dimensions();refreshPolicy();}
        }
    };
    private void refreshPolicy(){
        if(closing || renderer==null)return;
        Display display=windows.getDefaultDisplay();
        displayHz=display.getRefreshRate();
        renderer.policy(Refresh.peak(display),getSystemService(PowerManager.class).isPowerSaveMode());
    }
    private long attached;
    private final MediaProjection.Callback callback=new MediaProjection.Callback(){
        @Override public void onStop(){finish("系统已结束屏幕共享");}
        @Override public void onCapturedContentResize(int w,int h){
            if(!closing && w>0 && h>0 && (w!=geometry.contentW || h!=geometry.contentH)){
                geometry.capture(w,h);resize();
            }else if(!closing)geometry.capture(w,h);
        }
        @Override public void onCapturedContentVisibilityChanged(boolean visible){
            if(visible && !contentVisible)attached=SystemClock.uptimeMillis();
            contentVisible=visible;
            if(!closing && layer!=null && renderer!=null)
                visibility(visible && renderer.currentFrame()!=0 && SystemClock.uptimeMillis()-renderer.currentFrame()<2200 && !state.p.bypass);
        }
    };
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED.equals(i.getAction())){refreshPolicy();return;}
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){
                if(projection!=null){finish("息屏已结束屏幕共享");return;}
                visibility(false);
                if(pill!=null)pill.collapse();
            } else if(!Settings.canDrawOverlays(c)) finish("悬浮窗权限已关闭");
            else visibility(!state.p.bypass);
        }
    };
    static NotificationManager notifications(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(nm.getNotificationChannel(CHANNEL)==null)
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,"滤镜运行状态",NotificationManager.IMPORTANCE_LOW));
        return nm;
    }
    static boolean canNotify(Context c){
        NotificationManager nm=notifications(c);
        return nm.areNotificationsEnabled() && nm.getNotificationChannel(CHANNEL).getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    private Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,FilterService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_gallery).setOngoing(true).setOnlyAlertOnce(true)
            .setShowWhen(false).setCategory(Notification.CATEGORY_SERVICE).setContentIntent(open)
            .setContentTitle(state.p.zeroLatency?"屏滤 · 色彩叠加中":"屏滤 · 正在处理共享画面")
            .setContentText(state.p.zeroLatency?"仅叠加颜色，不采集屏幕":"仅在本机处理，息屏后结束共享")
            .addAction(new Notification.Action.Builder(null,"停止滤镜",stop).build());
        if(Build.VERSION.SDK_INT>=31)builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.build();
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        state=Session.get(this);
        state.starting=false;
        if(intent==null || STOP.equals(intent.getAction())){finish(null);return START_NOT_STICKY;}
        if(closing || state.active!=null)return START_NOT_STICKY;
        try{
            if(!Settings.canDrawOverlays(this)||!canNotify(this))throw new IllegalStateException("权限已关闭");
            boolean zero=state.p.zeroLatency;
            Notification n=notification();
            if(Build.VERSION.SDK_INT>=29){
                int type=zero ? (Build.VERSION.SDK_INT>=34 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE : 0)
                              : ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
                startForeground(ID,n,type);
            }else startForeground(ID,n);
            state.active=this;
            Diagnostic.record(zero?"开始色彩叠加":"开始实时滤镜 · 帧率上限 "+state.p.fpsCap);
            getSystemService(AppOpsManager.class).startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,getPackageName(),permissionChange);
            watchingPermission=true;
            windows=getSystemService(WindowManager.class);
            opacity=Build.VERSION.SDK_INT>=31?Math.min(.8f,getSystemService(InputManager.class).getMaximumObscuringOpacityForTouch()):1;
            lp=new WindowManager.LayoutParams(MATCH_PARENT,MATCH_PARENT,TYPE_APPLICATION_OVERLAY,
                FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCHABLE|FLAG_LAYOUT_IN_SCREEN|FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
            lp.gravity=Gravity.TOP|Gravity.START;
            if(Build.VERSION.SDK_INT>=30)lp.setFitInsetsTypes(0);
            if(Build.VERSION.SDK_INT>=28)lp.layoutInDisplayCutoutMode=Build.VERSION.SDK_INT>=30?3:1;
            state.p.bypass=false;
            if(zero){
                lp.alpha=opacity;
                layer=color=new ColorOverlay(this);
                color.setParams(state.p);
                windows.addView(layer,lp);
            }else{
                Intent result=intent.getParcelableExtra("grant");
                if(result==null)throw new IllegalArgumentException("请重新授权屏幕共享");
                projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,result);
                projection.registerCallback(callback,main);
                lp.flags|=FLAG_SECURE;
                dimensions();
                renderer=new GlRenderer(state.p,width,height,new GlRenderer.Listener(){
                    public void ready(Surface input){
                        if(closing)return;
                        try{
                            if(mirror!=null){
                                mirror.resize(width,height,dpi);
                                mirror.setSurface(input);
                                return;
                            }
                            mirror=projection.createVirtualDisplay("屏滤",width,height,dpi,
                                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,input,null,main);
                            if(mirror==null)throw new IllegalStateException("无法建立共享显示");
                            show(false);
                        }catch(RuntimeException e){failed(e);}
                    }
                    public void error(String reason){finish(reason);}
                    public void resumed(){
                        if(closing || layer==null || renderer.currentFrame()==0)return;
                        if(contentVisible && !state.p.bypass)visibility(true);
                        if(!firstFrame){firstFrame=true;state.refresh();}
                    }
                });
                displays=getSystemService(DisplayManager.class);
                displays.registerDisplayListener(displayChanges,main);
                refreshPolicy();
            }
            if(zero)showControls();
            IntentFilter events=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            events.addAction(Intent.ACTION_SCREEN_ON);
            if(!zero)events.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
            registerReceiver(screen,events);
            receiverAdded=true;
            state.refresh();
        }catch(RuntimeException e){failed(e);}
        return START_NOT_STICKY;
    }
    private void dimensions(){
        DisplayMetrics m=new DisplayMetrics();
        windows.getDefaultDisplay().getRealMetrics(m);
        if(m.widthPixels==geometry.displayW && m.heightPixels==geometry.displayH)return;
        geometry.display(m.widthPixels,m.heightPixels);
        resize();
    }
    private void resize(){
        int sw=FrameGeometry.pixels(geometry.contentW,state.p.quality);
        int sh=FrameGeometry.pixels(geometry.contentH,state.p.quality);
        boolean changed=width!=sw || height!=sh;
        width=sw;height=sh;
        float scale=state.p.quality==0?.5f:state.p.quality==1?.7f:1f;
        dpi=Math.max(1,Math.round(getResources().getDisplayMetrics().densityDpi*scale));
        Diagnostic.record("显示 "+geometry.displayW+" × "+geometry.displayH+" · 内容 "+
            geometry.contentW+" × "+geometry.contentH+" · 采集 "+width+" × "+height);
        if(renderer==null)return;
        invalidateFrame();
        if(changed){
            try{
                // Disconnect the producer before retiring its old buffer queue.
                if(mirror!=null)mirror.setSurface(null);
                renderer.resize(width,height);
            }catch(RuntimeException e){failed(e);return;}
        }
        viewport();
    }
    private void invalidateFrame(){
        attached=SystemClock.uptimeMillis();
        if(layer!=null)visibility(false);
    }
    private void viewport(){
        if(layer==null || closing || renderer==null || outputW<=0 || outputH<=0)return;
        layer.getLocationOnScreen(location);
        renderer.viewport(geometry.displayW,geometry.displayH,geometry.contentW,geometry.contentH,
            location[0],location[1],outputW,outputH);
    }
    private void outputSize(int w,int h){
        if(w<=0 || h<=0)return;
        outputW=w;outputH=h;invalidateFrame();dimensions();viewport();
        Diagnostic.record("输出 "+w+" × "+h+" · 偏移 "+location[0]+","+location[1]);
    }
    private void detach(){
        invalidateFrame();outputW=outputH=0;
        renderer.attach(null);
    }
    private void show(boolean texture){
        fallback=texture;outputW=outputH=0;
        Diagnostic.record(texture?"输出切换到 TextureView":"输出到 SurfaceView");
        hidden=true;
        lp.alpha=0;
        if(!texture){
            SurfaceView surface=new SurfaceView(this);
            surface.setZOrderOnTop(true);
            surface.setSecure(true);
            surface.getHolder().setFormat(PixelFormat.TRANSLUCENT);
            surface.getHolder().addCallback(new SurfaceHolder.Callback(){
                private boolean bound;
                public void surfaceCreated(SurfaceHolder h){bound=false;}
                public void surfaceChanged(SurfaceHolder h,int format,int w,int height){
                    if(closing || layer!=surface || !h.getSurface().isValid())return;
                    outputSize(w,height);
                    if(!bound){bound=true;renderer.attach(h.getSurface());}
                }
                public void surfaceDestroyed(SurfaceHolder h){if(!closing && layer==surface){bound=false;detach();}}
            });
            layer=surface;
        }else{
            TextureView view=new TextureView(this);
            view.setOpaque(false);
            view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
                public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){
                    if(!closing && layer==view){outputSize(w,h);renderer.attach(textureOutput=new Surface(t));}
                }
                public boolean onSurfaceTextureDestroyed(SurfaceTexture t){
                    if(textureOutput==null || layer!=view)return true;
                    if(!closing)invalidateFrame();
                    outputW=outputH=0;
                    renderer.retire(textureOutput,t);
                    textureOutput=null;
                    return false;
                }
                public void onSurfaceTextureUpdated(SurfaceTexture t){}
                public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){if(!closing && layer==view)outputSize(w,h);}
            });
            layer=view;
        }
        attached=SystemClock.uptimeMillis();
        layer.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(!closing && v==layer && (l!=ol || t!=ot || r!=or || b!=ob)){
                main.removeCallbacks(layoutChanged);main.post(layoutChanged);
            }
        });
        windows.addView(layer,lp);
        showControls();
        main.postDelayed(watch,180);
    }
    private void showControls(){
        if(pill!=null)pill.close();
        pill=new Pill(this,state,windows);
    }
    private final Runnable watch=new Runnable(){
        public void run(){
            if(closing || renderer==null)return;
            try {
                long now=SystemClock.uptimeMillis(),last=renderer.currentFrame();
                if(!Settings.canDrawOverlays(FilterService.this)){finish("悬浮窗权限已关闭");return;}
                if(!contentVisible || state.p.bypass){
                    attached=now;visibility(false);
                    main.postDelayed(this,1000);return;
                }
                if(last==0 && now-attached>=1500 && !fallback){
                    renderer.attach(null);
                    windows.removeViewImmediate(layer);
                    show(true);
                    return;
                }
                if(last==0 && now-attached>6000){finish("未收到画面，请重新授权或使用色彩叠加");return;}
                visibility(contentVisible && last!=0 && now-last<2200 && !state.p.bypass);
                if(pill!=null)pill.stats(Math.round(renderer.sampled),renderer.fps,renderer.latency);
                main.postDelayed(this,last==0?180:hidden?450:1000);
            }catch(RuntimeException e){failed(e);}
        }
    };
    private void visibility(boolean visible){
        if(layer==null || visible==!hidden)return;
        hidden=!visible;
        lp.alpha=visible?opacity:0;
        try{windows.updateViewLayout(layer,lp);}catch(RuntimeException e){failed(e);}
    }
    void refreshGlass(){if(pill!=null)pill.refreshGlass();}
    void syncControls(){ if(pill!=null)pill.sync(); }
    void update(boolean sync){
        if(closing)return;
        if(renderer!=null)renderer.update(state.p);
        if(color!=null)color.setParams(state.p);
        if(state.p.bypass || color!=null)visibility(!state.p.bypass);
        if(sync && pill!=null)pill.sync();
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        if(!closing && windows!=null)try{
            if(renderer!=null)dimensions();
            if(pill!=null)showControls();
        }catch(RuntimeException e){failed(e);}
    }
    private void failed(RuntimeException e){
        android.util.Log.e("ScreenFilter","Service",e);
        finish("启动或显示失败，请检查权限并重新开始");
    }
    void finish(String reason){
        if(closing)return;
        closing=true;
        if(state!=null && state.active==this)state.refresh();
        Diagnostic.record(reason==null?"用户停止":reason);
        if(reason!=null)Toast.makeText(this,reason,Toast.LENGTH_LONG).show();
        stopSelf();
    }
    private static void release(Runnable cleanup){
        try{cleanup.run();}catch(RuntimeException e){android.util.Log.w("ScreenFilter","cleanup",e);}
    }
    @Override public void onDestroy(){
        closing=true;
        main.removeCallbacksAndMessages(null);
        if(displays!=null)release(()->displays.unregisterDisplayListener(displayChanges));
        if(watchingPermission)release(()->getSystemService(AppOpsManager.class).stopWatchingMode(permissionChange));
        if(receiverAdded)release(()->unregisterReceiver(screen));
        if(pill!=null)release(pill::close);
        if(mirror!=null)release(mirror::release);
        if(projection!=null){
            release(()->projection.unregisterCallback(callback));
            release(projection::stop);
        }
        if(layer!=null)release(()->windows.removeViewImmediate(layer));
        if(renderer!=null){
            Diagnostic.record("显示 "+displayHz+" Hz · 采样 "+Math.round(renderer.sampled)+" · 提交 "+renderer.fps+" fps · 帧时间戳至提交 "+renderer.latency+" ms");
            renderer.stop();
        }
        if(textureOutput!=null)textureOutput.release();
        if(state!=null){
            state.active=null;
            state.starting=false;
            state.p.bypass=false;
            state.flush();
            state.refresh();
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
