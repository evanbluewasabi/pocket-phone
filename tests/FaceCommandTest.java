package dev.pocket;
import com.google.gson.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicBoolean;
class FaceCommandTest {
 public static void main(String[] args)throws Exception{
    var active=new AtomicBoolean(false);
    var dir=Files.createTempDirectory(Path.of("."),"outgoing-dial-fixture-");
    try(var c=new Cloud(dir,"Fixture",(uri,body,sig)->new Cloud.Reply(200,
        active.get()?"{\"mode\":\"dial\",\"id\":\"abc\",\"videoCall\":true,\"people\":[]}":"{\"mode\":\"idle\",\"people\":[]}"))){
      Dialer.cloud=c;c.next=Long.MAX_VALUE;c.work.submit(()->{}).get();
      Dialer.mode="idle";active.set(true);
      c.command("video","FixtureTwo");c.work.submit(()->{}).get();
      if(!Cloud.str(c.view,"mode").equals("dial"))throw new AssertionError("dial response");
      Dialer.mode="live";Dialer.videoCall=true;
      // Never return a live transport in the cloud fake. Simulate readiness in memory.
      var v=new Video(()->{});
      var live=CallDefaultsTest.view("live","abc",true);
      CallDefaults.advance(c,v,live,true,System.nanoTime(),CallDefaultsTest.enabled::incrementAndGet);
      if(v.state!=Video.State.REQUESTING||CallDefaultsTest.enabled.get()!=1)throw new AssertionError("hook not bound");
      System.out.println("PASS patched Cloud.command -> fake dial response -> manual relay readiness starts video invite once");
    }
 }
}
