package dev.pocket;

import static dev.pocket.GroupTest.*;
import static dev.pocket.CallDefaultsTest.view;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.nio.file.Files;
import java.nio.file.Path;
import com.google.gson.JsonObject;

/** Exercised on the assembled mod. No real socket, microphone, account, or world.
 * Simulate the serialized main-thread paths of each endpoint independently;
 * the actual encrypted relay, JPEG codec and acknowledgements run concurrently. */
public final class FacePairTest {
    static final AtomicInteger microphones=new AtomicInteger();
    static final String id="test-video-session";
    static final JsonObject dial=view("dial",id,true);
    static final JsonObject live=view("live",id,true);
    static void send(Cloud c,String command)throws Exception{
        Dialer.cloud=c;
        Dialer.send(command);
        c.work.submit(()->{}).get();
        c.next=Long.MAX_VALUE;
    }
    static void step(Cloud c,Video v){
        CallDefaults.advance(c,v,live,true,System.nanoTime(),microphones::incrementAndGet);
    }
    static void active(Cloud c,String mode){
        Dialer.cloud=c; Dialer.mode=mode; Dialer.videoCall=true;
    }
    static void exercise(Cloud c,Turn a,Turn b,boolean baseline)throws Exception{
        active(c,"idle");
        send(c,"video PeerTwo");
        check(id.equals(Cloud.str(c.view,"id"))&&a.video.state==Video.State.OFF&&microphones.get()==0,"dial without pre-answer camera/mic");
        c.view=live;
        if(!baseline){
            // A new relay view can be published after Dialer.tick captured the old one.
            active(c,"dial");step(c,a.video);
            check(a.video.state==Video.State.OFF&&microphones.get()==0,"wait for synchronized call page");
        }
        active(c,"live");
        relay[0].blackout=!baseline;
        step(c,a.video);step(c,a.video);
        check(a.video.state==Video.State.REQUESTING&&microphones.get()==1,"caller starts once on first consistent live tick");
        long token=a.video.token;
        // Serial switch of client perspective. Simulate answer's matching response
        // without sending an actual 'live' request to a public TURN endpoint.
        active(c,"ring");c.view=view("ring",id,true);
        CallDefaults.request(c,"answer");
        CallDefaults.response(c,"answer",live);
        c.view=live;
        if(!baseline){
            step(c,b.video);
            check(microphones.get()==1&&b.video.state!=Video.State.ON,"answer page lag");
            until("one or more ASK packets lost",()->relay[0].dropped>0);
            relay[0].blackout=false;
        }
        active(c,"live");
        until("one-tap caller/answer video connection",()->{
            step(c,b.video);
            return a.video.state==Video.State.ON&&b.video.state==Video.State.ON;
        });
        check(microphones.get()==2 && token==a.video.token&&token==b.video.token,"one enable per endpoint / stable session");
        until("high-resolution capabilities",()->a.video.direct.compatible&&b.video.direct.compatible);
        FrameRateTest.prepare(true);
        int[][] sample=FrameRateTest.samples;
        int[] count=new int[2],peak=new int[2],received=new int[2];
        double[] first={-1,-1};
        int[][] last=new int[2][];
        long start=System.nanoTime(),end=start+8_000_000_000L;
        long[] next={start,start};
        while(System.nanoTime()<end){
            long now=System.nanoTime();
            double elapsed=(now-start)/1_000_000_000.0;
            for(int j=0;j<2;j++){
                Video v=calls[j].video;
                if(now>=next[j]){
                    next[j]=now+5_000_000L;
                    if(v.reserveCapture(now)){
                        int[] pixels=sample[(j+received[j])%sample.length];
                        v.picture(v.token,pixels,now);
                    }
                }
                int[] x=v.remote;
                if(x!=null&&x!=last[j]){
                    received[j]++;
                    int width=Pictures.width(x);
                    if(width==576&&first[j]<0)first[j]=elapsed;
                    if(elapsed>=3){
                        peak[j]=Math.max(peak[j],width);
                        if(width==576)count[j]++;
                    }
                    last[j]=x;
                }
            }
            LockSupport.parkNanos(600000L);
        }
        for(int j=0;j<2;j++){
            var v=calls[j].video;
            var q=Video.class.getDeclaredField("quality");q.setAccessible(true);
            System.out.printf(Locale.ROOT,"endpoint %d: first 576x480 in %.2fs; 576x480 received %.1f FPS over seconds 3-8; all sizes %d frames; JPEG target %.2f%n",
                    j,first[j],count[j]/5.0,received[j],q.getFloat(v));
            check(peak[j]==576 && first[j]>=0 && count[j]>0,"decoded full frames");
            if(!baseline)check(first[j]<3.0&&q.getFloat(v)>.53f,"steady HD ramp");
        }
        b.video.stop();
        until("camera-off remains effective",()->a.video.state==Video.State.OFF);
        step(c,b.video);
        check(b.video.state==Video.State.OFF&&microphones.get()==2,"no automatic reconnect after stop");
        if(!baseline){
            // An invite may arrive before the outgoing UI sees the live video flag.
            Video fast=new Video(()->{}),peer=new Video(()->{});
            CallDefaultsTest.choose(c,"video",true);
            peer.invite(); fast.receive(peer.poll());
            Dialer.videoCall=false; CallDefaultsTest.step(c,fast,true);
            check(fast.state==Video.State.INVITED && CallDefaultsTest.enabled.get()==0,"stale UI flag");
            Dialer.videoCall=true; CallDefaultsTest.step(c,fast,true);
            check(fast.state==Video.State.ON && CallDefaultsTest.enabled.get()==1,"early matching invite");
            fast.stop(); peer.stop();
            // Even an off->new invitation sequence before the first ready tick
            // cannot undo a deliberate camera cancellation.
            CallDefaultsTest.choose(c,"answer",true);
            Video retry=new Video(()->{});
            retry.invite(); fast.receive(retry.poll()); CallDefaultsTest.step(c,fast,true);
            check(fast.state==Video.State.INVITED,"no automatic rejoin after manual camera-off");
        }
        System.out.println("PASS encrypted synthetic TURN pair: automatic first invitation, moving decoded imagery, manual camera off");
    }
    public static void main(String[] args)throws Exception{
        boolean baseline=args.length>0&&args[0].equals("baseline");
        dial.add("people",new com.google.gson.JsonArray());
        secrets[0][1]=Base64.getEncoder().encodeToString(new byte[32]);
        try(Turn a=make(0,false);Turn b=make(1,false);Cloud c=new Cloud(Files.createTempDirectory(Path.of("."),"facepair-"),"PeerOne",
            (uri,data,sig)->new Cloud.Reply(200,new String(data,java.nio.charset.StandardCharsets.UTF_8).contains("\"video\"")
            ?dial.toString():"{\"people\":[],\"mode\":\"idle\"}"))){
            c.next=Long.MAX_VALUE;c.work.submit(()->{}).get();
            a.start(b.address,x->{},()->fault.set(true));
            b.start(a.address,x->{},()->fault.set(true));
            until("two synthetic peers ready",()->a.ready&&b.ready);
            exercise(c,a,b,baseline);
        } finally{CallDefaults.clear();Dialer.cloud=null;}
    }
}