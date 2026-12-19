package com.dsh.screenfilter;

// Physical pixels. Display space has its origin at the top left, GL at the bottom left.
final class FrameGeometry {
    int displayW,displayH,contentW,contentH;
    private boolean reported;
    void display(int w,int h){
        if(w<=0 || h<=0)return;
        boolean full=!reported || (contentW==displayW && contentH==displayH);
        displayW=w;displayH=h;
        if(full){contentW=w;contentH=h;}
    }
    void capture(int w,int h){
        if(w<=0 || h<=0)return;
        reported=true;contentW=w;contentH=h;
    }
    static int pixels(int n,int quality){
        if(quality==2)return Math.max(2,n);
        return Math.max(2,2*Math.round(n*(quality==0?.5f:.7f)/2));
    }

    static final class Port {
        int x,y,width,height;
        boolean fit(int w,int h,int screenW,int screenH,int left,int top,int outW,int outH){
            if(w<=0 || h<=0 || outW<=0 || outH<=0)return false;
            if(screenW<=0 || screenH<=0){screenW=outW;screenH=outH;}
            // Wait for the compositor to finish rotating its window.
            if((long)(outW-outH)*(screenW-screenH)<0)return false;
            double scale=Math.min((double)screenW/w,(double)screenH/h);
            width=Math.min(screenW,(int)Math.round(w*scale));
            height=Math.min(screenH,(int)Math.round(h*scale));
            x=(screenW-width)/2-left;
            y=outH+top-(screenH-height)/2-height;
            return width>0 && height>0 && x<outW && y<outH && x+width>0 && y+height>0;
        }
    }
}
