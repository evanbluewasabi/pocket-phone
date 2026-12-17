package dev.pocket;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import static dev.pocket.GroupTest.*;

public final class ProfileTest {
   public static void main(String[] args) throws Exception {
      Path dir = Files.createTempDirectory("pocket-avatar-test");
      Path png = dir.resolve("test.png"), jpg = dir.resolve("test.jpg"), saved = dir.resolve("saved.png");
      try {
         var photo = new BufferedImage(640,320,BufferedImage.TYPE_INT_RGB);
         for(int y=0;y<320;y++) for(int x=0;x<640;x++)
            photo.setRGB(x,y,x<160 || x>=480 ? 0xff0000 : 0x2094bf);
         ImageIO.write(photo,"png",png.toFile());
         ImageIO.write(photo,"jpg",jpg.toFile());
         var local=Portrait.read(png,saved);
         var jpeg=Portrait.read(jpg,null);
         check(jpeg.thumbnail.length==6912,"JPG size");
         check(Arrays.equals(local.pixels,Portrait.read(saved,null).pixels),"saved image");
         check(Arrays.stream(local.pixels).allMatch(p->p==0xff2094bf),"correct centered crop");
         Files.writeString(png,"invalid");
         try { Portrait.read(png,saved); throw new AssertionError("invalid image"); }
         catch(java.io.IOException expected) {}
         check(Arrays.equals(local.pixels,Portrait.read(saved,null).pixels),"failure preserved photo");
         System.out.println("PASS PNG/JPG import, center crop, persistence, invalid input");

         var outgoing=new ProfileWire();
         var incoming=new ProfileWire();
         long now=System.nanoTime();
         incoming.receive(outgoing.poll(null,now));
         outgoing.receive(incoming.poll(null,now));
         check(outgoing.poll(null,now)==null,"private default");
         var packets = new ArrayList<byte[]>();
         for(int i=0;i<8;i++) packets.add(outgoing.poll(local.thumbnail,now));
         Collections.reverse(packets);
         for(var packet:packets) incoming.receive(packet);
         check(incoming.pixels[0]==0xff2094bf,"received RGB");
         incoming.receive(outgoing.poll(null,now));
         for(var packet:packets) incoming.receive(packet);
         check(incoming.pixels==null,"cleared, stale frames rejected");
         System.out.println("PASS opt-in, reordered parts, stale thumbnail protection");

         for(int i=0;i<3;i++) for(int j=i+1;j<3;j++) {
            byte[] key=new byte[32]; new java.security.SecureRandom().nextBytes(key);
            secrets[i][j]=secrets[j][i]=Base64.getEncoder().encodeToString(key);
         }
         try{
            Turn a=make(0,false),b=make(1,false);
            a.start(b.address,x->{},()->fault.set(true));
            b.start(a.address,x->{},()->fault.set(true));
            until("direct capability exchange",()->a.video.direct.compatible && b.video.direct.compatible);
            check(a.video.direct.pixels==null && b.video.direct.pixels==null,"no automatic sharing");
            a.video.sharedPortrait=local.thumbnail;
            until("direct call profile received",()->b.video.direct.pixels!=null && b.video.direct.pixels[0]==0xff2094bf);
            a.video.sharedPortrait=null;
            until("direct call profile cleared",()->b.video.direct.pixels==null);
            check(a.video.state==Video.State.OFF && b.video.state==Video.State.OFF,"no camera");
         } finally {for(Turn t:calls)if(t!=null)t.close();}
         try {
            for(int i=0;i<3;i++) make(i,true).startGroup((n,b)->{},()->fault.set(true));
            links(3);
            calls[0].video.sharedPortrait=local.thumbnail;
            until("group picture delivered to both peers",()->calls[1].video.feeds.getFirst().profile.pixels!=null &&
                  calls[2].video.feeds.getFirst().profile.pixels!=null);
            check(calls[0].video.feeds.stream().allMatch(f->f.profile.pixels==null),"others private");
            calls[0].video.sharedPortrait=null;
            until("group picture cleared",()->calls[1].video.feeds.getFirst().profile.pixels==null &&
                  calls[2].video.feeds.getFirst().profile.pixels==null);
         } finally {for(Turn t:calls)if(t!=null)t.close();}
         Video v=new Video(()->{});
         v.group=true;
         var legacy=new GroupFeed("old");
         v.feeds=List.of(legacy);
         legacy.receive(1,java.nio.ByteBuffer.allocate(18).put((byte)5).putLong(123).put((byte)1).putLong(5).array(),5,System.nanoTime());
         check(v.captureWidth()==192,"old group format");
         legacy.profile.receive(new byte[]{6,1});
         check(v.captureWidth()==288,"new group format");
         Video d=new Video(()->{});
         d.direct=new ProfileWire();
         d.receive(java.nio.ByteBuffer.allocate(10).put((byte)1).putLong(777).put((byte)1).array());
         check(d.captureWidth()==384,"old direct format");
         d.direct.receive(new byte[]{6,1});
         check(d.captureWidth()==576,"new direct format");
         System.out.println("PASS old and updated video format selection");
      } finally {
         Files.deleteIfExists(png); Files.deleteIfExists(jpg); Files.deleteIfExists(saved); Files.deleteIfExists(dir);
      }
   }
}
