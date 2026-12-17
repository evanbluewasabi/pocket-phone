package dev.pocket;

import java.util.*;
import java.util.concurrent.locks.LockSupport;
import java.nio.ByteBuffer;
import static dev.pocket.GroupTest.*;

public final class FrameRateTest {
   static int[][] samples = new int[16][];
   static void prepare(boolean high) {
      int width=768, height=640;
      ByteBuffer fb=ByteBuffer.allocateDirect(width*height*4);
      for(int k=0;k<samples.length;k++) {
         fb.clear();
         for (int y=0;y<height;y++) for(int x=0;x<width;x++) {
            int u=x+8*k;
            int hue=(y<300 ? 0x507834 : y>480 ? 0x80b9e8 : 0x8e7249);
            int detail=((u/24+y/24)%2)*27+((u/8*7+y/8*19)%15);
            if (Math.abs(u-400)<100 && y>150 && y<490) hue=y>390?0xb58452:0x317caa;
            fb.putInt(((hue+detail*0x010101)<<8)|255);
         }
         samples[k]=Pictures.sample(fb,width,height,high ? 576 : 288);
         check(samples[k].length==(high?576*480:288*240),"capture size");
      }
   }
   static void pacing() {
      Video v=new Video(()->{});
      v.group=true;
      v.joinGroup();
      for(int hz:new int[]{60,75,120,144,240}) {
         long base=hz*10_000_000_000L;
         int n=0;
         for(int i=0;i<hz*10;i++) if(v.reserveCapture(base+i*1_000_000_000L/hz))n++;
         check(n==600,"clock at "+hz+" Hz = "+n);
      }
      System.out.println("PASS 600 frame slots in 10 simulated seconds at 60, 75, 120, 144 and 240 Hz");
   }
   static void run(boolean group,int senders) throws Exception {
      int clients=group?6:2;
      int streams=senders*(clients-1);
      int[][] previous=new int[streams][];
      int[] counts=new int[streams];
      long start=System.nanoTime(), next=start;
      int tick=0, captures=0;
      while(true) {
         long now=System.nanoTime();
         if(now-start>=7_000_000_000L)break;
         boolean measuring=now-start>=2_000_000_000L;
         if(now>=next) {
            for(int j=0;j<senders;j++){
               Video v=calls[j].video;
               if(v.reserveCapture(now)){
                  v.picture(v.token,samples[(tick+j)%samples.length],now);
                  if(measuring)captures++;
               }
            }
            if((tick%3)==0) for(int j=0;j<clients;j++)calls[j].offer(new byte[]{(byte)j});
            tick++;
            next=start+tick*1_000_000_000L/120;
         }
         int index=0;
         for(int i=0;i<clients;i++){
            Video v=calls[i].video;
            for(int s=0;s<senders;s++) if(s!=i) {
               int[] image=group?v.feeds.get(s<i?s:s-1).image(v.token,now):v.remote;
               if(image!=null && image!=previous[index]){
                  if (measuring) check(image.length == (group ? 288*240 : 576*480), "delivered size");
                  previous[index]=image;
                  if(measuring)counts[index]++;
               }
               index++;
            }
         }
         LockSupport.parkNanos(500_000L);
      }
      var stats=Arrays.stream(counts).summaryStatistics();
      System.out.printf(Locale.ROOT,"%s: %d sender(s), %d streams, %.1f capture FPS, received %.2f mean (%.1f min, %.1f max)%n",
         group?"Group":"Direct",senders,streams,captures/(5.0*senders),stats.getAverage()/5.0,stats.getMin()/5.0,stats.getMax()/5.0);
      check(stats.getMin()>0,"all streams received");
   }
   public static void main(String[] args)throws Exception {
      pacing();
      for(int i=0;i<6;i++) for(int j=i+1;j<6;j++){
         byte[] key=new byte[32];
         new java.security.SecureRandom().nextBytes(key);
         secrets[i][j]=secrets[j][i]=Base64.getEncoder().encodeToString(key);
      }
      prepare(true);
      try{
         Turn a=make(0,false),b=make(1,false);
         a.start(b.address,x->{},()->fault.set(true));
         b.start(a.address,x->{},()->fault.set(true));
         until("direct ready",()->a.ready&&b.ready);
         a.video.invite();
         until("request",()->b.video.state==Video.State.INVITED);
         b.video.accept();
         until("connected",()->a.video.state==Video.State.ON);
         until("both clients support high resolution",()->a.video.direct.compatible && b.video.direct.compatible);
         check(a.video.reduced() && b.video.reduced(),"conservative direct startup");
         run(false,2);
      }finally{for(Turn t:calls)if(t!=null)t.close();}
      prepare(false);
      try{
         for(int i=0;i<6;i++)make(i,true).startGroup((n,b)->{},()->fault.set(true));
         links(6);
         until("group ready",()->Arrays.stream(calls).allMatch(c->c.ready));
         for(Turn t:calls)t.video.joinGroup();
         until("group paired",()->paired(6));
         run(true,1);
         run(true,6);
      }finally{for(Turn t:calls)if(t!=null)t.close();}
   }
}
