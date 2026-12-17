package dev.pocket;

import java.nio.ByteBuffer;
import java.util.*;
import static dev.pocket.GroupTest.*;

public final class VideoRetryTest {
   static Video[] pair() {
      Video a = new Video(() -> {}), b = new Video(() -> {});
      a.direct = new ProfileWire(); b.direct = new ProfileWire();
      a.direct.compatible = b.direct.compatible = true;
      a.invite(); b.receive(a.poll()); b.accept(); a.receive(b.poll()); b.receive(a.poll());
      check(a.state==Video.State.ON && b.state==Video.State.ON,"pair connected");
      return new Video[]{a,b};
   }
   static byte[] chunk(long token,int frame,int index,byte[] jpeg) {
      int cut = jpeg.length/2;
      int start=index==0 ? 0 : cut, n=index==0 ? cut : jpeg.length-cut;
      check(n<=1050,"test payload");
      return ByteBuffer.allocate(15+n).put((byte)4).putLong(token).putInt(frame)
         .put((byte)index).put((byte)2).put(jpeg,start,n).array();
   }
   static boolean reorder() throws Exception {
      Video b=pair()[1];
      byte[] jpeg=Pictures.encodeFast(new int[192*160],192,0.5f,18000).data();
      b.receive(chunk(b.token,1,0,jpeg));
      b.receive(chunk(b.token,2,0,jpeg));
      b.receive(chunk(b.token,1,1,jpeg));
      for(int i=0;i<100 && b.remote==null;i++) Thread.sleep(10);
      return b.remote!=null;
   }
   static boolean retry() {
      Video[] pair=pair(); Video a=pair[0], b=pair[1];
      long old=a.token;
      a.stop();
      while(a.poll()!=null) {} // lose all three stop packets
      a.invite(); b.receive(a.poll());
      if (b.state!=Video.State.INVITED || b.token!=a.token || b.token==old) return false;
      b.accept(); a.receive(b.poll());
      b.receive(ByteBuffer.allocate(10).put((byte)3).putLong(old).put((byte)1).array());
      return a.state==Video.State.ON && b.state==Video.State.ON;
   }
   static void delayedControls() {
      Video[] clients=pair();
      Video a=clients[0], b=clients[1];
      long old=b.token;
      byte[] late=ByteBuffer.allocate(10).put((byte)1).putLong(111L).put((byte)3).array();
      a.stop(); while (a.poll()!=null) {}
      a.invite(); b.receive(a.poll(),100);
      b.stopIfCurrent(old); // camera cleanup on next Minecraft tick
      b.receive(late,99);
      check(b.state==Video.State.INVITED && b.token==a.token,"stale cleanup preserved invite");
      b.accept(); a.receive(b.poll());
      b.receive(late,98);
      check(b.state==Video.State.ON && a.state==Video.State.ON,"delayed controls ignored");
      a.stop(); b.stop();
      while(a.poll()!=null) {} while(b.poll()!=null) {}
      a.invite(); b.invite();
      byte[] x=a.poll(), y=b.poll();
      a.receive(y); b.receive(x);
      check(a.token==b.token && a.state!=b.state && a.state!=Video.State.ON && b.state!=Video.State.ON,
            "simultaneous retry preserves consent");
      System.out.println("PASS late invites, old camera teardown and simultaneous retries");
   }

   static void health() {
      long t=1_000_000_000L;
      VideoRate r=new VideoRate();
      r.start(true,t);
      r.sent(t);
      r.report(5,6,false,t+500_000_000L);
      check(r.tier()==1,"medium tier");
      r.report(28,31,false,t+1_400_000_000L);
      check(r.tier()==2,"full quality");
      r.tick(100,t+3_000_000_000L);
      check(r.tier()==0,"lower quality on stalled delivery");
      r.report(30,100,false,t+3_300_000_000L);
      check(r.tier()==0,"stale ack does not immediately raise quality");
      check(r.timedOut(t+15_000_000_000L),"control traffic alone cannot keep video alive");
      r.report(100,100,true,t+15_000_000_000L);
      check(!r.timedOut(t+60_000_000_000L) && r.paused(),"intentional camera pause");
      r.report(100,100,false,t+61_000_000_000L);
      check(!r.paused() && !r.recovering(t+61_000_000_000L),"grace on resume");
      System.out.println("PASS quality ramp, stalled delivery, pause and resume");
   }

   static void exercise(Turn a, Turn b, int millis) throws Exception {
      long end=System.nanoTime()+millis*1_000_000L;
      int[] x=frame(0),y=frame(1);
      while(System.nanoTime()<end) {
         long now=System.nanoTime();
         if (a.video.reserveCapture(now)) a.video.picture(a.video.token,x,now);
         if (b.video.reserveCapture(now)) b.video.picture(b.video.token,y,now);
         Thread.sleep(5);
      }
   }

   static void lossyRelay() throws Exception {
      secrets[0][1]=Base64.getEncoder().encodeToString(new byte[32]);
      var audioA=new java.util.concurrent.atomic.AtomicInteger();
      var audioB=new java.util.concurrent.atomic.AtomicInteger();
      try (Turn a=make(0,false); Turn b=make(1,false)) {
         a.start(b.address,x->audioA.incrementAndGet(),()->fault.set(true));
         b.start(a.address,x->audioB.incrementAndGet(),()->fault.set(true));
         until("voice connected",()->a.ready && b.ready);
         a.video.invite();
         until("invite arrived",()->b.video.state==Video.State.INVITED);
         b.video.accept();
         until("video running",()->a.video.state==Video.State.ON);
         exercise(a,b,6500);
         check(!a.video.reduced() && !b.video.reduced(),"full bandwidth before loss");
         long start=System.nanoTime();
         relay[0].maxPayload=relay[1].maxPayload=510;
         exercise(a,b,3300);
         a.offer(new byte[]{1}); b.offer(new byte[]{2});
         until("voice survived bidirectional video loss",()->audioA.get()>0 && audioB.get()>0);
         check(relay[0].dropped>0 && relay[1].dropped>0, "both directions lost large packets");
         check(a.video.reduced() && b.video.reduced() &&
             a.video.remoteAt>start+2_000_000_000L && b.video.remoteAt>start+2_000_000_000L &&
             correct(1,a.video.remote) && correct(0,b.video.remote),"bidirectional recovery");
         System.out.println("PASS both pictures recovered over encrypted relay dropping all payloads over 510 bytes");
         exercise(a,b,5300);
         check(a.video.captureWidth()==288 && b.video.captureWidth()==288 &&
            a.video.remoteAt>System.nanoTime()-800_000_000L && b.video.remoteAt>System.nanoTime()-800_000_000L,
            "keep pictures flowing after quality recovery");
         System.out.println("PASS both clients restored higher frame rate while keeping small packets");
         // No picture at all, but normal control and audio. Simulate the full wait in real time.
         relay[0].maxPayload=relay[1].maxPayload=48;
         exercise(a,b,15300);
         check(a.video.state==Video.State.OFF && b.video.state==Video.State.OFF,"exit stalled video");
         check(!a.video.videoError.isEmpty() || !b.video.videoError.isEmpty(),"visible timeout");
         a.offer(new byte[]{3}); b.offer(new byte[]{4});
         until("voice still active after video timeout",()->audioA.get()>1 && audioB.get()>1);
         relay[0].maxPayload=relay[1].maxPayload=1350;
         b.video.invite();
         until("retry from opposite side",()->a.video.state==Video.State.INVITED);
         a.video.accept();
         until("retry accepted",()->b.video.state==Video.State.ON);
         exercise(a,b,800);
         check(correct(1,a.video.remote) && correct(0,b.video.remote),"retry pictures");
         System.out.println("PASS both pictures after retry without reconnecting voice");
         relay[0].blackout=relay[1].blackout=true;
         long token=a.video.token;
         exercise(a,b,9100);
         a.offer(new byte[]{5});b.offer(new byte[]{6});
         until("voice through blackout",()->audioA.get()>2&&audioB.get()>2);
         relay[0].blackout=relay[1].blackout=false;
         long restored=System.nanoTime();
         exercise(a,b,1800);
         check(a.video.token==token&&b.video.token==token&&a.video.remoteAt>restored&&b.video.remoteAt>restored,"same session recovered");
         System.out.println("PASS nine-second video and heartbeat blackout with voice, both pictures resumed");
         a.video.timer(System.nanoTime()+22_000_000_000L);
         check(a.video.state==Video.State.OFF,"dead link still expires");
      }
   }

   public static void main(String[] args) throws Exception {
      boolean reordered=reorder(), retried=retry();
      System.out.println("Overlapping video frames decoded = "+reordered);
      System.out.println("Fresh request after lost camera-off packets = "+retried);
      check(reordered && retried,"reassembly and immediate retry");
      delayedControls();
      health();
      lossyRelay();
   }
}
