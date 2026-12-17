package dev.pocket;

import java.io.*;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

// In-memory TURN transport. No real network, game, microphone or camera.
public final class GroupTest {
   static final Fake[] relay = new Fake[6];
   static final Turn[] calls = new Turn[6];
   static final AtomicBoolean fault = new AtomicBoolean();
   static final Set<String> heard = ConcurrentHashMap.newKeySet();
   static final AtomicIntegerArray images = new AtomicIntegerArray(6);
   static final String[][] secrets = new String[6][6];
   static final int[] colors = {0xffe02020,0xff20e020,0xff2020e0,0xff20e0e0,0xffe0e020,0xffe020e0};

   static class Fake extends Socket {
      final int index;
      volatile int maxPayload=1350, dropped;
      volatile boolean blackout;
      volatile int delayMs,lossEvery;
      int parts;
      static final ScheduledExecutorService network=Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().factory());
      final byte[] address;
      final BlockingQueue<byte[]> incoming = new LinkedBlockingQueue<>();
      Fake(int index) throws Exception {
         this.index = index;
         address = Turn.xor(ByteBuffer.allocate(8).putShort((short)1).putShort((short)(5000+index)).putInt(0xc0000201+index).array());
         relay[index] = this;
      }
      public void setSoTimeout(int ms) {}
      public void close() { incoming.offer(new byte[0]); }
      public InputStream getInputStream() {
         return new InputStream() {
            ByteArrayInputStream current = new ByteArrayInputStream(new byte[0]);
            public int read() throws IOException {
               try {
                  if (current.available()==0) current = new ByteArrayInputStream(incoming.take());
                  return current.read();
               } catch (InterruptedException e) { throw new IOException(e); }
            }
            public int read(byte[] b,int off,int len) throws IOException {
               if (len==0) return 0;
               if (current.available()>0) return current.read(b,off,len);
               int first=read();
               if(first<0) return -1;
               b[off]=(byte)first;
               return 1;
            }
         };
      }
      public OutputStream getOutputStream() {
         return new OutputStream() {
            public void write(int b) { throw new AssertionError(); }
            public void write(byte[] b,int off,int len) throws IOException {
               try {
                  Turn.Message m = Turn.read(new DataInputStream(new ByteArrayInputStream(b,off,len)));
                  if(m.type()!=22) {
                     incoming.add(Turn.packet(256 | m.type(),m.id(),Map.of(22,address),null));
                     return;
                  }
                  for(Fake peer:relay) if(peer!=null && Arrays.equals(m.attrs().get(18),peer.address)) {
                     byte[] data=m.attrs().get(19);
                     if(blackout && ByteBuffer.wrap(data).getLong()<0){dropped++;return;}
                     if(data.length>maxPayload){dropped++; return;}
                     if(ByteBuffer.wrap(data).getLong()<0 && data.length>42) images.incrementAndGet(peer.index);
                     if(lossEvery>0 && data.length>64 && ++parts%lossEvery==0){dropped++;return;}
                     byte[] packet=Turn.packet(23,m.id(),Map.of(18,address,19,data),null);
                     if(delayMs>0)network.schedule(()->peer.incoming.offer(packet),delayMs,TimeUnit.MILLISECONDS);
                     else peer.incoming.add(packet);
                     return;
                  }
                  throw new IOException("no route");
               } catch(Exception e) {throw new IOException(e);}
            }
         };
      }
   }
   static void check(boolean ok,String label) {
      if(!ok || fault.get()) throw new AssertionError(label+" relayFault="+fault);
   }
   static void until(String label,BooleanSupplier test) throws Exception {
      long end=System.nanoTime()+8_000_000_000L;
      while(!test.getAsBoolean() && System.nanoTime()<end && !fault.get()) Thread.sleep(10);
      check(test.getAsBoolean(),label);
      System.out.println("PASS "+label);
   }
   static Turn make(int n,boolean group) throws Exception {
      return calls[n]=new Turn(new Fake(n),"mock","mock",group?null:secrets[0][1],group?0:n+1);
   }
   static void links(int count) throws Exception {
      for(int i=0;i<count;i++){
         List<Turn.Peer> others=new ArrayList<>();
         for(int j=0;j<count;j++) if(i!=j)
            others.add(new Turn.Peer("P"+j,calls[j].address,secrets[i][j],i<j?1:2));
         calls[i].updateGroup(others);
      }
   }
   static boolean paired(int count) {
      for(int i=0;i<count;i++) {
         Video v=calls[i].video;
         int n=0;
         for(GroupFeed f:v.feeds) if(f.paired(v.token,System.nanoTime())) n++;
         if(n!=count-1)return false;
      }
      return true;
   }
   static int[] frame(int i) {
      int[] result=new int[384*320];
      Arrays.fill(result,colors[i]);
      Random random=new Random(i);
      for(int j=0;j<result.length/2;j++) result[j]=random.nextInt();
      return result;
   }
   static boolean correct(int i,int[] image) {
      if(image==null)return false;
      for(int shift=0;shift<24;shift+=8)
         if(Math.abs(((image[image.length * 4 / 5]>>shift)&255)-((colors[i]>>shift)&255))>10)return false;
      return true;
   }
   static boolean displayed(int count) {
      for(int i=0;i<count;i++) {
         Video v=calls[i].video;
         for(GroupFeed f:v.feeds) {
            int peer=Integer.parseInt(f.name.substring(1));
            if(peer<count && !correct(peer,f.image(v.token,System.nanoTime())))return false;
         }
      }
      return true;
   }
   static void send(int count) {
      for(int i=0;i<count;i++) {
         Video v=calls[i].video;
         v.picture(v.token,frame(i));
      }
   }
   static void group() throws Exception {
      for(int i=0;i<6;i++) {
         int n=i;
         make(i,true).startGroup((from,data)->heard.add(n+":"+from+":"+data[0]),()->fault.set(true));
      }
      links(6);
      until("six voice clients ready",()->Arrays.stream(calls).allMatch(c->c.ready));
      for(int i=0;i<5;i++) calls[i].video.joinGroup();
      until("five opt in, sixth stays voice only",()->paired(5));
      send(5);
      until("20 independent remote feeds, JPEG reassembly and colors",()->displayed(5));
      check(images.get(5)==0 && calls[5].video.state==Video.State.OFF,"no unsolicited pictures");
      calls[5].video.joinGroup();
      until("late video join",()->paired(6));
      links(6);
      send(6);
      for(int i=0;i<6;i++)calls[i].offer(new byte[]{(byte)i});
      until("30 simultaneous remote pictures",()->displayed(6));
      until("voice traffic reaches all 30 destinations",()->heard.size()==30);
      for(int i=0;i<6;i++)check(images.get(i)>5,"multiple fragments");
      Video last=calls[5].video;
      long old=last.token;
      last.stop();
      until("camera off without leaving voice",()->paired(5));
      int before=images.get(5);
      send(5);
      calls[5].offer(new byte[]{99});
      until("voice continues after camera off",()->heard.contains("0:P5:99"));
      Thread.sleep(350);
      check(before==images.get(5),"no new images to off client");
      last.joinGroup();
      check(old!=last.token,"fresh session");
      until("opt back in",()->paired(6));
      links(5);
      until("removed member no longer in gallery",()->calls[0].video.feeds.size()==4 && paired(5));
      GroupFeed f=calls[0].video.feeds.getFirst();
      check(!f.paired(calls[0].video.token,System.nanoTime()+6_000_000_000L),"expired consent");
      System.out.println("PASS expiry and stop delivery");
   }
   static void direct() throws Exception {
      Turn a=make(0,false),b=make(1,false);
      a.start(b.address,x->{},()->fault.set(true));
      b.start(a.address,x->{},()->fault.set(true));
      until("direct voice ready",()->a.ready&&b.ready);
      a.video.invite();
      until("direct invite",()->b.video.state==Video.State.INVITED);
      b.video.accept();
      until("direct accept",()->a.video.enhanced()&&b.video.enhanced()&&a.video.state==Video.State.ON);
      send(2);
      until("direct video both directions",()->correct(1,a.video.remote)&&correct(0,b.video.remote));
      b.video.stop();
      until("direct hang up video",()->a.video.state==Video.State.OFF);
   }
   public static void main(String[] args) throws Exception {
      for(int i=0;i<6;i++) for(int j=i+1;j<6;j++){
         byte[] key=new byte[32];
         new java.security.SecureRandom().nextBytes(key);
         secrets[i][j]=secrets[j][i]=Base64.getEncoder().encodeToString(key);
      }
      try {group();} finally {for(Turn t:calls)if(t!=null)t.close();}
      try {direct();} finally {for(Turn t:calls)if(t!=null)t.close();}
   }
}
