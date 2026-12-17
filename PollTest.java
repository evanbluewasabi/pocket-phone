package dev.pocket;
import java.nio.file.*;
import java.util.concurrent.atomic.*;
public class PollTest {
 public static void main(String[] args)throws Exception{
   AtomicInteger tries=new AtomicInteger();
   AtomicBoolean armed=new AtomicBoolean();
   var dir=Files.createTempDirectory(Path.of("."),"poll-test-");
   try(var cloud=new Cloud(dir,"Fixture",(uri,data,sig)->{
     if(armed.get()&&tries.getAndIncrement()==0)throw new java.io.IOException("simulated outage");
     return new Cloud.Reply(200,"{\"people\":[],\"mode\":\"idle\"}");
   })){
     cloud.next=Long.MAX_VALUE;
     cloud.work.submit(()->{}).get();
     cloud.view.addProperty("mode","live");
     var field=Cloud.class.getDeclaredField("sound");field.setAccessible(true);
     var sound=new Sound(bytes->{},()->{});sound.close();
     field.set(cloud,sound);
     armed.set(true);
     Suite.pollCall(cloud,"sync","","","");
     if(tries.get()!=2)throw new AssertionError("sync");
     tries.set(0);
     try{Suite.pollCall(cloud,"end","","","");throw new AssertionError("end retry");}
     catch(java.io.IOException ok){if(tries.get()!=1)throw new AssertionError();}
     armed.set(false);
     System.out.println("PASS active poll retries once, end is never repeated");
   }
 }
}
