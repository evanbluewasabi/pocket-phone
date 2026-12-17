package dev.pocket;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** java -cp "...classes;browser" dev.pocket.BrowserEngineTest [fixture]
 * The optional Windows fixture uses a synthetic local canvas captured by
 * HTML video. No websites, OAuth, real Microsoft profile or game required.
 */
public final class BrowserEngineTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    static Object get(BrowserEngine e,String name) throws Exception {
        var f=BrowserEngine.class.getDeclaredField(name);f.setAccessible(true);return f.get(e);
    }
    static void testFixture() throws Exception{
        System.setProperty("pocket.web.fixture","true");
        check(BrowserEngine.supported(),"Windows x64 WebView2 required");
        var e=new BrowserEngine(BrowserEngine.HOME);
        Path dir=null;Process p=null;
        try{
            long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
            boolean blurred=false;
            int frames=0;
            Set<Integer> motion=new HashSet<>();
            while(System.nanoTime()<limit&&frames<60&&!e.failed&&!e.closed){
                int[] pixels=e.take();
                if(pixels==null){Thread.sleep(12);continue;}
                check(pixels.length==684*882,"dimensions");
                if(frames==0){
                    dir=(Path)get(e,"work");p=(Process)get(e,"process");
                    check(p.isAlive()&&Files.isDirectory(dir),"private process started");
                }
                if(frames==5){e.send("BLUR");blurred=true;}
                if(blurred)motion.add(pixels[80*684+320]);
                e.recycle(pixels);frames++;
            }
            check(e.started&&e.source.isEmpty(),"offline only");
            check(frames==60&&motion.size()>4,"video changing during gameplay");
            System.out.println("PASS "+frames+" video frames; "+motion.size()+" distinct center samples after input blur");
        }finally{e.close();}
        check(p!=null&&p.waitFor(6,TimeUnit.SECONDS),"helper exit");
        for(int i=0;dir!=null&&Files.exists(dir)&&i<60;i++)Thread.sleep(100);
        check(dir!=null&&!Files.exists(dir),"session profile removed");
        System.out.println("PASS helper process exit and temporary profile cleanup");
    }
    public static void main(String[] args) throws Exception {
        check((BrowserEngine.HOME+"search?q=rain+%26+sun").equals(BrowserEngine.destination("rain & sun")),"Google encoding");
        check("https://example.com/video".equals(BrowserEngine.destination("example.com/video")),"HTTPS default");
        check("https://www.youtube.com/watch?v=abcdefghijk".equals(BrowserEngine.destination("https://www.youtube.com/watch?v=abcdefghijk")),"video");
        for(String invalid:new String[]{"","about:blank","file:///a","data:text/plain,abc","javascript:alert(0)",
            "//example.org","https://localhost/","http://example.com","https://x.local/","https://192.168.0.1",
            "https://127.0.0.1","https://[::1]","https://fixture@example.org","https://example.com:444",
            "https://example.com\\file","https://example.com/\nQUIT","chrome://settings","edge://settings","x".repeat(2050)})
            check(BrowserEngine.destination(invalid)==null,"Unexpected destination "+invalid);
        System.out.println("PASS public HTTPS address rules and Google search encoding");
        if(args.length==1&&args[0].equals("fixture"))testFixture();
    }
}