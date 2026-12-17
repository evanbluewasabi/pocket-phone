package dev.pocket;
import static dev.pocket.GroupTest.*;
public class DistanceTest {
 public static void main(String[] args)throws Exception {
  secrets[0][1]=java.util.Base64.getEncoder().encodeToString(new byte[32]);
  var voice=new java.util.concurrent.atomic.AtomicInteger();
  try(Turn a=make(0,false);Turn b=make(1,false)){
    relay[0].delayMs=relay[1].delayMs=300;
    relay[0].lossEvery=relay[1].lossEvery=33;
    a.start(b.address,x->voice.incrementAndGet(),()->fault.set(true));
    b.start(a.address,x->voice.incrementAndGet(),()->fault.set(true));
    until("voice",()->a.ready&&b.ready);
    a.video.invite();
    until("invited",()->b.video.state==Video.State.INVITED);
    b.video.accept();
    until("accepted",()->a.video.state==Video.State.ON);
    long id=a.video.token;
    for(int i=0;i<8;i++){
      if(i%2==0)a.video.changeView(id);
      else b.video.changeView(id);
      if(i==2)a.video.captureFailure(id);
      a.offer(new byte[]{1});b.offer(new byte[]{2});
      long now=System.nanoTime();
      VideoRetryTest.exercise(a,b,1800);
      check(a.video.remoteAt>now&&b.video.remoteAt>now&&a.video.token==id&&b.video.token==id,"both videos updating "+i);
    }
    check(voice.get()==16 && relay[0].dropped>0 && relay[1].dropped>0,"voice and loss");
    check(a.video.remote.length==192*160&&b.video.remote.length==192*160,"adaptive resolution");
    System.out.println("PASS alternating camera switches, 600ms round trip, 3% packet loss, camera retry, voice and video both ways for 14 seconds");
  }
 }
}
