package dev.pocket;
import java.nio.file.*;
class MicDenialTest {
 public static void main(String[] args)throws Exception{
   try(var c=new Cloud(Files.createTempDirectory(Path.of("."),"mic-denial-fixture-"),"Fixture",
      (uri,data,sig)->new Cloud.Reply(200,"{\"people\":[],\"mode\":\"idle\"}"))){
      Dialer.cloud=c;c.next=Long.MAX_VALUE;c.work.submit(()->{}).get();
      Sound s=new Sound(ignored->{},()->{});
      try {
         c.muted=false;
         CallDefaults.micUnavailable(s,s.generation-1);
         if(c.muted)throw new AssertionError("stale close affected call");
         CallDefaults.micUnavailable(s,s.generation);
         if(!c.muted||s.closed||c.closed)throw new AssertionError("failure did not return to muted");
         System.out.println("PASS simulated mic failure leaves call available and ignores a stale failure");
      }finally{s.close();Dialer.cloud=null;}
   }
 }
}