package com.dsh.screenfilter;

// Monotonic deadlines carry fractional display-frame intervals across draws.
final class FramePacer {
    private long next;
    long delay(long now,int fps){
        if(fps<=0 || now>=next)return 0;
        return (next-now+999999)/1000000;
    }
    void presented(long now,int fps){
        if(fps<=0){ next=0;return; }
        long step=1000000000L/fps;
        next=(now-next>=step?now:next)+step;
    }
    void reset(){ next=0; }
}
