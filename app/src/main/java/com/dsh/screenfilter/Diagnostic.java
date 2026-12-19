package com.dsh.screenfilter;

import android.os.Build;
import android.os.SystemClock;
import java.util.ArrayDeque;

// Main-thread only. No frames, package names, user presets or projection intents enter the report.
final class Diagnostic {
    private static final ArrayDeque<String> events=new ArrayDeque<>();
    static void record(String text){
        if(events.size()==40)events.removeFirst();
        events.addLast(SystemClock.elapsedRealtime()/1000+" s  "+text);
    }
    static String report(){
        return "屏滤 1.0 · API "+Build.VERSION.SDK_INT+"\n时间为设备启动后的秒数\n"+String.join("\n",events)+"\n";
    }
}
