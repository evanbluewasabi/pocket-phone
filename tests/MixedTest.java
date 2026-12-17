package dev.pocket;

import java.net.*;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import static dev.pocket.GroupTest.*;

// Load the supplied mod's unmodified voice relay in a separate classloader.
public final class MixedTest {
   public static void main(String[] args) throws Exception {
      String key=java.util.Base64.getEncoder().encodeToString(new byte[32]);
      secrets[0][1]=key;
      try (var loader=new URLClassLoader(new URL[]{Path.of(args[0]).toUri().toURL()}, ClassLoader.getPlatformClassLoader());
           Turn modern=make(0,true)) {
         var type=loader.loadClass("dev.pocket.Turn");
         var ctor=type.getDeclaredConstructor(Socket.class,String.class,String.class,String.class,int.class);
         ctor.setAccessible(true);
         try(var old=(AutoCloseable)ctor.newInstance(new Fake(1),"mock","mock",null,0)){
            var start=type.getDeclaredMethod("startGroup",BiConsumer.class,Runnable.class);
            var group=type.getDeclaredMethod("updateGroup",List.class);
            var offer=type.getDeclaredMethod("offer",byte[].class);
            var peer=loader.loadClass("dev.pocket.Turn$Peer").getDeclaredConstructor(String.class,String.class,String.class,int.class);
            start.setAccessible(true); group.setAccessible(true); offer.setAccessible(true); peer.setAccessible(true);
            var gotOld=new AtomicBoolean();
            var gotNew=new AtomicBoolean();
            Runnable failed=()->fault.set(true);
            BiConsumer<String,byte[]> sink=(n,b)->gotNew.set(b[0]==77);
            start.invoke(old,sink,failed);
            modern.startGroup((n,b)->gotOld.set(b[0]==88),failed);
            group.invoke(old,List.of(peer.newInstance("new",modern.address,key,2)));
            modern.updateGroup(List.of(new Turn.Peer("old","192.0.2.2:5001",key,1)));
            until("original and new voice link",()->modern.ready);
            modern.video.joinGroup();
            modern.video.picture(modern.video.token,frame(0));
            Thread.sleep(1250);
            modern.offer(new byte[]{77});
            offer.invoke(old,new byte[]{88});
            until("two-way audio packets with original client during video opt-in",()->gotNew.get()&&gotOld.get());
            check(images.get(1)==0 && modern.video.participants(System.nanoTime())==0,"legacy client receives no pictures");
            System.out.println("PASS original client remains voice only");
         }
      }
   }
}
