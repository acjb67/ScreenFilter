package com.dsh.screenfilter;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.*;

public final class MainActivity extends Activity {
    private static final int NOTIFY=7, OVERLAY=8, PROJECT=9, EXPORT=10, PHOTOS=11, SAVE_TIP=12;
    private Ui ui;
    private Session state;
    private FrameLayout root;
    private Home home;
    private final RotationScope rotation=new RotationScope(this);
    private boolean resumed;
    private int layoutWidth,layoutHeight;
    private Refresh refresh;
    private final Back back=new Back();
    private final Motion route=new Motion();
    private float progress,side=1;
    private boolean popping,dragging,predictive;
    private final Back.Target editorBack=new Back.Target(){
        public void drag(float amount,boolean right){
            if(editor==null || popping || !android.animation.ValueAnimator.areAnimatorsEnabled())return;
            if(!dragging){
                dragging=true;route.stop();origin=progress;
                predictive=origin>=.999f;
                if(predictive)side=right?-1:1;
                prepareReturn();
            }
            refresh.pulse();
            drawRoute(origin*(1-.60f*amount));
        }
        private float origin;
        public void cancelDrag(){
            if(!dragging)return;
            dragging=false;animateRoute(true,190);
        }
        public void commit(){showHome();}
    };
    private final ViewTreeObserver.OnScrollChangedListener scrolling=()->refresh.pulse();
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(refresh!=null)refresh.pulse();
        return popping || dragging || super.dispatchTouchEvent(event);
    }
    private Editor editor;
    private Modal dialog;
    private final BroadcastReceiver powerChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){refresh.release();if(dialog!=null)dialog.powerChanged();refreshGlass();}
    };
    private void refreshGlass(){
        ui.refreshGlass(home);
        if(dialog!=null)dialog.refreshGlass();
        if(state.active!=null)state.active.refreshGlass();
    }
    private void changeGlass(int choice){
        Glass.mode(this,choice);
        refreshGlass();
    }
    private boolean waiting,started,testing;
    private String testResult;
    private int group;
    private final List<Presets.Item> looks=new ArrayList<>();
    private final Editor.Actions events=new Editor.Actions(){
        public void back(){showHome();}
        public void save(){saveLook();}
        public void pick(){pickPhotos();}
        public void delete(String name){
            LinearLayout box=modal("删除「"+name+"」？",false);
            ui.add(box,ui.action("删除",16,ui.onAccent,ui.accent,()->{
                Presets.delete(MainActivity.this,name);reload();sync();dialog.dismiss();
            }),28);
            ui.add(box,ui.action("取消",16,ui.ink,0,dialog::dismiss),8);
        }
    };
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        state=Session.get(this);
        ui=new Ui(this);
        if(saved!=null)waiting=saved.getBoolean("waiting");
        Window win=getWindow();
        win.setStatusBarColor(Color.TRANSPARENT);
        win.setNavigationBarColor(Color.TRANSPARENT);
        if(Build.VERSION.SDK_INT>=29){
            win.setNavigationBarContrastEnforced(false);
            win.setStatusBarContrastEnforced(false);
        }
        if(Build.VERSION.SDK_INT>=30)win.setDecorFitsSystemWindows(false);
        int flags=View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        if(!ui.night)flags|=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        win.getDecorView().setSystemUiVisibility(flags);
        refresh=new Refresh(win);
        root=new FrameLayout(this);
        root.setBackgroundColor(ui.bg);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                Insets b=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(b.left,b.top,b.right,b.bottom);
            }else{
                int l=insets.getSystemWindowInsetLeft(),t=insets.getSystemWindowInsetTop();
                int r=insets.getSystemWindowInsetRight(),b=insets.getSystemWindowInsetBottom();
                if(Build.VERSION.SDK_INT>=28 && insets.getDisplayCutout()!=null){
                    DisplayCutout cut=insets.getDisplayCutout();
                    l=Math.max(l,cut.getSafeInsetLeft());r=Math.max(r,cut.getSafeInsetRight());
                    t=Math.max(t,cut.getSafeInsetTop());b=Math.max(b,cut.getSafeInsetBottom());
                }
                v.setPadding(l,t,r,b);
            }
            return insets;
        });
        setContentView(root);
        Configuration initial=getResources().getConfiguration();
        layoutWidth=initial.screenWidthDp;layoutHeight=initial.screenHeightDp;
        home=new Home(ui,this::edit,this::support,this::more,this::toggle);
        reload();
        showHome();
        if(saved!=null){
            group=saved.getInt("group");
            if(saved.getBoolean("editing"))edit();
        }
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        if(isInMultiWindowMode() || isInPictureInPictureMode())rotation.restore();
        if(layoutWidth==config.screenWidthDp && layoutHeight==config.screenHeightDp)return;
        layoutWidth=config.screenWidthDp;layoutHeight=config.screenHeightDp;
        // Only the local layout changes. The service owns the capture and GL context.
        if(dialog!=null){dialog.release();dialog=null;}
        boolean editing=editor!=null && !popping;
        route.stop();back.clear();
        if(editor!=null){group=editor.group();editor.pause();editor=null;}
        popping=dragging=predictive=false;
        home.stopMotion();root.removeAllViews();
        home=new Home(ui,this::edit,this::support,this::more,this::toggle);
        page(home);
        if(editing){
            boolean visible=started;
            started=false;edit();started=visible;
            if(started){editor.resume();back.bind(getWindow(),editorBack);}
        }else sync();
        root.requestApplyInsets();
    }
    private void page(View page){
        int width=getResources().getConfiguration().screenWidthDp;
        int max=width>getResources().getConfiguration().screenHeightDp?960:600;
        root.addView(page,new FrameLayout.LayoutParams(width>max?ui.d(max):MATCH_PARENT,MATCH_PARENT,Gravity.CENTER_HORIZONTAL));
    }
    private void drawRoute(float p){
        progress=p;
        if(predictive)Motion.peek(home,editor,p,side);
        else Motion.pages(home,editor,p,side*ui.d(36));
    }
    private void finishRoute(boolean entering){
        route.stop();
        dragging=popping=false;
        if(editor==null)return;
        drawRoute(entering?1:0);
        predictive=false;
        if(entering){
            home.setVisibility(View.INVISIBLE);
            editor.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        }else{
            back.clear();
            group=editor.group();
            editor.pause();root.removeView(editor);editor=null;
            home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            sync();
        }
    }
    private void prepareReturn(){
        int index=match();
        home.bind(state,index<0?"自定义":looks.get(index).name,waiting);
        home.setVisibility(View.VISIBLE);
    }
    private void animateRoute(boolean entering,int duration){
        refresh.pulse();
        float start=progress,end=entering?1:0;
        route.run(!started || start==end?0:duration,
            f->drawRoute(start+(end-start)*f),()->finishRoute(entering));
    }
    private void showHome(){
        if(editor==null){
            if(home.getParent()==null)page(home);
            sync();return;
        }
        if(popping)return;
        rotation.restore();
        if(!dragging){side=1;prepareReturn();}
        dragging=false;popping=true;
        editor.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        animateRoute(false,Math.max(180,Math.round(240*progress)));
    }
    private void edit(){
        if(editor!=null)return;
        editor=new Editor(ui,state,events,group);
        editor.setClickable(true);
        editor.setBackgroundColor(ui.bg);
        editor.presets(looks);
        home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        page(editor);sync();
        if(started){editor.resume();back.bind(getWindow(),editorBack);}
        progress=0;side=1;
        animateRoute(true,272);
    }
    @Override public void onBackPressed(){
        if(editor!=null)showHome();else {rotation.restore();super.onBackPressed();}
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putInt("group",editor==null?group:editor.group());
        b.putBoolean("editing",editor!=null && !popping);b.putBoolean("waiting",waiting);
    }
    @Override protected void onStart(){
        super.onStart();started=true;
        refresh.start();
        root.getViewTreeObserver().addOnScrollChangedListener(scrolling);
        if(editor!=null)back.bind(getWindow(),editorBack);
        registerReceiver(powerChanges,new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
        refreshGlass();
        state.editor=this::sync;
        sync();
        if(editor!=null)editor.resume();
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;
        if(state.active!=null && (!Settings.canDrawOverlays(this)||!FilterService.canNotify(this)))
            state.active.finish("运行权限已关闭");
        sync();
        if(testResult!=null)showResult();
    }
    @Override protected void onPause(){resumed=false;state.flush();super.onPause();}
    @Override protected void onStop(){
        started=false;state.editor=null;rotation.restore();
        root.getViewTreeObserver().removeOnScrollChangedListener(scrolling);
        back.clear();refresh.stop();finishRoute(!popping);
        unregisterReceiver(powerChanges);
        if(dialog!=null){dialog.release();dialog=null;}
        home.stopMotion();
        if(editor!=null)editor.pause();
        super.onStop();
    }
    @Override protected void onDestroy(){
        rotation.restore();
        if(dialog!=null)dialog.release();super.onDestroy();
    }
    private void reload(){
        looks.clear();
        looks.addAll(Presets.user(this));
        looks.addAll(Presets.builtin());
        if(editor!=null)editor.presets(looks);
    }
    private int match(){
        for(int i=0;i<looks.size();i++)if(state.p.sameLook(looks.get(i).params))return i;
        return -1;
    }
    private void sync(){
        if(!state.starting && (state.active==null || state.active.stopping()))rotation.restore();
        else if(resumed && started && state.active!=null && state.active.ready() &&
                (dialog==null || !dialog.isShowing()))rotation.ready();
        int index=match();
        if(editor!=null)editor.bind(index);
        else home.bind(state,index<0?"自定义":looks.get(index).name,waiting);
    }
    private EditText field(String placeholder){
        EditText input=new EditText(this);
        input.setTextSize(16);input.setTextColor(ui.ink);
        input.setHint(placeholder);input.setHintTextColor(ui.sub);
        input.setSingleLine();input.setBackground(null);
        input.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        ui.pad(input,0,8);input.setMinimumHeight(ui.d(48));
        return input;
    }
    private void saveLook(){
        LinearLayout box=modal("保存预设",false);
        EditText name=field("预设名称");
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        ui.add(box,name,20);
        TextView error=ui.text("",14,ui.sub,false);error.setVisibility(View.GONE);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(box,error,4);
        Runnable save=()->{
            String s=name.getText().toString().trim();
            String problem=s.isEmpty()?"请输入名称":null;
            for(Presets.Item item:looks)if(item.name.equals(s)){problem="名称已存在";break;}
            if(problem!=null){error.setText(problem);error.setVisibility(View.VISIBLE);return;}
            Presets.save(this,s,state.p);reload();sync();dialog.dismiss();
        };
        name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        name.setOnEditorActionListener((v,action,event)->{save.run();return true;});
        ui.add(box,ui.action("保存",16,ui.onAccent,ui.accent,save),20);
        ui.add(box,ui.action("取消",16,ui.ink,0,dialog::dismiss),8);
    }
    private void managePhotos(){
        PhotoSet photos=new PhotoSet(this);
        if(!photos.custom()){pickPhotos();return;}
        LinearLayout l=childSheet("预览图");
        ui.add(l,ui.link("选择图片",this::pickPhotos),12);
        ui.add(l,ui.link("恢复内置三张图",()->{
            dialog.dismiss();
            PhotoSet.execute(()->{
                photos.restore();
                state.main.post(()->{
                    if(!isDestroyed() && started)edit();
                });
            });
        }),0);
    }
    private void pickPhotos(){
        if(dialog!=null && dialog.isShowing()){dialog.closeThen(this::pickPhotos);return;}
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try{startActivityForResult(pick,PHOTOS);}
        catch(ActivityNotFoundException e){toast("设备缺少文件选择器");}
    }
    private void importPhotos(Intent data){
        List<Uri> uris=PhotoSet.picks(data);
        if(uris.isEmpty() || uris.size()>3){toast("请选择 1 至 3 张图片");return;}
        PhotoSet photos=new PhotoSet(this);
        PhotoSet.execute(()->{
            try{
                photos.replace(uris);
                state.main.post(()->{
                    if(isDestroyed())return;
                    if(editor==null){if(started)edit();}else editor.reloadPhotos();
                    toast("已导入 "+uris.size()+" 张原图");
                });
            }catch(Exception e){state.main.post(()->toast("无法导入，请选择有效的图片文件"));}
        });
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    private void toggle(){
        if(state.active!=null){rotation.restore();state.active.finish(null);return;}
        if(waiting||state.starting)return;
        waiting=true;sync();authorize();
    }
    private void authorize(){
        try{
            if(!Settings.canDrawOverlays(this)){
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())),OVERLAY);
            }else if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0){
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
            }else if(!FilterService.canNotify(this)){
                waiting=false;sync();toast("请允许通知，便于随时停止滤镜");
                launch(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
            }else if(state.p.zeroLatency)start(null);
            else startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),PROJECT);
        }catch(RuntimeException e){waiting=false;sync();toast("请检查悬浮窗和录屏权限");}
    }
    private void start(Intent grant){
        waiting=false;state.starting=true;rotation.arm();sync();
        try{
            Intent service=new Intent(this,FilterService.class);
            if(grant!=null)service.putExtra("grant",grant);
            startForegroundService(service);
        }catch(RuntimeException e){state.starting=false;sync();toast("系统未允许运行，请回到前台重试");}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==NOTIFY && waiting){
            if(results.length>0 && results[0]==0)authorize();
            else {waiting=false;sync();toast("需要状态通知以便随时停止，可在应用设置中开启");}
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PHOTOS){
            if(result==RESULT_OK && data!=null)importPhotos(data);
            return;
        }
        if(request==SAVE_TIP){
            if(result==RESULT_OK && data!=null && data.getData()!=null)
                Support.save(getApplicationContext(),data.getData());
            return;
        }
        if(request==EXPORT){
            if(result==RESULT_OK && data!=null && data.getData()!=null)export(data.getData());
            return;
        }
        if(!waiting)return;
        if(request==OVERLAY && Settings.canDrawOverlays(this)){authorize();return;}
        if(request==PROJECT && result==RESULT_OK && data!=null){start(data);return;}
        waiting=false;sync();toast(request==OVERLAY?"未开启悬浮窗，仍可预览":"已取消共享");
    }
    private void export(Uri uri){
        String text=Diagnostic.report();
        Context app=getApplicationContext();
        new Thread(()->{
            try(java.io.OutputStream out=app.getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new java.io.IOException();
                out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.flush();
                state.main.post(()->Toast.makeText(app,"已保存诊断",Toast.LENGTH_SHORT).show());
            }catch(Exception e){
                state.main.post(()->Toast.makeText(app,"保存失败，请更换目录",Toast.LENGTH_LONG).show());
            }
        },"Export").start();
    }
    private LinearLayout modal(String title,boolean bottom){
        if(dialog==null || !dialog.isShowing()){
            dialog=new Modal(this,ui);
            dialog.onClosed=rotation::restore;
        }
        return dialog.present(title,bottom);
    }
    private LinearLayout sheet(String title){return modal(title,true);}
    private LinearLayout childSheet(String title){
        if(dialog==null || !dialog.isShowing())return sheet(title);
        return dialog.present(title,true,true);
    }
    private void support(){
        LinearLayout body=modal("谢谢你喜欢屏滤",false);
        Support.fill(ui,body,dialog,()->{
            try{
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/png")
                    .putExtra(Intent.EXTRA_TITLE,"屏滤微信打赏.png"),SAVE_TIP);
            }catch(ActivityNotFoundException e){toast("未找到文件选择器，可截图后用微信识别");}
        });
    }
    private void more(){
        LinearLayout l=sheet("更多");
        ui.add(l,ui.link("运行设置",this::settings),16);
        ui.add(l,ui.link("更换预览图",this::managePhotos),0);
        ui.add(l,ui.link("后台与省电",this::guide),0);
        ui.add(l,ui.link("运行自检",()->dialog.closeThen(this::test)),0);
    }
    private int maxFps(){
        return Math.max(15,Math.round(Refresh.peak(getWindowManager().getDefaultDisplay())));
    }
    private void settings(){
        LinearLayout content=childSheet("运行设置");
        Params p=state.p;
        ui.add(content,ui.text("液态玻璃",14,ui.sub,true),28);
        ui.add(content,ui.new Segments(new String[]{"自动","开","关"},Glass.mode(this),this::changeGlass),4);
        Switch rotate=new Switch(this);
        rotate.setText("启动滤镜时自动横屏");
        rotate.setTextColor(ui.ink);rotate.setTextSize(16);rotate.setMinHeight(ui.d(48));
        rotate.setChecked(RotationScope.enabled(this));
        rotate.setOnCheckedChangeListener((v,value)->rotation.enabled(value));
        ui.add(content,rotate,16);
        boolean lock=state.active!=null||state.starting||waiting;
        if(lock){
            ui.add(content,ui.text("停止滤镜后可调整采集设置",14,ui.sub,false),24);
            ui.add(content,ui.action("完成",16,ui.onAccent,ui.accent,dialog::dismiss),28);
            return;
        }
        final int[] config={p.zeroLatency?1:0,p.quality};
        LinearLayout capture=ui.box(false);
        ui.add(content,ui.text("模式",14,ui.sub,true),24);
        ui.add(content,ui.new Segments(new String[]{"实时滤镜","色彩叠加"},config[0],i->{
            config[0]=i;capture.setVisibility(i==0?View.VISIBLE:View.GONE);
        }),4);
        ui.add(content,capture,0);
        ui.add(capture,ui.text("采集画质",14,ui.sub,true),24);
        ui.add(capture,ui.new Segments(new String[]{"流畅","标准","原生"},config[1],i->config[1]=i),4);
        int max=maxFps();
        LinearLayout fps=ui.box(true);
        ui.flex(fps,ui.text("帧率上限",14,ui.sub,true));
        EditText input=field("自动");
        input.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        if(p.fpsCap>0)input.setText(""+Math.min(p.fpsCap,max));
        fps.addView(input,ui.d(80),ui.d(48));
        fps.addView(ui.text("  fps",14,ui.sub,false));
        ui.add(capture,fps,20);
        LinearLayout rates=ui.box(true);
        for(int cap:new LinkedHashSet<>(Arrays.asList(0,Math.min(30,max),Math.min(60,max),max)))
            ui.flex(rates,ui.action(cap==0?"自动":""+cap,14,ui.ink,0,()->input.setText(cap==0?"":""+cap)));
        ui.add(capture,rates,0);
        TextView error=ui.text("可选范围 15–"+max+" fps",14,ui.sub,false);
        error.setVisibility(View.GONE);ui.add(capture,error,4);
        capture.setVisibility(config[0]==0?View.VISIBLE:View.GONE);
        ui.add(content,ui.action("应用设置",16,ui.onAccent,ui.accent,()->{
            int limit=input.length()==0?0:Integer.parseInt(input.getText().toString());
            if(config[0]==0 && limit!=0 && (limit<15||limit>max)){error.setVisibility(View.VISIBLE);return;}
            p.zeroLatency=config[0]==1;p.quality=config[1];
            if(!p.zeroLatency)p.fpsCap=limit;
            state.changed(true);dialog.dismiss();
        }),28);
    }
    private void guide(){
        LinearLayout l=childSheet("后台与省电");
        boolean unrestricted=getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
        ui.add(l,ui.text(unrestricted?"已忽略电池优化":"系统正在管理电量",16,ui.ink,true),24);
        ui.add(l,ui.text("若频繁中断，请检查后台活动与自启动权限。",14,ui.sub,false),8);
        ui.add(l,ui.link("电池优化设置",()->launch(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))),16);
        ui.add(l,ui.link("应用与通知权限",()->launch(details())),0);

    }
    private Intent details(){return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()));}
    private void launch(Intent i){
        if(dialog!=null && dialog.isShowing()){dialog.closeThen(()->launch(i));return;}
        try{startActivity(i);}catch(RuntimeException e){
            try{startActivity(details());}catch(RuntimeException ignored){toast("请在系统设置中查找屏滤");}
        }
    }
    private void test(){
        if(testing){toast("自检中");return;}
        testing=true;toast("正在检查图形处理，无需录屏");
        new Thread(()->{
            String result=new SelfTest().run();
            android.util.Log.i("ScreenFilter",result);
            try(java.io.FileOutputStream log=openFileOutput("diag.txt",MODE_PRIVATE)){
                log.write(result.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }catch(java.io.IOException e){android.util.Log.w("ScreenFilter","diag",e);}
            runOnUiThread(()->{
                testing=false;testResult=result;
                if(started&&!isDestroyed())showResult();
            });
        },"ScreenFilter-Test").start();
    }
    private void showResult(){
        String result=testResult;testResult=null;
        LinearLayout l=sheet("图形自检");
        ui.add(l,ui.text(result,16,ui.ink,false),16);
        Diagnostic.record(result);
        ui.add(l,ui.link("导出诊断",()->dialog.closeThen(()->{
            try{
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                    .putExtra(Intent.EXTRA_TITLE,"屏滤诊断.txt"),EXPORT);
            }catch(ActivityNotFoundException e){toast("设备缺少文件选择器");}
        })),16);
        ui.add(l,ui.action("完成",16,ui.onAccent,ui.accent,()->dialog.dismiss()),16);
    }
}
