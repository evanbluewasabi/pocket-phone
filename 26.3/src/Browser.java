package dev.pocket;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import static dev.pocket.PhoneScreen.*;
import static dev.pocket.Suite.*;

/** Video launcher. MCEF renders only BrowserVideos.LOCAL, never a live origin. */
final class Browser {
    private Browser(){}
    static final String MOD_PAGE="https://modrinth.com/mod/mcef-modern/version/NfheQM6w";
    private static final int X=5,Y=21,W=114,H=151,SCALE=6;
    private enum Mode { CLOSED,MISSING,CONSENT,STARTING,READY,CONFIRM,INVALID,FAILED }
    private static Mode mode=Mode.CLOSED;
    private static Bridge bridge;
    private static View surface;
    private static BrowserVideos.Destination selected;
    private static boolean copied,accepted;
    private static int focus=-1;
    private static long created;
    private static PhoneScreen down;
    private static double downX,downY;
    private static Mode downMode;

    private static BrowserSearch search;
    private static String nextSearch;
    static void openSearch(){
        String first=nextSearch==null?BrowserEngine.HOME:nextSearch;
        nextSearch=null;
        close();
        search=new BrowserSearch(first);
    }
    static void drawTurn(GuiGraphicsExtractor g,HandsetTurn turn){
        if(search!=null)search.drawTurn(g,turn);
    }
    static boolean landscape(){return search!=null&&search.landscape();}
    static boolean exitFullscreen(){return search!=null&&search.exitFullscreen();}
    static boolean searchReady(){return search!=null&&search.ready();}
    static boolean searchInteractive(){return search!=null&&search.active;}
    static int searchFrames(){return search==null?0:search.frames;}
    static int searchSample(){return search==null?0:search.sample;}
    static String searchAddress(){return search==null?"":search.address();}
    static void focus(boolean flag){
        if(!flag)down=null;
        if(search!=null)search.focus(flag);
    }
    static boolean missing(){
        if(Boolean.getBoolean("pocket.web.disabled"))return true;
        try{
            return !FabricLoader.getInstance().isModLoaded("mcef-modern");
        }catch(RuntimeException|LinkageError unavailable){return true;}
    }

    static void open(){
        close();
        copied=false;
        if(missing()){mode=Mode.MISSING;return;}
        if(!accepted){mode=Mode.CONSENT;return;}
        start();
    }
    private static void start(){
        accepted=true;
        try{
            bridge=new Bridge();
            mode=Mode.STARTING;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError error){failed();}
    }
    static void tick(){
        if(search!=null){search.tick();return;}

        if(mode!=Mode.STARTING||bridge==null)return;
        try{
            if(!bridge.future.isDone())return; // Never join an unfinished native download on the game thread.
            if(bridge.browser==null){
                bridge.create();
                created=System.nanoTime();
            }else if(System.nanoTime()-created>20_000_000_000L)failed();
        }catch(ReflectiveOperationException|RuntimeException|LinkageError error){failed();}
    }

    static void close(){
        if(search!=null){search.close();search=null;}

        Browser.selected=null;
        down=null;
        focus=-1;
        mode=Mode.CLOSED;
        if(surface!=null){
            try{mc().getTextureManager().release(View.ID);}
            catch(RuntimeException|LinkageError ignored){}
            surface=null;
        }
        if(bridge!=null){
            bridge.close();
            bridge=null;
        }
    }
    private static void failed(){
        close();
        mode=Mode.FAILED;
    }

    // Reflect only the published MCEF Modern 0.3.3 interfaces. Fabric remaps
    // Minecraft classes, while these external method names are stable.
    static final class Bridge {
        static final String API="net.dimaskama.mcef.api.";
        final Class<?> api=Class.forName(API+"MCEFApi");
        final Class<?> init=Class.forName(API+"MCEFApi$Initialization");
        final Class<?> web=Class.forName(API+"MCEFBrowser");
        final Method create=api.getMethod("createBrowser",String.class,boolean.class);
        final Method resize=web.getMethod("resize",int.class,int.class);
        final Method mouse=web.getMethod("onMouseMoved",int.class,int.class);
        final Method texture=web.getMethod("getTexture");
        final Method view=web.getMethod("getTextureView");
        final Method dispose=web.getMethod("close");
        final Object startup;
        final CompletableFuture<?> future;
        Object browser;
        int lastX=Integer.MIN_VALUE,lastY;
        Bridge() throws ReflectiveOperationException{
            startup=api.getMethod("initialize").invoke(null);
            future=(CompletableFuture<?>)init.getMethod("getFuture").invoke(startup);
        }
        String progress(){
            try{
                String stage=String.valueOf(init.getMethod("getStage").invoke(startup));
                float percent=((Number)init.getMethod("getPercentage").invoke(startup)).floatValue();
                return switch(stage){
                    case "DOWNLOADING" -> "Downloading"+(percent>=0?" "+Math.round(percent)+"%":"");
                    case "EXTRACTING","INSTALL" -> "Installing Chromium";
                    case "DONE" -> "Drawing video page";
                    default -> "Starting Chromium";
                };
            }catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){return "Starting MCEF";}
        }
        void create() throws ReflectiveOperationException{
            if(!future.isDone()||browser!=null)return;
            browser=create.invoke(future.join(),BrowserVideos.LOCAL,false);
            resize.invoke(browser,W*SCALE,H*SCALE);
        }
        void move(int x,int y) throws ReflectiveOperationException{
            if(x==lastX&&y==lastY)return;
            mouse.invoke(browser,x,y);
            lastX=x;lastY=y;
        }
        void close(){
            Object old=browser;
            browser=null;
            if(old!=null)try{dispose.invoke(old);}
                catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){}
        }
    }

    /** Borrow MCEF's GPU objects; only the MCEF owner may close the texture and view. */
    private static final class View extends AbstractTexture {
        static final Identifier ID=Identifier.fromNamespaceAndPath("pocket","web/video_panel");
        View(){sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);}
        void borrow(GpuTexture pixels,GpuTextureView v){texture=pixels;textureView=v;}
        @Override public void close(){texture=null;textureView=null;}
    }

    private static boolean render(GuiGraphicsExtractor g){
        if(bridge==null||bridge.browser==null)return false;
        try{
            GpuTexture pixels=(GpuTexture)bridge.texture.invoke(bridge.browser);
            GpuTextureView v=(GpuTextureView)bridge.view.invoke(bridge.browser);
            if(pixels==null||v==null||pixels.getWidth(0)!=W*SCALE||pixels.getHeight(0)!=H*SCALE)return false;
            if(surface==null){
                surface=new View();
                surface.borrow(pixels,v);
                mc().getTextureManager().register(View.ID,surface);
            }else surface.borrow(pixels,v);
            g.blit(RenderPipelines.GUI_TEXTURED,View.ID,X,Y,0f,0f,W,H,W*SCALE,H*SCALE,W*SCALE,H*SCALE);
            return true;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError error){failed();return false;}
    }

    static void draw(PhoneScreen s,GuiGraphicsExtractor g,int x,int y){
        if(search!=null){search.draw(s,g,x,y);return;}

        round(g,4,4,116,214,6,NIGHT);
        if((mode==Mode.STARTING||mode==Mode.READY)&&render(g)){
            mode=Mode.READY;
            if(focus>=0&&focus<3){
                int top=Y+(int)(H*(.23+focus*.24));
                round(g,6,top+6,2,19,1,-1);
            }
            btn(s,g,"Paste video link",12,175,100,focus==3?BLUE:0xff314562);
            text(s,g,"Ctrl + V  /  Direct links only",62,195,.58f,0xffb4c6dd);
            return;
        }
        if(mode==Mode.CLOSED)return;
        dot(g,62,40,13,BLUE);
        for(int a=0;a<8;a++)rect(g,58+a,34+a/2,1,12-a,-1);
        round(g,10,62,104,128,10,PAPER);
        switch(mode){
            case MISSING -> {
                title(s,g,"MCEF required");
                line(s,g,"Install MCEF Modern",90);
                line(s,g,"for Fabric 26.3,",101);
                line(s,g,"then restart Minecraft.",112);
                actions(s,g,copied?"Link copied":"Copy Modrinth link","Cancel");
            }
            case CONSENT -> {
                title(s,g,"Video hub");
                line(s,g,"MCEF may download",90);
                line(s,g,"Chromium on first use.",100);
                line(s,g,BrowserEngine.supported()?"Videos open in Search":"Videos play in your",115);
                line(s,g,BrowserEngine.supported()?"with WebView2.":"default browser.",125);
                actions(s,g,"Start MCEF","Cancel");
            }
            case STARTING,READY -> {
                title(s,g,"MCEF Modern");
                line(s,g,bridge.progress(),95);
                line(s,g,"First use can take",112);
                line(s,g,"a few minutes.",122);
                btn(s,g,"Close",19,156,86,GRAY);
            }
            case FAILED -> {
                title(s,g,"MCEF error");
                line(s,g,"Check MCEF Modern",90);
                line(s,g,"for Fabric 26.3,",100);
                line(s,g,"your connection and",110);
                line(s,g,"restart Minecraft.",120);
                actions(s,g,copied?"Link copied":"Copy Modrinth link","Cancel");
            }
            case INVALID -> {
                title(s,g,"Check the link");
                line(s,g,"Use a direct HTTPS",90);
                line(s,g,"YouTube video, Reels",100);
                line(s,g,"or TikTok video URL.",110);
                line(s,g,"No redirect links.",123);
                actions(s,g,"Paste again","Back");
            }
            case CONFIRM -> {
                title(s,g,selected.service.label);
                line(s,g,BrowserEngine.supported()?"Open inside the phone":"Play outside Minecraft",92);
                line(s,g,BrowserEngine.supported()?"using WebView2?":"in your default browser?",103);
                text(s,g,selected.service.host,62,119,.74f,BLUE);
                actions(s,g,BrowserEngine.supported()?"Open in Search":"Open browser","Cancel");
            }
            default -> {}
        }
    }
    private static void title(PhoneScreen s,GuiGraphicsExtractor g,String value){
        text(s,g,value,62,73,1.02f,INK);
    }
    private static void line(PhoneScreen s,GuiGraphicsExtractor g,String value,int y){
        text(s,g,value,62,y,.72f,GRAY);
    }
    private static void actions(PhoneScreen s,GuiGraphicsExtractor g,String primary,String cancel){
        btn(s,g,primary,15,137,94,BLUE);
        text(s,g,cancel,62,166,.8f,INK);
    }

    static void tap(PhoneScreen s,double x,double y){
        if(search!=null){search.tap(s,x,y);return;}

        down=s;downX=x;downY=y;downMode=mode;
    }
    static void drag(double x,double y){
        if(search!=null){search.move(x,y);return;}

        if(Math.abs(x-downX)>5||Math.abs(y-downY)>5)down=null;
        move(x,y);
    }
    static void release(double x,double y){
        if(search!=null){search.release(x,y);return;}

        PhoneScreen s=down;
        down=null;
        if(s==null||mode!=downMode||Math.abs(x-downX)>5||Math.abs(y-downY)>5)return;
        x=downX;y=downY;
        if(mode==Mode.READY){
            if(x>=12&&x<112&&y>=175&&y<192){paste();return;}
            BrowserVideos.Service service=BrowserVideos.serviceAt((x-X)/W,(y-Y)/H);
            if(service!=null)prompt(service.feed());
            return;
        }
        if(x<15||x>=109)return;
        if(mode==Mode.STARTING){
            if(y>=156&&y<173)exit(s);
            return;
        }
        if(y>=158&&y<183){
            if(mode==Mode.CONFIRM||mode==Mode.INVALID)cancel();
            else exit(s);
            return;
        }
        if(y<137||y>=154)return;
        switch(mode){
            case MISSING,FAILED -> {mc().keyboardHandler.setClipboard(MOD_PAGE);copied=true;}
            case CONSENT -> start();
            case INVALID -> paste();
            case CONFIRM -> {
                BrowserVideos.Destination target=selected;
                cancel();
                if(target!=null&&BrowserEngine.supported()){
                    nextSearch=target.uri.toASCIIString();
                    Suite.openWeb(s,true);
                }else if(target!=null)com.mojang.blaze3d.Blaze3D.openUri(target.uri);
            }
            default -> {}
        }
    }
    private static void paste(){
        prompt(BrowserVideos.parse(mc().keyboardHandler.getClipboard()));
    }
    private static void prompt(BrowserVideos.Destination d){
        selected=d;
        mode=d==null?Mode.INVALID:Mode.CONFIRM;
    }
    private static void cancel(){selected=null;mode=Mode.READY;}
    private static void exit(PhoneScreen s){close();s.page=0;}
    static void move(double x,double y){
        if(search!=null){search.move(x,y);return;}

        if(mode!=Mode.READY||bridge==null||bridge.browser==null)return;
        try{bridge.move((int)((x-X)*SCALE),(int)((y-Y)*SCALE));}
        catch(ReflectiveOperationException|RuntimeException|LinkageError error){failed();}
    }
    static void scroll(double amount){
        if(search!=null){search.scroll(amount);return;}

        if(mode==Mode.READY&&amount!=0)focus=Math.floorMod(focus<0?0:focus+(amount>0?-1:1),4);
    }
    static boolean key(KeyEvent e){
        if(search!=null){return search.key(e);}

        int k=Keys.code(e);
        if((mode==Mode.CONFIRM||mode==Mode.INVALID)&&k==256){cancel();return true;}
        if(mode!=Mode.READY)return false;
        if(e.isPaste()){paste();return true;}
        if(k==264||k==265||k==258){scroll(k==265||k==258&&e.hasShiftDown()?1:-1);return true;}
        if((k==257||k==335)&&focus>=0){
            if(focus==3)paste();else prompt(BrowserVideos.Service.values()[focus].feed());
            return true;
        }
        return false;
    }
    static boolean releaseKey(KeyEvent e){
        if(search!=null){return search.releaseKey(e);}

        int k=Keys.code(e);
        return mode!=Mode.CLOSED&&(k==264||k==265||k==258||k==257||k==335||e.isPaste());
    }
    static boolean wantsText(){return search!=null&&search.wantsText();}
    static boolean typed(CharacterEvent e){
        if(search!=null){return search.typed(e);}
return false;} // This is deliberately not a general-purpose address bar.
}
