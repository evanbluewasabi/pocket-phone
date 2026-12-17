package dev.pocket;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** One optional, local Windows helper per accepted direct call. Its only input
 * is prepared game pixels or the bounded call access unit. No shell or service. */
final class NativeVideo implements AutoCloseable {
    static final int MAX_AU=42_000, MAGIC=0x504b5431;
    static final int WIDTH=432, HEIGHT=624, RAW=WIDTH*HEIGHT*4;
    static final String DIGEST="fe8d89e6acc8059ed9db93a8b32b4dcf86afc86f3145421ca429903f9d7b8a21".toLowerCase(java.util.Locale.ROOT);
    private static final ScheduledExecutorService CLOCK=Executors.newSingleThreadScheduledExecutor(
        Thread.ofPlatform().daemon().name("Pocket codec watchdog").factory());
    private volatile Process process;
    private final AtomicBoolean closed=new AtomicBoolean();
    private DataInputStream input;
    private DataOutputStream output;
    private volatile Path work,exe;
    private final byte[] writePixels=new byte[RAW];

    static boolean supported(){
        return !Boolean.getBoolean("pocket.h264.disabled")
            &&System.getProperty("os.name","").startsWith("Windows")
            &&System.getProperty("os.arch","").equalsIgnoreCase("amd64")
            &&NativeVideo.class.getResource("/pocket-codec/PocketCodec.exe")!=null;
    }
    private void start() throws Exception{
        if(closed.get())throw new IOException("Codec closed");
        if(process!=null)return;
        if(!supported())throw new IOException("Codec not available");
        byte[] binary;
        try(var in=NativeVideo.class.getResourceAsStream("/pocket-codec/PocketCodec.exe")){
            if(in==null)throw new FileNotFoundException("Codec");
            binary=in.readNBytes(245761);
        }
        if(binary.length<1000||binary.length>245760||!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(binary)).equals(DIGEST))
            throw new IOException("Invalid codec binary");
        work=Files.createTempDirectory("pocket-codec-");
        exe=work.resolve("PocketCodec.exe");
        Files.write(exe,binary,StandardOpenOption.CREATE_NEW);
        var pb=new ProcessBuilder(exe.toString()).directory(work.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
        Map<String,String> env=pb.environment();
        String win=env.getOrDefault("SystemRoot",env.getOrDefault("WINDIR","C:\\Windows"));
        env.clear();env.put("SystemRoot",win);env.put("WINDIR",win);
        env.put("PATH",win+"\\System32;"+win);
        env.put("TEMP",work.toString());env.put("TMP",work.toString());
        Process p=pb.start();process=p;
        p.onExit().thenRun(this::cleanup);
        if(closed.get()){p.destroyForcibly();throw new IOException("Codec closed");}
        input=new DataInputStream(new BufferedInputStream(p.getInputStream(),65536));
        output=new DataOutputStream(new BufferedOutputStream(p.getOutputStream(),65536));
        if(input.readInt()!=MAGIC)throw new IOException("Invalid local codec greeting");
    }
    synchronized byte[] encode(int[] pixels,boolean key)throws Exception{
        if(pixels.length!=WIDTH*HEIGHT)throw new IOException("Invalid portrait");
        ByteBuffer.wrap(writePixels).asIntBuffer().put(pixels);
        return exchange(1|(key?128:0),writePixels,RAW,MAX_AU);
    }
    synchronized int[] decode(byte[] data,int len,boolean key)throws Exception{
        byte[] decoded=exchange(2|(key?128:0),data,len,RAW);
        if(decoded.length!=RAW)throw new IOException("Invalid native frame length");
        int[] pixels=new int[WIDTH*HEIGHT];
        ByteBuffer.wrap(decoded).asIntBuffer().get(pixels);return pixels;
    }
    private byte[] exchange(int op,byte[] data,int len,int max)throws Exception{
        var timer=CLOCK.schedule(this::close,process==null?2000:400,TimeUnit.MILLISECONDS);
        try{
            start();
            output.writeByte(op);output.writeInt(len);output.write(data,0,len);output.flush();
            int n=input.readInt();
            if(n<0||n>max)throw new IOException("Codec response too large");
            byte[] ans=input.readNBytes(n);
            if(ans.length!=n||closed.get())throw new EOFException("Codec lost");
            return ans;
        }catch(Exception e){close();throw e;}
        finally{timer.cancel(false);}
    }
    private void cleanup(){
        try{if(exe!=null)Files.deleteIfExists(exe);}catch(IOException ignored){}
        try{if(work!=null)Files.deleteIfExists(work);}catch(IOException ignored){}
    }
    @Override public void close(){
        if(!closed.compareAndSet(false,true))return;
        Process p=process;
        if(p!=null){p.destroyForcibly();}else cleanup();
    }
}