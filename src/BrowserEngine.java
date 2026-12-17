package dev.pocket;

import java.io.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static java.nio.charset.StandardCharsets.*;

/** Per-tab worker. Reads opaque JPEG frames and small status codes only.
 * No network listener, user-supplied executable, JS bridge, or persistent user profile.
 * No disk IO, image decoding or process wait on the game thread.
 */
final class BrowserEngine implements AutoCloseable {
    static final int W=684,H=882,WIDE_W=1024,WIDE_H=576;
    // Low two bits: portrait (0), manual Wide (1), native fullscreen (2), fitted video (3).
    // The remaining bits make old frames and old pointer events identifiable.
    volatile int view;
    static boolean wide(int v){return (v&3)!=0;}
    static int width(int v){return wide(v)?WIDE_W:W;}
    static int height(int v){return wide(v)?WIDE_H:H;}
    static int viewport(byte[] b)throws StreamCorruptedException{
        if(b.length<4)throw new StreamCorruptedException();
        int v=(b[0]&255)|((b[1]&255)<<8)|((b[2]&255)<<16)|(b[3]<<24);
        if(v<0)throw new StreamCorruptedException();
        return v;
    }
    static final String HOME="https://www.google.com/";
    final boolean fixture=Boolean.getBoolean("pocket.web.fixture");
    volatile String source="",error="";
    volatile boolean started,loading,failed,closed;
    private final AtomicReference<int[]> latest=new AtomicReference<>(),recycled=new AtomicReference<>();
    private final BlockingQueue<String> input=new ArrayBlockingQueue<>(128);
    private final String initial;
    private volatile Process process;
    private volatile boolean userClosed,decoded;
    final BrowserDiag diag=new BrowserDiag();
    volatile boolean paused,retrying,recovering;
    volatile int retries,recoveries,fallbacks,pauses,navigations;
    private String mode(){
        if(!fixture)return "--phone";
        if(Boolean.getBoolean("pocket.web.diagnostic.failController"))return "--fixture-fail";
        return switch(System.getProperty("pocket.web.fixture.capture","")){
            case "glitch" -> "--fixture-glitch";
            case "fallback" -> "--fixture-fallback";
            case "stuck" -> "--fixture-stuck";
            default -> "--fixture";
        };
    }
    void watchdog(long elapsed){
        if(closed||failed||elapsed<20_000_000_000L)return;
        if(!started){diag.fail("TIMEOUT_INIT","TIMEOUT","-",0);failed=true;close();}
        else if(!decoded)diag.delayed();
    }
    private volatile Path work;
    private final Thread shutdown=new Thread(this::stop,"Pocket web shutdown");
    BrowserEngine(String initial){
        this.initial=initial;
        try{
            Runtime.getRuntime().addShutdownHook(shutdown);
            thread("Pocket web frames",this::run);
        }catch(RuntimeException|LinkageError e){diag.failure("JAVA_SUPPORT",e);failed=closed=true;}
    }
    private static void thread(String name,Runnable task){
        Thread t=new Thread(task,name);t.setDaemon(true);t.start();
    }
    static boolean supported(){
        return !Boolean.getBoolean("pocket.web.disabled")&&System.getProperty("os.name","").startsWith("Windows")
            &&System.getProperty("os.arch","").equalsIgnoreCase("amd64");
    }

    static String destination(String input){
        if(input==null)return null;
        String s=input.strip();
        if(s.isEmpty()||s.length()>2048||s.indexOf('\\')>=0||s.startsWith("/")||
           s.codePoints().anyMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT))return null;
        boolean scheme=s.matches("(?i)^[a-z][a-z0-9+.\\-]*:.*");
        String hostPart=s.split("[/?#]",2)[0];
        if(!scheme&&(!hostPart.contains(".")||hostPart.contains(" "))){
            if(s.contains("@")||s.length()>512||s.equalsIgnoreCase("localhost"))return null;
            return HOME+"search?q="+URLEncoder.encode(s,UTF_8);
        }
        try{
            URI uri=URI.create(scheme?s:"https://"+s);
            String h=uri.getHost();
            if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getRawUserInfo()!=null||h==null||
                    !h.matches("(?i)[a-z0-9.-]+\\.[a-z]{2,63}")||uri.getPort()!=-1||!uri.getRawAuthority().equals(h)||
                    h.matches("(?i).*\\.(localhost|local|internal|home|lan|arpa)"))return null;
            String ascii=uri.toASCIIString();
            return ascii.length()<=4096?ascii:null;
        }catch(IllegalArgumentException e){return null;}
    }

    private Path extract(String name,String expected) throws Exception{
        Path path=work.resolve(name);
        try(InputStream in=BrowserEngine.class.getResourceAsStream("/webview2/"+name)){
            if(in==null)throw new FileNotFoundException();
            byte[] data=in.readNBytes(2000001);
            if(data.length>2000000||!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)).equalsIgnoreCase(expected))
                throw new java.security.DigestException();
            Files.write(path,data,StandardOpenOption.CREATE_NEW);
        }
        return path;
    }
    private void run(){
        String current="JAVA_SUPPORT";
        try{
            if(closed)return;
            if(!supported()){diag.fail("JAVA_SUPPORT",Boolean.getBoolean("pocket.web.disabled")?"DISABLED":"PLATFORM","-",0);failed=true;return;}
            diag.step(current="TEMP_DIR");
            work=Files.createTempDirectory("pocket-web-");
            diag.step(current="EXTRACT_EXE");
            Path exe=extract("PocketPhoneWeb.exe",BrowserHashes.EXE);
            diag.step(current="EXTRACT_CORE");
            extract("Microsoft.Web.WebView2.Core.dll",BrowserHashes.CORE);
            diag.step(current="EXTRACT_LOADER");
            extract("WebView2Loader.dll",BrowserHashes.LOADER);
            diag.step(current="HELPER_START");
            ProcessBuilder pb=new ProcessBuilder(exe.toString(),mode())
                .directory(work.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
            // In particular do not inherit browser debugging flags, developer overrides,
            // user access tokens or the JVM's PATH.
            Map<String,String> env=pb.environment();
            Set<String> keep=Set.of("SYSTEMROOT","WINDIR","PROGRAMFILES","PROGRAMFILES(X86)","PROGRAMW6432",
                "SYSTEMDRIVE","LOCALAPPDATA","APPDATA","USERPROFILE","HOMEDRIVE","HOMEPATH","OS","PROCESSOR_ARCHITECTURE");
            env.keySet().removeIf(k->!keep.contains(k.toUpperCase(Locale.ROOT)));
            String win=System.getenv("SystemRoot");
            env.put("PATH",win+"\\System32;"+win);env.put("TEMP",work.toString());env.put("TMP",work.toString());
            if(closed)return;
            process=pb.start();
            diag.step(current="HANDSHAKE");
            if(closed)return;
            thread("Pocket web controls",this::write);
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(process.getInputStream(),65536))){
                while(!closed){
                    int kind=in.readUnsignedByte();
                    current="IPC_FRAME";
                    int size=Integer.reverseBytes(in.readInt());
                    if(size<0||size>(kind=='F'?2097156:32768))throw new StreamCorruptedException();
                    byte[] bytes=in.readNBytes(size);
                    if(bytes.length!=size)throw new EOFException();
                    switch(kind){
                        case 'V' -> {
                            if(size!=4)throw new StreamCorruptedException();
                            int next=viewport(bytes);
                            latest.set(null);view=next;
                        }
                        case 'F' -> {
                            if(viewport(bytes)!=view)continue;
                            if(!decoded)diag.step("FRAME_READ");
                            current="FRAME_DECODE";
                            decode(bytes);
                            if(!decoded){decoded=true;diag.step("FRAME_DECODE");}
                        }
                        case 'P','W','X','B','Y','S' -> {
                            diag.nativeEvent(kind,bytes);
                            if(kind=='B'){retries++;recovering=true;}
                            if(kind=='S'){pauses++;paused=true;retrying=false;recovering=false;}
                            if(kind=='Y'){
                                if(new String(bytes,US_ASCII).startsWith("CAPTURE_FALLBACK:"))fallbacks++;
                                recoveries++;paused=false;retrying=false;recovering=false;
                            }
                            if(kind=='X'){failed=true;return;}
                        }
                        case 'R' -> started=true;
                        case 'U' -> source=new String(bytes,UTF_8);
                        case 'L' -> {navigations++;loading=true;error="";}
                        case 'D' -> loading=false;
                        case 'E' -> error=new String(bytes,UTF_8);
                        default -> throw new StreamCorruptedException();
                    }
                    current="IPC_READ";
                }
            }
        }catch(Exception|LinkageError e){if(!closed){diag.failure(current,e);failed=true;}}
        finally{
            stop();
            try{Runtime.getRuntime().removeShutdownHook(shutdown);}catch(IllegalStateException ignored){}
        }
    }
    private void write(){
        try(OutputStream out=new BufferedOutputStream(process.getOutputStream())){
            if(!fixture){
                String url=destination(initial);
                if(url==null)throw new IOException("Invalid home page");
                out.write(("GO "+encode(url)+"\n").getBytes(US_ASCII));out.flush();
            }
            while(!closed){
                String s=input.take();
                if(s.equals("QUIT"))break;
                out.write(s.getBytes(US_ASCII));out.write(10);out.flush();
            }
            out.write("QUIT\n".getBytes(US_ASCII));out.flush();
        }catch(Exception e){if(!closed){diag.failure("IPC_WRITE",e);failed=true;}}
    }
    static String encode(String s){return Base64.getEncoder().encodeToString(s.getBytes(UTF_8));}
    void resumeCapture(){
        if(!paused||retrying||closed)return;
        retrying=true;send("RESUME");
    }
    void send(String command){
        if(!closed&&command.length()<8192&&command.indexOf('\n')<0&&command.indexOf('\r')<0){
            if(command.equals("BLUR")){input.clear();retrying=false;}
            if(!input.offer(command)&&!command.startsWith("MOVE ")){
                input.clear();input.offer("BLUR");input.offer("FOCUS");
            }
        }
    }
    private void decode(byte[] jpeg) throws IOException{
        // Use a memory-backed stream; no image cache on disk or browser history in logs.
        int w=width(view),h=height(view);
        var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(jpeg,4,jpeg.length-4));
        BufferedImage image=ImageIO.read(stream);
        if(image==null||image.getWidth()!=w||image.getHeight()!=h)throw new IOException("Unexpected frame size");
        int[] pixels=recycled.getAndSet(null);
        if(pixels!=null&&pixels.length!=w*h)pixels=null;
        pixels=image.getRGB(0,0,w,h,pixels,0,w);
        int[] old=latest.getAndSet(pixels);
        if(old!=null)recycled.set(old);
    }
    int[] take(){return latest.getAndSet(null);}
    void recycle(int[] pixels){recycled.set(pixels);}
    @Override public void close(){
        if(!closed&&!failed){userClosed=true;diag.step("CLOSE");}
        closed=true;input.clear();input.offer("QUIT");
        latest.set(null);recycled.set(null);
        // If the native UI loop ever stops reading, unblock the reader anyway.
        Process p=process;
        if(p!=null)thread("Pocket web close",()->{
            try{if(!p.waitFor(2500,TimeUnit.MILLISECONDS))p.destroy();}
            catch(InterruptedException ignored){Thread.currentThread().interrupt();}
        });
    }
    private boolean stopped;
    private synchronized void stop(){
        if(stopped)return;
        stopped=true;
        closed=true;input.clear();input.offer("QUIT");
        Process p=process;
        if(p!=null)try{
            p.getOutputStream().close();
            if(!p.waitFor(2,TimeUnit.SECONDS)){p.destroy();p.waitFor(500,TimeUnit.MILLISECONDS);}
        }catch(Exception ignored){p.destroy();}
        diag.exit(p,userClosed);
        Path root=work;
        if(root==null)return;
        // Only the unique directory created above. Never follow browser-created links.
        for(int i=0;i<10&&Files.exists(root,LinkOption.NOFOLLOW_LINKS);i++){
            try{
                Thread.sleep(200);
                try(var paths=Files.walk(root)){
                    paths.sorted(Comparator.reverseOrder()).forEach(f->{try{Files.deleteIfExists(f);}catch(IOException ignored){}});
                }
            }catch(Exception ignored){}
        }
    }
}
