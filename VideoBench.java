package dev.pocket;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Wall-clock sampling of complete incoming frames. Same swing fixture on all
 * rendered clients, bounded in time; no platform-specific process polling. */
final class VideoBench {
    static final java.util.concurrent.atomic.LongAdder bytes=new java.util.concurrent.atomic.LongAdder(),parts=new java.util.concurrent.atomic.LongAdder(),inter=new java.util.concurrent.atomic.LongAdder(),dequeuedFrames=new java.util.concurrent.atomic.LongAdder();
    static void wire(byte[] p){
        if(p.length<16||p[0]!=4)return;
        bytes.add(p.length+85L);parts.increment();
        if(p[13]==0){dequeuedFrames.increment();if((p[14]&64)!=0)inter.increment();}
    }
    static java.lang.reflect.Field field(String n){
        try{var f=Video.class.getDeclaredField(n);f.setAccessible(true);return f;}
        catch(Exception e){throw new AssertionError(e);}
    }
    static final java.lang.reflect.Field encode=field("encoding"),decode=field("decoding"),submitted=field("lastSubmitted"),interval=field("interval");
    static long num(java.lang.reflect.Field f,Video v){
        try{return f.getLong(v);}catch(Exception e){throw new AssertionError(e);}
    }
    static boolean busy(java.lang.reflect.Field f,Video v){try{return f.getBoolean(v);}catch(Exception e){throw new AssertionError(e);}}
    static int stamp(int[] p){
        int h=1;for(int i=0;i<p.length;i+=13)h=31*h+p[i];
        return h;
    }
    static int width(int[] p){
        if(p.length==432*624)return 432;
        if(p.length==288*416)return 288;
        return Pictures.width(p);
    }
    static int height(int[] p){int w=width(p);return p.length/w;}
    static void record(ClientGameTestContext c, String label, Video local, Video incoming){
        if(!Boolean.getBoolean("pocket.test.measure"))return;
        long start=System.nanoTime(),stop=start+12_000_000_000L;
        int[] stats={0,0,0,Integer.MAX_VALUE,0,0,0,0,0,0,0};
        long[] bins=new long[12];
        long[] sums=new long[2];
        int[] prior={incoming.remote==null?0:stamp(incoming.remote)};
        var collected=label.endsWith("diamond")?new java.util.ArrayList<int[]>():null; 
        long bytes0=bytes.sum(),packets0=parts.sum(),frames0=dequeuedFrames.sum(),inter0=inter.sum();
        var observer=Thread.startVirtualThread(()->{
            int[] lastLocal=local.local,lastRx=incoming.remote;
            while(System.nanoTime()<stop){
                int[] r=incoming.remote,l=local.local;
                if(r!=null&&r!=lastRx){
                    stats[0]++;stats[5]=Math.max(stats[5],r.length);
                    int signature=stamp(r);
                    if(signature!=prior[0]&&width(r)==432){stats[6]++;bins[Math.clamp((int)((System.nanoTime()-start)/1_000_000_000L),0,11)]++;}
                    prior[0]=signature;
                }
                if(l!=null&&l!=lastLocal){
                    stats[1]++;sums[0]+=Math.max(0,System.nanoTime()-num(submitted,local));
                    if(collected!=null&&collected.size()<120&&width(l)==432)collected.add(l);
                }
                stats[7]++;if(busy(encode,local))stats[8]++;if(busy(decode,incoming))stats[9]++;
                sums[1]+=num(interval,local);
                lastRx=r;lastLocal=l;
                java.util.concurrent.locks.LockSupport.parkNanos(1_000_000);
            }
        });
        c.waitFor(m->{
            long now=System.nanoTime();
            if(now>=stop || m.player==null)return true;
            float t=(now-start)*1e-9f;
            m.player.setYRot(13*(float)Math.sin(t*.9));m.player.setXRot(4*(float)Math.sin(t*.7));
            int fps=m.getFps();if(fps>0){stats[2]+=fps;stats[3]=Math.min(fps,stats[3]);stats[4]++;}
            return false;
        },720);
        try{observer.join();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError(e);}
        if(collected!=null){
            try(var out=new java.io.DataOutputStream(new java.io.BufferedOutputStream(java.nio.file.Files.newOutputStream(java.nio.file.Path.of("fixture-frames.bin"))))){
                out.writeInt(collected.size());
                byte[] buf=new byte[432*624*4];
                var writer=java.nio.ByteBuffer.wrap(buf).asIntBuffer();
                for(var frame:collected){writer.clear().put(frame);out.write(buf);}
            }catch(java.io.IOException e){throw new AssertionError(e);}
        }
        System.out.println(String.format(java.util.Locale.ROOT, "face-bench %s: decoded %d, unique portrait %d, captured %d over 12s, avg game FPS %.1f min %d, portrait bins %s",
                label,stats[0],stats[6],stats[1],stats[2]/(double)Math.max(1,stats[4]),stats[3],java.util.Arrays.toString(bins)));
        System.out.println(String.format(java.util.Locale.ROOT,"face-bench wire: %d bytes, %d parts, %d frames (%d temporal), avg interval %.2fms, capture/readback %.2fms, encode busy %.1f%%, decode busy %.1f%%",
                bytes.sum()-bytes0,parts.sum()-packets0,dequeuedFrames.sum()-frames0,inter.sum()-inter0,
                sums[1]/(1e6*Math.max(1,stats[7])),sums[0]/(1e6*Math.max(1,stats[1])),
                100.0*stats[8]/Math.max(1,stats[7]),100.0*stats[9]/Math.max(1,stats[7])));
    }
}