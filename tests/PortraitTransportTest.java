package dev.pocket;
import java.util.concurrent.locks.LockSupport;

/** Drop large packets only after both endpoints decode portrait. This makes
 * the new format itself exercise the existing feedback and small-packet recovery. */
public final class PortraitTransportTest {
    static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    static int[] chart(int w,int h){
        int[] a=new int[w*h];
        for(int i=0;i<a.length;i++){
            int x=i%w,y=i/w;
            int r=(x*13+y/8)&255,g=((x/5+y/3)*13)&255,b=(x+y*3)&255;
            a[i]=0xff000000|r<<16|g<<8|b;
        }
        return a;
    }
    static int pump(Video src,Video dst,boolean black){
        int count=0;
        byte[] p;
        while((p=src.poll())!=null){
            if(black&&p[0]==4&&p.length>510){count++;continue;}
            dst.receive(p);
        }
        return count;
    }
    public static void main(String[] args) {
        var a=new Video(()->{});var b=new Video(()->{});
        a.direct=new ProfileWire(); b.direct=new ProfileWire(); a.direct.compatible=b.direct.compatible=true;
        a.invite();pump(a,b,false);b.accept();pump(b,a,false);pump(a,b,false);
        long id=a.token;
        long end=System.nanoTime()+20_000_000_000L;
        long blackAt=0;
        int lost=0, healthy=0;
        int[] wide=chart(576,480), portrait=chart(432,624);
        int[] prior=null;
        while(System.nanoTime()<end){
            long now=System.nanoTime();
            for(Video v:new Video[]{a,b}){
                v.timer(now);
                if(v.reserveCapture(now))v.picture(id,v.portraitCapture(now)?portrait:wide,now);
            }
            boolean black=blackAt>0;
            lost+=pump(a,b,black)+pump(b,a,black);
            if(!black&&PortraitPictures.isPortrait(a.remote)&&PortraitPictures.isPortrait(b.remote))blackAt=now;
            if(black&&now-blackAt>=2_000_000_000L&&a.remote!=null&&b.remote!=null&&a.remote!=prior&&
                !PortraitPictures.isPortrait(a.remote)&&!PortraitPictures.isPortrait(b.remote)&&
                a.remoteAt>blackAt&&b.remoteAt>blackAt)healthy++;
            prior=a.remote;
            if(healthy>=4)break;
            LockSupport.parkNanos(1_000_000L);
        }
        check(blackAt!=0,"failed to start portrait on both endpoints");
        check(lost>0&&healthy>=4,"did not return to moving small-packet legacy pictures");
        check(a.state==Video.State.ON&&b.state==Video.State.ON&&a.token==id&&b.token==id,"fallback reconnected");
        System.out.println("PASS portrait loss fallback: dropped "+lost+" oversized packets and both decoded fresh legacy pictures in the same call");
        a.stop();pump(a,b,false);
        check(b.state==Video.State.OFF,"camera off");
    }
}