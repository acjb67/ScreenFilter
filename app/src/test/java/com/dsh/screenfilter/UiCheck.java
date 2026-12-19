package com.dsh.screenfilter;
import android.app.*;
import android.provider.Settings;
import static android.content.pm.ActivityInfo.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.os.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,34,35},qualifiers="zh-rCN-w390dp-h844dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UiCheck {
    static TextView find(View v,String name){
        if(v instanceof TextView t && t.getText().toString().equals(name))return t;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){
            TextView result=find(group.getChildAt(i),name);if(result!=null)return result;
        }
        return null;
    }
    static View description(View v,String label){
        if(label.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){
            View found=description(group.getChildAt(i),label);if(found!=null)return found;
        }
        return null;
    }
    static void capture(View root,String path,int width,int height)throws Exception{
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                     View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);
        Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        try(FileOutputStream out=new FileOutputStream(path+Build.VERSION.SDK_INT+".png")){
            b.compress(Bitmap.CompressFormat.PNG,100,out);
        }
        b.recycle();
    }
    static void idleForDecode()throws Exception{
        for(int i=0;i<12;i++){Thread.sleep(30);Shadows.shadowOf(Looper.getMainLooper()).idle();}
    }
    static void advance(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));}
    static Modal.Panel surface(View view){
        while(!(view instanceof Modal.Panel))view=(View)view.getParent();
        return (Modal.Panel)view;
    }
    static void modalShot(View root,Dialog d,String path)throws Exception{
        int w=780,h=1688;
        View v=d.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);
        advance(420);
        Modal.Panel panel=surface(find(v,switch(path){
            case "save" -> "保存预设";
            case "delete" -> "删除";
            default -> path.startsWith("tip")?"谢谢你喜欢屏滤":path.startsWith("more")?"更多":"运行设置";
        }));
        assertEquals(1,panel.getAlpha(),.001);
        assertTrue(panel.getHeight()>0 && panel.getHeight()<h*.8f);
        if(panel.bottom)assertTrue(panel.getBottom()>h*.85f);
        else assertEquals(h/2f,panel.getTop()+panel.getHeight()/2f,32);
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);root.draw(c);v.draw(c);
        try(FileOutputStream out=new FileOutputStream(path+Build.VERSION.SDK_INT+".png")){
            b.compress(Bitmap.CompressFormat.PNG,100,out);
        }
        b.recycle();
    }
    private void check(String path)throws Exception{
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();
        Session.get(a).p.applyLook(new Params());Session.get(a).refresh();
        PhotoSet photos=new PhotoSet(a);photos.remember(0);
        assertEquals(3,photos.count());
        View root=a.getWindow().getDecorView();
        capture(root,"home-"+path,780,1688);
        assertNull(find(root,"保存收款码"));
        find(root,"打赏").performClick();
        var support=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        idleForDecode();
        View donation=support.getWindow().getDecorView();
        modalShot(root,support,"tip-"+path);
        ImageView code=(ImageView)description(donation,"微信打赏收款码");
        assertNotNull(code.getDrawable());
        assertEquals(code.getWidth(),code.getHeight());
        assertTrue(code.getWidth()>320);
        assertTrue(find(donation,"保存收款码").isEnabled());
        find(donation,"关闭").performClick();advance(380);
        assertFalse(support.isShowing());
        assertNotNull(find(root,"开启滤镜"));
        for(String s:new String[]{"运行设置","预设","保存","运行自检","曝光","鲜明"})
            assertNull(find(root,s));
        ((View)find(root,"编辑").getParent()).performClick();
        idleForDecode();
        assertNotNull(find(root,"1 / 3"));
        if(Build.VERSION.SDK_INT==35)capture(root,"editor-"+path,780,1688);
        View photo=description(root,"预览图 1，点按切换，按住对比");
        assertNotNull(photo);
        if(Build.VERSION.SDK_INT==35){
            touch(photo,MotionEvent.ACTION_DOWN,320);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(260));
            assertNotNull(find(root,"原图"));
            touch(photo,MotionEvent.ACTION_UP,320);
            assertNull(find(root,"原图"));
            touch(photo,MotionEvent.ACTION_DOWN,400);
            touch(photo,MotionEvent.ACTION_MOVE,160);
            touch(photo,MotionEvent.ACTION_UP,100);
        }else photo.performClick();
        idleForDecode();
        assertNotNull(find(root,"2 / 3"));
        if(Build.VERSION.SDK_INT==35)capture(root,"outdoor-"+path,780,1688);
        photo.performClick();idleForDecode();
        assertNotNull(find(root,"3 / 3"));
        if(Build.VERSION.SDK_INT==35)capture(root,"indoor-"+path,780,1688);
        photo.performClick();idleForDecode();
        assertEquals(0,photos.position());
        ((View)find(root,"鲜明").getParent()).performClick();
        assertEquals(22,Session.get(a).p.get(Params.Spec.SATURATION));
        find(root,"色彩").performClick();
        assertNotNull(find(root,"饱和度"));
        find(root,"六色").performClick();
        assertNotNull(find(root,"洋红"));
        find(root,"返回").performClick();advance(380);
        assertNotNull(find(root,"鲜明"));
        assertNull(find(root,"保存"));
        description(root,"更多").performClick();
        var more=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View menu=more.getWindow().getDecorView();
        assertNotNull(find(menu,"运行自检"));
        if(Build.VERSION.SDK_INT==35)modalShot(root,more,"more-"+path);
        find(menu,"运行设置").performClick();
        var d=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View panel=d.getWindow().getDecorView();
        if(Build.VERSION.SDK_INT==35)modalShot(root,d,"settings-"+path);
        assertSame(more,d);
        find(panel,"色彩叠加").performClick();
        find(panel,"应用设置").performClick();
        assertTrue(Session.get(a).p.zeroLatency);
        ctl.pause().stop().destroy();
        assertNull(Session.get(a).editor);
        assertEquals(22,Presets.loadCurrent(a).get(Params.Spec.SATURATION));
    }
    static void touch(View view,int action,float x){
        long time=SystemClock.uptimeMillis();
        MotionEvent motion=MotionEvent.obtain(time,time,action,x,96,0);
        view.dispatchTouchEvent(motion);
        motion.recycle();
    }
    @Test public void importAndRestore()throws Exception{
        var context=RuntimeEnvironment.getApplication();
        var resolver=Shadows.shadowOf(context.getContentResolver());
        PhotoSet photos=new PhotoSet(context);
        try{
            android.net.Uri uri=android.net.Uri.parse("content://screens/shot");
            byte[] bytes;
            try(InputStream in=context.getAssets().open("preview/1.webp")){bytes=in.readAllBytes();}
            resolver.registerInputStream(uri,new ByteArrayInputStream(bytes));
            photos.replace(java.util.Collections.singletonList(uri));
            assertTrue(photos.custom());assertEquals(1,photos.count());
            String folder=context.getSharedPreferences("preview_files",0).getString("dir",null);
            File stored=new File(context.getFilesDir(),folder+"/0");
            assertArrayEquals(bytes,java.nio.file.Files.readAllBytes(stored.toPath()));
            android.net.Uri bad=android.net.Uri.parse("content://screens/broken");
            resolver.registerInputStream(bad,new ByteArrayInputStream(new byte[]{1,2,3}));
            assertThrows(IOException.class,()->photos.replace(java.util.Collections.singletonList(bad)));
            assertTrue(stored.exists());
            photos.restore();
            assertFalse(stored.exists());assertEquals(3,photos.count());
        }finally{photos.restore();}
    }
    @Test public void originalSize()throws Exception{
        PhotoSet photos=new PhotoSet(RuntimeEnvironment.getApplication());
        for(int i=0;i<3;i++){
            Bitmap bitmap=photos.decode(i);
            assertEquals(1024,bitmap.getHeight());
            assertEquals(i==1?1535:1536,bitmap.getWidth());
            bitmap.recycle();
        }
    }
    @Test @Config(qualifiers="zh-rCN-w800dp-h360dp-land-xhdpi") public void landscape()throws Exception{
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        View root=ctl.get().getWindow().getDecorView();
        capture(root,"land",1600,720);
        find(root,"打赏").performClick();idleForDecode();
        var tip=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View tipRoot=tip.getWindow().getDecorView();
        capture(tipRoot,"tip-land",1600,720);advance(400);
        assertTrue(find(tipRoot,"保存收款码").isEnabled());
        assertNotNull(((ImageView)description(tipRoot,"微信打赏收款码")).getDrawable());
        tip.onBackPressed();advance(400);
        assertFalse(tip.isShowing());
        ((View)find(root,"编辑").getParent()).performClick();idleForDecode();
        capture(root,"land-editor",1600,720);
        assertTrue(find(root,"原色").getWidth()>0);
        ctl.get().onBackPressed();advance(380);
        assertNotNull(find(root,"开启滤镜"));
        ctl.pause().stop().destroy();
    }
    @Test public void tipSaveAndCancel()throws Exception{
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();
        View root=a.getWindow().getDecorView();
        find(root,"打赏").performClick();idleForDecode();
        var dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View panel=dialog.getWindow().getDecorView();
        TextView button=find(panel,"保存收款码");
        button.performClick();
        var launch=Shadows.shadowOf(a).getNextStartedActivityForResult();
        assertEquals(android.content.Intent.ACTION_CREATE_DOCUMENT,launch.intent.getAction());
        assertEquals("image/png",launch.intent.getType());
        a.onActivityResult(launch.requestCode,Activity.RESULT_CANCELED,null);
        assertTrue(dialog.isShowing());
        button.performClick();
        launch=Shadows.shadowOf(a).getNextStartedActivityForResult();
        var target=android.net.Uri.parse("content://test/support.png");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        Shadows.shadowOf(a.getContentResolver()).registerOutputStream(target,out);
        a.onActivityResult(launch.requestCode,Activity.RESULT_OK,new android.content.Intent().setData(target));
        idleForDecode();
        try(InputStream original=a.getAssets().open("support.png")){
            assertArrayEquals(original.readAllBytes(),out.toByteArray());
        }
        try(var file=new FileOutputStream("saved"+Build.VERSION.SDK_INT+".png")){out.writeTo(file);}
        dialog.onBackPressed();advance(400);assertFalse(dialog.isShowing());
        assertNotNull(find(root,"开启滤镜"));
        ctl.pause().stop().destroy();
    }
    @Test public void light()throws Exception{check("light");}
    @Test @Config(qualifiers="zh-rCN-w390dp-h844dp-port-night-xhdpi") public void night()throws Exception{check("dark");}
    @Test public void materialsAndLifecycle()throws Exception{
        assertFalse(Glass.eligible(Glass.ON,30,false,false,512,8));
        assertFalse(Glass.eligible(Glass.ON,31,true,false,512,8));
        assertFalse(Glass.eligible(Glass.ON,35,false,true,512,8));
        assertFalse(Glass.eligible(Glass.AUTO,34,false,false,128,4));
        assertTrue(Glass.eligible(Glass.ON,34,false,false,128,4));
        assertTrue(Glass.eligible(Glass.AUTO,31,false,false,256,8));
        assertFalse(Glass.eligible(Glass.OFF,35,false,false,512,8));
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();
        View root=a.getWindow().getDecorView();
        description(root,"更多").performClick();
        Modal d=(Modal)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View panel=d.getWindow().getDecorView();
        find(panel,"运行设置").performClick();advance(400);
        assertNotNull(find(panel,"液态玻璃"));
        find(panel,"关").performClick();assertEquals(Glass.OFF,Glass.mode(a));
        assertFalse(Glass.enabled(a));
        find(panel,"开").performClick();assertEquals(Glass.ON,Glass.mode(a));
        if(Build.VERSION.SDK_INT<31)assertFalse(Glass.enabled(a));
        ctl.pause().stop();
        assertFalse(d.isShowing());assertNull(Session.get(a).editor);
        ctl.start().resume();
        assertEquals(Glass.ON,Glass.mode(a));
        description(root,"更多").performClick();
        Modal d2=(Modal)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotSame(d,d2);
        d2.cancel();advance(360);assertFalse(d2.isShowing());
        ctl.pause().stop().destroy();
    }
    static void frames(int count){for(int i=0;i<count;i++)advance(16);}
    static void normalAnimationScale(){
        org.robolectric.util.ReflectionHelpers.callStaticMethod(android.animation.ValueAnimator.class,"setDurationScale",
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(float.class,1f));
        assertTrue(android.animation.ValueAnimator.areAnimatorsEnabled());
        // Advance the simulated display by hand, otherwise idle() drains all vsyncs.
        org.robolectric.shadows.ShadowChoreographer.setPaused(true);
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16));
    }
    @Test @Config(sdk=35) public void interruptedMotion(){
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        normalAnimationScale();
        View root=ctl.get().getWindow().getDecorView();
        description(root,"更多").performClick();
        Modal d=(Modal)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View window=d.getWindow().getDecorView();
        Modal.Panel menu=surface(find(window,"运行设置"));
        frames(5);
        assertTrue("enter alpha "+menu.getAlpha(),menu.getAlpha()>0 && menu.getAlpha()<1);
        assertTrue(menu.getTranslationY()>0);
        find(window,"运行设置").performClick();
        frames(24);
        assertNull(menu.getParent());
        Modal.Panel settings=surface(find(window,"液态玻璃"));
        assertEquals(1,settings.getAlpha(),.001);
        assertEquals(0,settings.getTranslationY(),.001);
        d.cancel();frames(6);
        assertTrue("exit alpha "+settings.getAlpha(),settings.getAlpha()>0 && settings.getAlpha()<1);
        assertTrue(settings.getTranslationY()>0);
        ctl.pause().stop();advance(500);
        assertFalse(d.isShowing());assertNull(settings.getParent());
        ctl.destroy();
    }
    @Test @Config(sdk={34,35}) public void pagesAndBack(){
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();
        normalAnimationScale();
        View root=a.getWindow().getDecorView();
        ((View)find(root,"编辑").getParent()).performClick();
        frames(4);
        Editor edit=org.robolectric.util.ReflectionHelpers.getField(a,"editor");
        Home home=org.robolectric.util.ReflectionHelpers.getField(a,"home");
        assertTrue(edit.getAlpha()>0 && edit.getAlpha()<1);
        assertTrue(home.getAlpha()>0 && home.getAlpha()<1);
        assertTrue(edit.getTranslationX()>0);
        frames(20);
        assertEquals(View.INVISIBLE,home.getVisibility());
        find(root,"色彩").performClick();frames(4);
        Motion.Swap swap=org.robolectric.util.ReflectionHelpers.getField(edit,"swap");
        assertEquals(2,swap.getChildCount());
        assertTrue(swap.getChildAt(1).getTranslationX()>0);
        find(root,"六色").performClick();frames(22);
        assertEquals(1,swap.getChildCount());
        assertNotNull(find(swap,"洋红"));
        Back.Target back=org.robolectric.util.ReflectionHelpers.getField(a,"editorBack");
        back.drag(.55f,true);
        assertTrue(edit.getTranslationX()<0);assertEquals(1f,edit.getAlpha(),.001);
        assertTrue(home.getAlpha()>0);
        back.cancelDrag();frames(18);
        assertEquals(1,edit.getAlpha(),.001);
        assertEquals(0,edit.getTranslationX(),.001);
        back.drag(.62f,false);back.commit();frames(5);
        assertTrue(edit.getAlpha()>0 && edit.getAlpha()<1);
        frames(18);assertNull(edit.getParent());
        assertEquals(1,home.getAlpha(),.001);
        frames(32);
        assertEquals(0,a.getWindow().getAttributes().preferredRefreshRate,.001);
        ctl.pause().stop().destroy();
    }
    @Test @Config(sdk=35) public void nestedBack(){
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();normalAnimationScale();
        View root=a.getWindow().getDecorView();
        description(root,"更多").performClick();frames(24);
        Modal d=(Modal)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View win=d.getWindow().getDecorView();
        find(win,"运行设置").performClick();frames(24);
        Back.Target back=org.robolectric.util.ReflectionHelpers.getField(d,"navigation");
        back.drag(.7f,false);frames(2);
        assertNotNull(find(win,"后台与省电"));
        back.cancelDrag();frames(18);
        assertNull(find(win,"后台与省电"));
        assertNotNull(find(win,"液态玻璃"));
        back.drag(.6f,false);back.commit();frames(20);
        assertNull(find(win,"液态玻璃"));
        assertNotNull(find(win,"后台与省电"));
        d.onBackPressed();frames(20);assertFalse(d.isShowing());
        ctl.pause().stop().destroy();
    }
    @Test @Config(sdk=35) public void reducedMotion(){
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();normalAnimationScale();
        org.robolectric.util.ReflectionHelpers.callStaticMethod(android.animation.ValueAnimator.class,"setDurationScale",
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(float.class,0f));
        View root=a.getWindow().getDecorView();
        ((View)find(root,"编辑").getParent()).performClick();
        Editor edit=org.robolectric.util.ReflectionHelpers.getField(a,"editor");
        assertEquals(1,edit.getAlpha(),.001);
        a.onBackPressed();
        assertNull(edit.getParent());
        ctl.pause().stop().destroy();
    }
    @Test public void prompt()throws Exception{
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();
        View root=a.getWindow().getDecorView();
        ((View)find(root,"编辑").getParent()).performClick();idleForDecode();
        find(root,"保存").performClick();
        Modal dialog=(Modal)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View panel=dialog.getWindow().getDecorView();
        if(Build.VERSION.SDK_INT==35)modalShot(root,dialog,"save");
        find(panel,"保存").performClick();
        assertNotNull(find(panel,"请输入名称"));
        LinearLayout body=(LinearLayout)find(panel,"保存").getParent();
        ((EditText)body.getChildAt(1)).setText("月色");
        find(panel,"保存").performClick();advance(450);
        assertFalse(dialog.isShowing());
        assertNotNull(find(root,"月色"));
        ((View)find(root,"月色").getParent()).performLongClick();
        Modal deletion=(Modal)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        if(Build.VERSION.SDK_INT==35)modalShot(root,deletion,"delete");
        find(deletion.getWindow().getDecorView(),"删除").performClick();advance(400);
        assertFalse(deletion.isShowing());assertNull(find(root,"月色"));
        ctl.pause().stop().destroy();
    }
    static void sensor(Activity a,int value){
        Settings.System.putInt(a.getContentResolver(),Settings.System.ACCELEROMETER_ROTATION,value);
        a.getContentResolver().notifyChange(Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),null);
        advance(32);
    }
    @Test public void rotationPolicy(){
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();
        RotationScope rotation=org.robolectric.util.ReflectionHelpers.getField(a,"rotation");
        assertTrue(RotationScope.enabled(a));
        a.setRequestedOrientation(SCREEN_ORIENTATION_REVERSE_PORTRAIT);
        sensor(a,0);rotation.arm();rotation.ready();
        assertEquals(SCREEN_ORIENTATION_REVERSE_PORTRAIT,a.getRequestedOrientation());
        sensor(a,1);
        rotation.arm();rotation.restore();rotation.ready();
        assertEquals(SCREEN_ORIENTATION_REVERSE_PORTRAIT,a.getRequestedOrientation());
        for(int prior:new int[]{SCREEN_ORIENTATION_UNSPECIFIED,SCREEN_ORIENTATION_USER,
                SCREEN_ORIENTATION_REVERSE_PORTRAIT,SCREEN_ORIENTATION_LOCKED,SCREEN_ORIENTATION_SENSOR_LANDSCAPE}){
            a.setRequestedOrientation(prior);
            rotation.arm();assertEquals(prior,a.getRequestedOrientation());
            rotation.ready();assertEquals(SCREEN_ORIENTATION_SENSOR_LANDSCAPE,a.getRequestedOrientation());
            rotation.arm();rotation.restore();rotation.restore();
            assertEquals(prior,a.getRequestedOrientation());
        }
        a.setRequestedOrientation(SCREEN_ORIENTATION_USER);
        rotation.arm();rotation.ready();sensor(a,0);
        assertEquals(SCREEN_ORIENTATION_USER,a.getRequestedOrientation());
        sensor(a,1);rotation.arm();rotation.ready();
        ctl.pause().stop();
        assertEquals(SCREEN_ORIENTATION_USER,a.getRequestedOrientation());
        ctl.destroy();
    }
    @Test public void rotationSetting(){
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();sensor(a,1);
        View root=a.getWindow().getDecorView();
        description(root,"更多").performClick();advance(400);
        Modal menu=(Modal)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View popup=menu.getWindow().getDecorView();
        find(popup,"运行设置").performClick();advance(400);
        Switch toggle=(Switch)find(popup,"启动滤镜时自动横屏");
        assertTrue(toggle.isChecked());
        toggle.performClick();assertFalse(RotationScope.enabled(a));
        menu.dismiss();advance(400);
        ctl.pause().stop().destroy();
        ctl=Robolectric.buildActivity(MainActivity.class).setup();a=ctl.get();
        assertFalse(RotationScope.enabled(a));
        RotationScope rotation=org.robolectric.util.ReflectionHelpers.getField(a,"rotation");
        a.setRequestedOrientation(SCREEN_ORIENTATION_USER);
        rotation.arm();rotation.ready();
        assertEquals(SCREEN_ORIENTATION_USER,a.getRequestedOrientation());
        rotation.enabled(true);rotation.arm();rotation.ready();
        assertEquals(SCREEN_ORIENTATION_SENSOR_LANDSCAPE,a.getRequestedOrientation());
        description(a.getWindow().getDecorView(),"更多").performClick();advance(400);
        org.robolectric.shadows.ShadowDialog.getLatestDialog().cancel();advance(400);
        assertEquals(SCREEN_ORIENTATION_USER,a.getRequestedOrientation());
        ctl.pause().stop().destroy();
    }
    @Test public void rotationAfterServiceReady(){
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();sensor(a,1);
        a.setRequestedOrientation(SCREEN_ORIENTATION_REVERSE_PORTRAIT);
        Session state=Session.get(a);
        state.p.zeroLatency=true;
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(a,"start",
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(android.content.Intent.class,null));
        assertEquals(SCREEN_ORIENTATION_REVERSE_PORTRAIT,a.getRequestedOrientation());
        var service=Robolectric.buildService(FilterService.class).create();
        service.get().onStartCommand(new android.content.Intent(),0,1);
        assertEquals(SCREEN_ORIENTATION_SENSOR_LANDSCAPE,a.getRequestedOrientation());
        state.refresh();assertEquals(SCREEN_ORIENTATION_SENSOR_LANDSCAPE,a.getRequestedOrientation());
        service.get().finish(null);
        assertEquals(SCREEN_ORIENTATION_REVERSE_PORTRAIT,a.getRequestedOrientation());
        service.destroy();ctl.pause().stop().destroy();
    }
    @Test @Config(sdk=35) public void cancelAndBackRestore(){
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();sensor(a,1);
        View root=a.getWindow().getDecorView();
        a.setRequestedOrientation(SCREEN_ORIENTATION_USER);
        org.robolectric.util.ReflectionHelpers.setField(a,"waiting",true);
        a.onActivityResult(9,Activity.RESULT_CANCELED,null);
        assertEquals(SCREEN_ORIENTATION_USER,a.getRequestedOrientation());
        Session state=Session.get(a);
        state.p.zeroLatency=true;
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(a,"start",
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(android.content.Intent.class,null));
        var service=Robolectric.buildService(FilterService.class).create();
        service.get().onStartCommand(new android.content.Intent(),0,1);
        assertEquals(SCREEN_ORIENTATION_SENSOR_LANDSCAPE,a.getRequestedOrientation());
        ((View)find(root,"编辑").getParent()).performClick();advance(340);
        a.onBackPressed();advance(340);
        assertEquals(SCREEN_ORIENTATION_USER,a.getRequestedOrientation());
        assertSame(service.get(),state.active);
        ctl.pause().stop().destroy();service.destroy();
    }
    @Test @Config(sdk=35) public void layoutChangesDuringEditing(){
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();
        View root=a.getWindow().getDecorView();
        ((View)find(root,"编辑").getParent()).performClick();advance(340);
        find(root,"六色").performClick();advance(300);
        for(int i=0;i<4;i++){
            android.content.res.Configuration cfg=new android.content.res.Configuration(a.getResources().getConfiguration());
            boolean wide=i%2==0;
            cfg.screenWidthDp=wide?844:390;cfg.screenHeightDp=wide?390:844;
            cfg.orientation=wide?2:1;
            a.onConfigurationChanged(cfg);
            assertNotNull(find(root,"洋红"));
            assertNotNull(find(root,"保存"));
        }
        a.onBackPressed();advance(360);
        assertNull(find(root,"保存"));assertNotNull(find(root,"开启滤镜"));
        ctl.pause().stop().destroy();
    }
    @Test public void overlayService(){
        var ctl=Robolectric.buildService(FilterService.class).create();
        FilterService service=ctl.get();
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
        Session state=Session.get(service);
        state.p.zeroLatency=true;
        int result=service.onStartCommand(new android.content.Intent(),0,1);
        assertEquals(Service.START_NOT_STICKY,result);
        assertSame(service,state.active);
        assertFalse(Shadows.shadowOf(service).isStoppedBySelf());
        if(Build.VERSION.SDK_INT>=34)assertEquals(1073741824,service.getForegroundServiceType());
        assertNotNull(Shadows.shadowOf(service).getLastForegroundNotification());
        state.p.set(Params.Spec.TEMPERATURE,18);
        state.changed(true);
        service.onStartCommand(new android.content.Intent("stop"),0,2);
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
        ctl.destroy();
        assertTrue(Shadows.shadowOf(service).isForegroundStopped());
        assertNull(state.active);
        assertEquals(18,Presets.loadCurrent(service).get(Params.Spec.TEMPERATURE));
    }
    @Test public void deniedOverlay(){
        var ctl=Robolectric.buildService(FilterService.class).create();
        FilterService service=ctl.get();
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false);
        Session state=Session.get(service);
        state.p.zeroLatency=false;
        service.onStartCommand(new android.content.Intent(),0,3);
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
        assertNull(state.active);
        ctl.destroy();
    }
    @Test public void missingToken(){
        var ctl=Robolectric.buildService(FilterService.class).create();
        FilterService service=ctl.get();
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
        Session state=Session.get(service);
        state.p.zeroLatency=false;
        service.onStartCommand(new android.content.Intent(),0,4);
        if(Build.VERSION.SDK_INT>=29)assertEquals(32,service.getForegroundServiceType());
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
        ctl.destroy();
        assertNull(state.active);
    }
}
