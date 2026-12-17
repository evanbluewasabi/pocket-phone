package dev.pocket;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class RecoveryTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    static Object field(BrowserEngine e,String key)throws Exception{
        var f=BrowserEngine.class.getDeclaredField(key);f.setAccessible(true);return f.get(e);
    }
    static void verify(String mode)throws Exception{
        System.setProperty("pocket.web.fixture","true");
        System.setProperty("pocket.web.fixture.capture",mode);
        BrowserEngine e=new BrowserEngine(BrowserEngine.HOME);
        try{
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(23);
            int initial=0,after=0;boolean retried=false;
            Set<Integer> sample=new HashSet<>();
            Path root=null;Process p=null;
            while(System.nanoTime()<deadline&&after<21){
                check(!e.closed&&!e.failed,"premature closure "+mode);
                int[] pixels=e.take();
                if(pixels==null){
                    if(e.paused&&!retried){
                        check(mode.equals("stuck"),"unexpected pause");
                        check(e.retries==6&&e.pauses==1&&!e.retrying,"bounded retries");
                        check(e.diag.recovery.equals("0x8000FFFF"),"paused diagnosis");
                        Thread.sleep(360);
                        check(e.paused&&e.take()==null&&e.retries==6,"no uncontrolled polling");
                        e.send("FOCUS");e.resumeCapture();retried=true;
                    }
                    Thread.sleep(10);continue;
                }
                check(pixels.length==684*882,"viewport");
                if(p==null){p=(Process)field(e,"process");root=(Path)field(e,"work");}
                check(p==field(e,"process")&&p.isAlive()&&root.equals(field(e,"work")),"original process/profile intact");
                check(e.navigations==1,"unexpected reload");
                if(e.recoveries==0)initial++;
                else{
                    after++;
                    sample.add(pixels[80*684+100]);
                    if(after==3)e.send("BLUR");
                }
                e.recycle(pixels);
            }
            check(after==21&&initial>0&&sample.size()>=5,"resumed video missing");
            check(e.recoveries==1,"expected one recovery");
            if(mode.equals("glitch"))check(e.retries==1&&e.fallbacks==0&&e.pauses==0,"transient should use native");
            if(mode.equals("fallback"))check(e.retries==3&&e.fallbacks==1&&e.pauses==0,"secondary path not used");
            if(mode.equals("stuck"))check(retried&&e.pauses==1&&e.retries==6,"persistent retry");
            System.out.println("PASS "+mode+"; one process, one navigation, "+sample.size()+" distinct post-recovery samples, no reload");
        }finally{e.close();}
    }
    public static void main(String[] args)throws Exception {
        for(String s:List.of("glitch","fallback","stuck"))verify(s);
    }
}
