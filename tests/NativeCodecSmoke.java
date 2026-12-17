package dev.pocket;
import java.io.*;
import java.nio.*;
import java.nio.file.*;

public final class NativeCodecSmoke {
    public static void main(String[] args)throws Exception{
        var encode=new NativeVideo();var decode=new NativeVideo();
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(args[0]))))) {
            int n=in.readInt(),count=0,keys=0,max=0;
            for(int i=0;i<n;i++){
                var p=new int[432*624];
                ByteBuffer.wrap(in.readNBytes(432*624*4)).asIntBuffer().get(p);
                boolean force=i==0||i==18;
                byte[] packet=encode.encode(p,force);
                if(packet.length==0){System.out.println("oversize at "+i);continue;}
                AvcPacket.Info shape=AvcPacket.inspect(packet,packet.length);
                if(force&&!shape.key())throw new AssertionError("did not force key at "+i);
                if(shape.key()){
                    keys++;
                    System.out.println("key "+i+" "+shape+" size "+packet.length);
                }
                int[] pixels=decode.decode(packet,packet.length,i==18);
                if(pixels.length!=432*624)throw new AssertionError();
                count++;max=Math.max(max,packet.length);
            }
            if(count!=n||keys<2)throw new AssertionError("unsupported oversized output");
            System.out.println("PASS helper protocol verified "+n+" decoded frames, key force/recovery, max "+max+" bytes");
        }finally{encode.close();decode.close();}
    }
}