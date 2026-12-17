package dev.pocket;

import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
import java.util.HashSet;

public final class FullscreenEngineTest {
    static BrowserEngine e;
    static void check(boolean good,String text){if(!good)throw new AssertionError(text);}
    static void pointer(String action,int x,int y){
        e.send(action+" "+x+" "+y+" "+e.view);
    }
    static void tap(int x,int y)throws Exception{
        pointer("MOVE",x,y);Thread.sleep(80);
        pointer("DOWN",x,y);Thread.sleep(50);pointer("UP",x,y);
    }
    static void frames(int mode,int count,String name)throws Exception{
        var set=new HashSet<Integer>();
        long end=System.nanoTime()+10_000_000_000L;
        while(System.nanoTime()<end){
            check(!e.failed&&!e.closed,"unexpected closure");
            if((e.view&3)!=mode){Thread.sleep(12);continue;}
            int[] pixels=e.take();
            if(pixels==null){Thread.sleep(12);continue;}
            int w=BrowserEngine.width(e.view),h=BrowserEngine.height(e.view);
            check(pixels.length==w*h,"geometry");
            set.add(pixels[w*(h/4)+w/3]);
            if(--count==0){
                if(Boolean.getBoolean("pocket.test.snapshots")){
                    var b=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
                    b.setRGB(0,0,w,h,pixels,0,w);
                    ImageIO.write(b,"png",new File("full-test/"+name+".png"));
                }
                if(mode>=2&&name.equals("playing"))check(set.size()>5,"no moving video");
                System.out.println("PASS "+name+" mode="+mode+" "+w+"x"+h+" distinct="+set.size());
                e.recycle(pixels);return;
            }
            e.recycle(pixels);
        }
        throw new AssertionError("Expected "+name+" mode="+mode+" actual="+(e.view&3));
    }
    public static void main(String[] args)throws Exception{
        boolean live=args.length==1&&args[0].equals("live");
        if(!live)System.setProperty("pocket.web.fixture","true");
        try(var tab=new BrowserEngine(live?"https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4":BrowserEngine.HOME)){
            e=tab;
            if(live){
                frames(0,19,"mdn");
                pointer("MOVE",576,560);frames(0,7,"mdn-hover");tap(576,560);
                frames(3,8,"mdn-full");
                e.send("EXITWIDE "+e.view);
                frames(0,5,"mdn-back");
                return;
            }
            frames(0,15,"portrait");
            pointer("MOVE",611,410);frames(0,7,"hover");tap(575,435);
            frames(3,10,"video-fit");
            e.send("BLUR");frames(3,18,"playing");
            e.send("FOCUS");
            pointer("MOVE",916,542);Thread.sleep(300);tap(916,540);
            frames(0,10,"restored");
            tap(571,545);frames(3,5,"custom");
            e.send("EXITWIDE "+e.view);frames(0,6,"back");
            e.send("WIDE");frames(1,10,"manual");
            e.send("EXITWIDE "+e.view);frames(0,5,"manual-exit");
            check(e.navigations==1,"reload");
        }
    }
}
