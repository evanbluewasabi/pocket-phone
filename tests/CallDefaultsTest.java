package dev.pocket;
import com.google.gson.JsonObject;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Policy tests never instantiate Sound, start capture or contact a live relay. */
public final class CallDefaultsTest {
    static final AtomicInteger enabled=new AtomicInteger();
    static JsonObject view(String mode,String id,boolean video){
        var j=new JsonObject();
        j.addProperty("mode",mode);j.addProperty("id",id);j.addProperty("videoCall",video);
        return j;
    }
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static void choose(Cloud c,String op,boolean video){
        boolean answer="answer".equals(op);
        Dialer.mode=answer?"ring":"idle";
        c.view=view(Dialer.mode,answer?"abc":"",video);
        Dialer.videoCall=video;
        CallDefaults.request(c,op);
        CallDefaults.response(c,op,view(answer?"live":"dial","abc",video));
        Dialer.mode="live";c.view=view("live","abc",video);
        enabled.set(0);
    }
    static void step(Cloud c, Video v, boolean visible){
        CallDefaults.advance(c,v,c.view,visible,System.nanoTime(),enabled::incrementAndGet);
    }
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory(Path.of("."),"call-defaults-test-");
        try(var c=new Cloud(dir,"Fixture",(uri,data,sig)->new Cloud.Reply(200,"{\"people\":[],\"mode\":\"idle\"}"))){
            c.next=Long.MAX_VALUE;
            c.work.submit(()->{}).get();
            Dialer.cloud=c;
            Video a=new Video(()->{}),b=new Video(()->{});
            c.view=view("live","abc",true);
            Dialer.mode="live";Dialer.videoCall=true;
            step(c,a,true);
            check(enabled.get()==0&&a.state==Video.State.OFF,"background sync");
            choose(c,"call",false);
            step(c,a,true);step(c,a,true);
            check(enabled.get()==1&&a.state==Video.State.OFF,"voice-only start exactly once / manual mute respected");
            choose(c,"answer",false);
            step(c,a,true);step(c,a,true);
            check(enabled.get()==1&&a.state==Video.State.OFF,"voice answer");
            choose(c,"video",true);
            check(a.state==Video.State.OFF&&enabled.get()==0,"no pre-answer capture");
            step(c,a,true);
            check(enabled.get()==1&&a.state==Video.State.REQUESTING,"invite");
            byte[] ask=a.poll();
            choose(c,"answer",true);
            step(c,b,true);
            check(enabled.get()==1&&b.state==Video.State.OFF,"voice can start before invitation arrives");
            b.receive(ask);step(c,b,true);a.receive(b.poll());
            check(a.state==Video.State.ON&&b.state==Video.State.ON&&enabled.get()==1,"first invitation only");
            b.stop();step(c,b,true);
            check(b.state==Video.State.OFF,"camera off sticks");
            Video third=new Video(()->{});
            third.invite();b.receive(third.poll());step(c,b,true);
            check(b.state==Video.State.INVITED,"later invite is not accepted");
            choose(c,"answer",true);
            CallDefaults.request(c,"end");step(c,b,true);
            check(enabled.get()==0&&b.state==Video.State.INVITED,"cancel");
            choose(c,"answer",true);step(c,b,false);step(c,b,true);
            check(enabled.get()==0&&b.state==Video.State.INVITED,"background");
            choose(c,"answer",true);c.view=view("live","different",true);step(c,b,true);
            check(enabled.get()==0&&b.state==Video.State.INVITED,"stale call");
            choose(c,"answer",true);CallDefaults.advance(c,b,c.view,true,System.nanoTime()+100_000_000_000L,enabled::incrementAndGet);
            check(enabled.get()==0&&b.state==Video.State.INVITED,"expired");
            choose(c,"groupcall",false);var group=new Video(()->{});group.group=true;step(c,group,true);
            check(enabled.get()==1&&group.state==Video.State.OFF,"ordinary group");
            System.out.println("PASS simulated direct voice/answer, group voice, two-party automatic video, no sync/ring/stale/late/background/end defaults, no repeated unmute, camera-off sticks");
        }finally{Dialer.cloud=null;CallDefaults.clear();}
    }
}