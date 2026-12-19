package com.dsh.screenfilter;

import android.os.Build;
import android.view.Window;
import android.window.*;

// API 33 dispatches commit only. API 34+ also reports motion and cancellation.
final class Back {
    interface Target {
        void drag(float fraction,boolean right);
        void cancelDrag();
        void commit();
    }
    private Runnable unregister;
    void bind(Window win,Target target){
        if(Build.VERSION.SDK_INT>=33 && unregister==null)unregister=Api33.listen(win,target);
    }
    void clear(){
        if(unregister!=null){unregister.run();unregister=null;}
    }
    private static final class Api33 {
        static Runnable listen(Window win,Target target){
            OnBackInvokedDispatcher dispatcher=win.getOnBackInvokedDispatcher();
            if(dispatcher==null)return null;
            OnBackInvokedCallback callback=Build.VERSION.SDK_INT>=34?Api34.callback(target):target::commit;
            dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
            return ()->dispatcher.unregisterOnBackInvokedCallback(callback);
        }
    }
    private static final class Api34 {
        static OnBackInvokedCallback callback(Target target){
            return new OnBackAnimationCallback(){
                public void onBackStarted(BackEvent e){target.drag(0,e.getSwipeEdge()==BackEvent.EDGE_RIGHT);}
                public void onBackProgressed(BackEvent e){target.drag(e.getProgress(),e.getSwipeEdge()==BackEvent.EDGE_RIGHT);}
                public void onBackCancelled(){target.cancelDrag();}
                public void onBackInvoked(){target.commit();}
            };
        }
    }
}
