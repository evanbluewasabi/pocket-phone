package dev.pocket;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

// Indexed Motion JPEG AVI. All disk access is serialized by the camera executor.
final class Clip implements AutoCloseable {
 static final int W=768,H=640,FPS=30,MAX=FPS*120;
 static int rate(Path file)throws IOException{
    try(var f=new RandomAccessFile(file.toFile(),"r")){
      f.seek(128);
      int scale=Integer.reverseBytes(f.readInt()),fps=Integer.reverseBytes(f.readInt());
      if(scale!=1||(fps!=20&&fps!=FPS))throw new IOException("Unsupported frame rate");
      return fps;
    }
 }
 final RandomAccessFile io;
 final List<Integer> positions=new ArrayList<>(),sizes=new ArrayList<>();
 final Path target,temp;
 long movi;
 void tag(String id)throws IOException{io.writeBytes(id);}
 void word(int n)throws IOException{io.writeInt(Integer.reverseBytes(n));}
 void half(int n)throws IOException{io.writeShort(Short.reverseBytes((short)n));}
 void words(int... nums)throws IOException{for(int v:nums)word(v);}
 void patch(long p,int v)throws IOException{long end=io.getFilePointer();io.seek(p);word(v);io.seek(end);}
 Clip(Path file)throws IOException{
    target=file;temp=Files.createTempFile(file.getParent(),"clip-",".part");
    io=new RandomAccessFile(temp.toFile(),"rw");
    try{
     tag("RIFF");word(0);tag("AVI ");tag("LIST");word(192);tag("hdrl");
     tag("avih");word(56);words(1000000/FPS,0,0,16,0,0,1,W*H*3,W,H,0,0,0,0);
     tag("LIST");word(116);tag("strl");tag("strh");word(56);tag("vids");tag("MJPG");
     words(0,0,0,1,FPS,0,0,W*H*3,-1,0);half(0);half(0);half(W);half(H);
     tag("strf");word(40);words(40,W,H);half(1);half(24);tag("MJPG");words(W*H*3,0,0,0,0);
     tag("LIST");word(0);movi=io.getFilePointer();tag("movi");
    }catch(IOException e){io.close();throw e;}
 }
 void frame(BufferedImage image,int tick)throws IOException{
    if(tick<positions.size()||positions.size()>=MAX)return;
    byte[] data=Pictures.jpeg(image,.82f);
    while(positions.size()<=Math.min(tick,MAX-1)){
       int off=(int)(io.getFilePointer()-movi);
       tag("00dc");word(data.length);io.write(data);if((data.length&1)!=0)io.write(0);
       positions.add(off);sizes.add(data.length);
    }
 }
 public void close()throws IOException{
   try(io){
     int n=sizes.size();
     patch(48,n);patch(140,n);patch(movi-4,(int)(io.getFilePointer()-movi));
     tag("idx1");word(16*n);
     for(int i=0;i<n;i++){tag("00dc");words(16,positions.get(i),sizes.get(i));}
     patch(4,(int)io.length()-8);
   }
   if(sizes.isEmpty()){Files.deleteIfExists(temp);throw new IOException("No frames");}
   Files.move(temp,target);
 }
 static BufferedImage read(Path file,int frame)throws IOException{
    try(var f=new RandomAccessFile(file.toFile(),"r")){
      f.seek(48);int n=Integer.reverseBytes(f.readInt());
      if(n<=0||n>MAX)throw new IOException();
      f.seek(f.length()-16L*n+16L*(frame%n)+8);
      long pos=220L+Integer.reverseBytes(f.readInt());
      int size=Integer.reverseBytes(f.readInt());
      if(size<1||size>3000000||pos<224||pos+size+8>f.length())throw new IOException();
      f.seek(pos+8);byte[] jpg=new byte[size];f.readFully(jpg);
      try(var stream=new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(jpg))){
        var decoder=ImageIO.getImageReadersByFormatName("jpeg").next();
        try{decoder.setInput(stream);if(decoder.getWidth(0)!=W||decoder.getHeight(0)!=H)throw new IOException();return decoder.read(0);}
        finally{decoder.dispose();}
      }
    }
 }
}
