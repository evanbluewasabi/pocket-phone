package dev.pocket;

import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
import java.util.HashSet;

/** Disposable WebView2 only. Explicit opt-in to the public YouTube player.
 * No credential use, CAPTCHA handling, cookie manipulation or ad interaction. */
public class YouTubeEngineTest {
    static final String CLIP="https://www.youtube.com/watch?v=M7lc1UVf-VE";
    static BrowserEngine e;
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void ptr(String op,int x,int y){e.send(op+" "+x+" "+y+" "+e.view);}
    static void hover(int x,int y)throws Exception{ptr("MOVE",x,y);Thread.sleep(450);}
    static void tap(int x,int y)throws Exception{
        hover(x,y);ptr("DOWN",x,y);Thread.sleep(72);ptr("UP",x,y);
    }
    static void snap(String name,int samples)throws Exception{
        long end=System.nanoTime()+20_000_000_000L;
        var motion=new HashSet<Integer>();
        while(System.nanoTime()<end){
            check(!e.closed&&!e.failed,"engine failed");
            int view=e.view,w=BrowserEngine.width(view),h=BrowserEngine.height(view);
            int[] p=e.take();
            if(p==null){Thread.sleep(10);continue;}
            if(p.length!=w*h||view!=e.view){e.recycle(p);continue;}
            int checksum=1;
            for(int y=h/3;y<2*h/3;y+=9)for(int x=w/4;x<3*w/4;x+=13)checksum=31*checksum+p[y*w+x];
            motion.add(checksum);
            if(--samples==0){
                var b=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
                b.setRGB(0,0,w,h,p,0,w);
                if(Boolean.getBoolean("pocket.test.snapshots"))ImageIO.write(b,"png",new File("yt-test/"+name+".png"));
                System.out.println("STATE "+name+" view="+(view&3)+" geometry="+w+"x"+h+" uniqueCenter="+motion.size());
                e.recycle(p);return;
            }
            e.recycle(p);
        }
        throw new AssertionError("frame timeout");
    }
    public static void main(String[] args)throws Exception{
        if(args.length==0||!args[0].equals("live"))throw new AssertionError("choose live");
        try(var tab=new BrowserEngine(CLIP)){
            e=tab;e.send("MUTE");snap("starting",18);Thread.sleep(3400);
            hover(413,307);snap("baseline",9);
            tap(48,425);Thread.sleep(3400);
            hover(280,292);hover(556,427);snap("play",2);
            tap(559,427);snap("expanded",5);
            hover(618,427);snap("full-control",2);tap(618,427);Thread.sleep(1750);
            snap("after-full",10);
            check((e.view&3)>=2,"player failed to enter");
            int navs=e.navigations;
            hover(655,455);hover(973,535);snap("exit-control",2);
            tap(973,535);Thread.sleep(1200);snap("after-exit",8);
            check((e.view&3)==0&&e.navigations==navs,"player exit did not restore same page");
            System.out.println("PASS native YouTube controls and same watch page");
        }
    }
}
