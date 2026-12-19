package com.dsh.screenfilter;

import java.util.Arrays;

// Median capture intervals reject one missed buffer. No timer drives the renderer.
final class Cadence {
    private final long[] intervals=new long[5], work=new long[5];
    private int index, filled;
    private long last;
    private float rate;
    void reset(){last=0;index=filled=0;rate=0;}
    float sample(long stamp){
        if(stamp==last)return rate;
        long dt=stamp-last;
        if(last==0 || dt<=0 || dt>250_000_000L){
            reset();last=stamp;return 0;
        }
        last=stamp;
        if(dt<1_000_000L)return rate;
        intervals[index]=dt;index=(index+1)%5;
        if(filled<5)filled++;
        if(filled>=3){
            System.arraycopy(intervals,0,work,0,filled);
            Arrays.sort(work,0,filled);
            float hz=1_000_000_000f/work[filled/2];
            if(Math.abs(hz-rate)>Math.max(.6f,rate*.025f))rate=hz;
        }
        return rate;
    }
    static float vote(float hz,int cap,float max,boolean saving){
        if(saving || max<=0 || hz<=0)return 0;
        float limited=Math.min(max,cap>0?Math.min(hz,cap):hz);
        return Math.round(limited*10f)/10f;
    }
}
