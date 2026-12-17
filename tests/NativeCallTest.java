package dev.pocket;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

public final class NativeCallTest {
    record Event(int number,boolean h264,boolean dropped){}
    static final class Link {
        final Video a=new Video(()->{}),b=new Video(()->{});
        final int[] wide=new int[576*480], portrait=new int[432*624];
        int droppedId=0,keyOnWire=0,readyFrames,wasNative;
        boolean drop,fallback;
        long id;
        int tick;

        Link(){
            a.direct=new ProfileWire();b.direct=new ProfileWire();a.direct.compatible=b.direct.compatible=true;
            a.invite();drain(a,b,false);b.accept();drain(b,a,false);drain(a,b,false);
            id=a.token;
        }
        void drain(Video src,Video dst,boolean inbound) {
            byte[] p;
            while((p=src.poll())!=null){
                if(p[0]==4&&p.length>=16&&(p[14]&64)!=0){
                    int id=java.nio.ByteBuffer.wrap(p,9,4).getInt();
                    if(drop&&inbound&&(droppedId==id||droppedId==0)){
                        droppedId=id;continue;
                    }
                    wasNative++;
                }
                dst.receive(p);
            }
        }
        void advance(){
            long now=System.nanoTime();
            if(++tick%7==0){
                for(int i=0;i<portrait.length;i++){
                    int x=i%432+tick/8,y=i/432;
                    int r=30+(x/17*13+y/20)%160,g=25+(x/19*11+y/32)%175,c=20+(y/7*2+x/31*5)%120;
                    portrait[i]=0xff000000|r<<16|g<<8|c;
                }
                // Video owns immutable submitted arrays; allocate its synthetic copies below.
            }
            for(Video v:new Video[]{a,b}){
                v.timer(now);
                if(v.reserveCapture(now))v.picture(id,v.portraitCapture(now)?portrait.clone():wide,now);
            }
            drain(a,b,true);drain(b,a,false);
            LockSupport.parkNanos(2_000_000L);
        }
        void until(java.util.function.BooleanSupplier p,long ms,String why){
            long end=System.nanoTime()+ms*1_000_000;
            while(!p.getAsBoolean()&&System.nanoTime()<end)advance();
            if(!p.getAsBoolean())throw new AssertionError(why);
        }
    }
    static Object field(Video v,String name)throws Exception{
        var f=Video.class.getDeclaredField(name);f.setAccessible(true);return f.get(v);
    }
    static Process process(NativeVideo v)throws Exception{
        var f=NativeVideo.class.getDeclaredField("process");f.setAccessible(true);return (Process)f.get(v);
    }
    static long seq(Video v){try{return (Integer)field(v,"rxAvcSeq");}catch(Exception e){throw new AssertionError(e);}}
    static boolean failed(Video v){try{return (Boolean)field(v,"nativeFailed");}catch(Exception e){throw new AssertionError(e);}}
    static void check(boolean x,String why){if(!x)throw new AssertionError(why);}
    public static void main(String... args)throws Exception{
        // Exact-window limit with bursts, headers, oversize frames and expiration.
        var cap=new CallWireBudget();
        for(int i=0;i<11;i++)check(cap.take(i*90_000_000L,40000,40,495000),"wanted legal burst");
        check(!cap.take(999_999_999,10000,10,495000),"packet window exceeded");
        check(!cap.take(1_000_000_001,42001,41,495000),"oversize admitted");
        check(cap.take(1_000_001_100,42000,40,495000),"budget did not recover");
        System.out.println("PASS rolling one-second cap including complete IDR bursts");
        if(!NativeVideo.supported()){System.out.println("SKIP native test on unsupported platform");return;}
        var l=new Link();
        try{
            l.until(()->seq(l.a)>6&&seq(l.b)>6,6500,"both native receivers never advanced");
            Process ha=process((NativeVideo)field(l.a,"nativeCodec")),hb=process((NativeVideo)field(l.b,"nativeCodec"));
            l.drop=true;
            long start=seq(l.b);
            l.until(()->l.droppedId>start,1600,"no dropped AVC picture");
            l.until(()->seq(l.b)>l.droppedId+3,2800,"did not recover after incomplete AVC access unit");
            check(l.a.token==l.id&&l.b.token==l.id,"reconnected");
            System.out.println("PASS lost compressed picture recovered at independent frame without reconnecting");
            ha.destroyForcibly();
            l.until(()->failed(l.a)&&l.a.remote!=null&&l.b.remote!=null&&seq(l.a)==0&&seq(l.b)==0,5500,"failed native process did not fall back");
            long now=System.nanoTime();
            l.until(()->l.a.remoteAt>now&&l.b.remoteAt>now,1500,"no advancing fallback images");
            check(l.a.token==l.id&&l.b.token==l.id,"lost call on helper failure");
            System.out.println("PASS helper loss negotiated live JPEG fallback and retained session");
            l.a.stop();l.drain(l.a,l.b,false);
            check(l.b.state==Video.State.OFF,"camera-off didn't stop peer");
            check(ha.waitFor(2,TimeUnit.SECONDS)&&hb.waitFor(2,TimeUnit.SECONDS),"helper survived camera off");
            System.out.println("PASS camera off stopped peer and reaped both helpers");
        }finally{l.a.stop();l.b.stop();}
    }
}