package dev.pocket;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import static dev.pocket.GroupTest.*;

// Run the two released clients in different class loaders, with no game or network.
public final class DirectCompatibilityTest {
   public static void main(String[] args) throws Exception {
      try (var loader=new URLClassLoader(new URL[]{Path.of(args[0]).toUri().toURL()},ClassLoader.getPlatformClassLoader())) {
         var type=loader.loadClass("dev.pocket.Video");
         var ctor=type.getDeclaredConstructor(Runnable.class);
         var invite=type.getDeclaredMethod("invite");
         var accept=type.getDeclaredMethod("accept");
         var poll=type.getDeclaredMethod("poll");
         var receive=type.getDeclaredMethod("receive",byte[].class);
         var picture=type.getDeclaredMethod("picture",long.class,int[].class);
         var remote=type.getDeclaredField("remote");
         var token=type.getDeclaredField("token");
         for(var member:new java.lang.reflect.AccessibleObject[]{ctor,invite,accept,poll,receive,picture,remote,token})
            member.setAccessible(true);
         for(boolean modernCalls:new boolean[]{true,false}) {
            Video modern=new Video(()->{});
            Object old=ctor.newInstance((Runnable)()->{});
            if (modernCalls) {
               modern.invite();
               receive.invoke(old,modern.poll());
               accept.invoke(old);
               modern.receive((byte[])poll.invoke(old));
               receive.invoke(old,modern.poll());
            } else {
               invite.invoke(old);
               modern.receive((byte[])poll.invoke(old));
               modern.accept();
               receive.invoke(old,modern.poll());
               modern.receive((byte[])poll.invoke(old));
            }
            check(modern.state==Video.State.ON && token.getLong(old)==modern.token,"compatible session");
            picture.invoke(old,modern.token,frame(0));
            modern.picture(modern.token,frame(1));
            long end=System.nanoTime()+4_000_000_000L;
            while(System.nanoTime()<end) {
               byte[] part;
               while ((part=(byte[])poll.invoke(old))!=null) modern.receive(part);
               while ((part=modern.poll())!=null) receive.invoke(old,part);
               if (correct(0,modern.remote) && correct(1,(int[])remote.get(old))) break;
               Thread.sleep(10);
            }
            check(correct(0,modern.remote) && correct(1,(int[])remote.get(old)),"mixed direct pictures");
            System.out.println("PASS mixed direct video, new client is "+(modernCalls?"caller":"recipient"));
         }
      }
   }
}
