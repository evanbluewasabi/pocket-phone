package dev.pocket;

import java.net.URI;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import static dev.pocket.PhoneScreen.*;
import static dev.pocket.Suite.*;

final class BrowserSearch {
    private static final int X=5,Y=37,W=114,H=147;
    private static final Identifier ID=Identifier.fromNamespaceAndPath("pocket","web/live");
    private final BrowserEngine engine;
    private final BrowserDiag diag;
    private final long opened=System.nanoTime();
    private DynamicTexture preview;
    private boolean editing,selected,pressed,muted;
    private int cursor,mx=342,my=441,zoom=15,view;
    private long turned;
    boolean landscape(){return BrowserEngine.wide(view)&&!failed();}
    boolean exitFullscreen(){
        if(!landscape())return false;
        if(active)engine.send("EXITWIDE "+view);
        return true;
    }
    // Apply native orientation only on a Minecraft tick. The handset transform,
    // texture geometry and hit tests therefore agree for every rendered frame.
    private void viewport(int next){
        if(next==view)return;
        view=next;pressed=editing=selected=false;draft="";
        mx=BrowserEngine.width(view)/2;my=BrowserEngine.height(view)/2;
        turned=System.nanoTime();
        // The final old-orientation frame can still be displayed while the
        // physical handset turns. Replace it only when a new frame arrives.
    }
    private String draft="",hint="",lastError="";
    private long hintEnd;
    boolean active=true;
    int frames,sample;
    BrowserSearch(String first){
        engine=BrowserEngine.supported()?new BrowserEngine(first):null;
        diag=engine==null?new BrowserDiag():engine.diag;
        if(engine==null)diag.fail("JAVA_SUPPORT",Boolean.getBoolean("pocket.web.disabled")?"DISABLED":"PLATFORM","-",0);
    }
    void focus(boolean enabled){
        if(active==enabled)return;
        active=enabled;pressed=false;
        if(engine!=null)engine.send(enabled?"FOCUS":"BLUR");
    }
    void close(){
        if(engine!=null)engine.close();
        if(preview!=null){mc().getTextureManager().release(ID);preview=null;}
        active=false;pressed=false;draft="";
    }
    private boolean matching(){
        return preview!=null&&preview.getPixels()!=null&&
            preview.getPixels().getWidth()==BrowserEngine.width(view)&&
            preview.getPixels().getHeight()==BrowserEngine.height(view);
    }
    boolean ready(){return matching()&&engine!=null&&!engine.failed&&!engine.closed&&engine.view==view;}
    String address(){return editing?draft:engine==null?"":engine.source;}
    private boolean failed(){
        return engine==null||engine.failed||engine.closed;
    }
    private void say(String value){hint=value;hintEnd=System.nanoTime()+2_000_000_000L;}
    void tick(){
        if(engine==null)return;
        engine.watchdog(System.nanoTime()-opened);
        viewport(failed()?0:engine.view);
        if(!lastError.equals(engine.error)){
            lastError=engine.error;if(!lastError.isEmpty())say(lastError);
        }
        if(failed()&&!engine.closed)engine.close();
    }
    private void upload(){
        if(engine.view!=view)return;
        int[] frame=engine.take();
        if(frame==null)return;
        int w=BrowserEngine.width(view),h=BrowserEngine.height(view);
        if(view!=engine.view||frame.length!=w*h){engine.recycle(frame);return;}
        if(preview!=null&&!matching()){mc().getTextureManager().release(ID);preview=null;}
        if(preview==null){
            preview=new DynamicTexture(()->"Pocket web",w,h,false);
            mc().getTextureManager().register(ID,preview);
        }
        var pixels=preview.getPixels();
        if(pixels==null)return;
        int checksum=0;
        for(int y=0,i=0;y<h;y++){
            for(int x=0;x<w;x++)pixels.setPixel(x,y,frame[i++]);
            if(y%8==0)checksum=checksum*31+frame[i-w/2];
        }
        engine.recycle(frame);preview.upload();frames++;sample=checksum;
        if(frames==1)diag.step("FRAME_UPLOAD");
    }
    private String bar(){
        if(editing){
            if(draft.isEmpty())return "Search or enter HTTPS";
            if(selected)return fit(draft);
            String prefix=draft.substring(0,cursor);
            int start=Math.max(0,prefix.length()-25);
            while(start<prefix.length()&&mc().font.width(prefix.substring(start))>101)start++;
            return fit(prefix.substring(start)+"|"+draft.substring(cursor));
        }
        String url=engine.source;
        if(url.isEmpty())return engine.fixture?"Offline test":"Google Search";
        try{return fit(URI.create(url).getHost());}catch(Exception ignored){return "Search";}
    }
    private String fit(String text){return mc().font.plainSubstrByWidth(text,108);}
    private void refresh(){
        if(!failed())try{upload();}catch(RuntimeException|LinkageError t){
            diag.failure("FRAME_UPLOAD",t);engine.failed=true;engine.close();
        }
    }
    void drawTurn(GuiGraphicsExtractor g,HandsetTurn turn){
        refresh();
        if(failed()||preview==null||preview.getPixels()==null)return;
        var im=preview.getPixels();
        turn.movie(g,ID,im.getWidth(),im.getHeight(),false);
    }
    void draw(PhoneScreen s,GuiGraphicsExtractor g,int pointerX,int pointerY){
        if(!landscape())round(g,4,4,116,214,6,NIGHT);
        refresh();
        if(failed()){
            round(g,10,59,104,127,10,PAPER);
            text(s,g,"Search #"+diag.id,62,69,.9f,INK);
            text(s,g,diag.title(),62,84,.74f,GRAY);
            text(s,g,diag.code(),62,97,.82f,RED);
            text(s,g,diag.cause(),62,109,.75f,INK);
            text(s,g,diag.detail(),62,121,.68f,GRAY);
            text(s,g,"Send this screen",62,137,.76f,BLUE);
            btn(s,g,"Close",17,157,90,BLUE);
            return;
        }
        if(landscape()){
            drawWide(s,g);return;
        }
        if(matching())g.blit(RenderPipelines.GUI_TEXTURED,ID,X,Y,0f,0f,W,H,BrowserEngine.W,BrowserEngine.H,BrowserEngine.W,BrowserEngine.H);
        else{
            text(s,g,"Search",62,93,1.2f,-1);
            text(s,g,engine.started?"Loading page...":"Starting WebView2...",62,112,.72f,0xffb0c9fa);
        }
        round(g,8,20,89,15,7,editing&&selected?0xffb2d3ff:0xffedf2fb);
        text(s,g,bar(),52,24,.75f,INK);
        round(g,99,20,17,15,7,BLUE);
        text(s,g,editing?"Go":"R",107,24,.79f,-1);
        if(engine.loading)rect(g,X,Y-1,W,1,0xff48bdff);
        String[] nav={"<",">","Home","Aa","Wide",muted?"Hear":"Mute"};
        int[] xs={12,26,44,63,82,105};
        for(int i=0;i<xs.length;i++)text(s,g,nav[i],xs[i],187,i<2?1.04f:.72f,i==4||i==5&&muted?0xff86caff:-1);
        if(engine.paused){
            round(g,11,78,102,62,7,0xeb111a2d);
            text(s,g,"Display paused",62,86,.86f,-1);
            text(s,g,"Same tab  /  "+diag.recovery,62,100,.65f,0xffbdcfea);
            btn(s,g,engine.retrying?"Retrying...":"Retry display",20,115,84,BLUE);
        }else if(System.nanoTime()<hintEnd){
            round(g,10,163,104,16,6,0xed111a2d);
            text(s,g,hint,62,168,.73f,-1);
        }
    }
    private void drawWide(PhoneScreen s,GuiGraphicsExtractor g){
        if(matching())PhoneGlass.texture(g,ID,1,0,221,124);
        else text(s,g,"Rotating...",111,58,.76f,-1);
        if(active){
            round(g,4,4,27,13,6,0xc7181d29);
            text(s,g,"< Back",17,7,.72f,-1);
            if(System.nanoTime()-turned<2_800_000_000L){
                String origin=(view&3)==1?"Wide view":bar();
                int size=Math.min(90,Math.max(38,(int)(mc().font.width(origin)*.7f)+12));
                round(g,34,4,size,13,6,0xc7181d29);
                text(s,g,origin,34+size/2,7,.7f,-1);
            }
        }
        if(engine.paused){
            round(g,60,31,102,62,7,0xeb111a2d);
            text(s,g,"Display paused",111,39,.86f,-1);
            text(s,g,"Same tab  /  "+diag.recovery,111,53,.65f,0xffbdcfea);
            btn(s,g,engine.retrying?"Retrying...":"Retry display",69,68,84,BLUE);
        }
    }
    private void edit(){
        draft=engine.source;cursor=draft.length();selected=true;editing=true;
    }
    private void submit(){
        String url=BrowserEngine.destination(draft);
        if(url==null){say("Use a public HTTPS URL");return;}
        editing=selected=false;draft="";
        engine.send("GO "+BrowserEngine.encode(url));
    }
    private void insert(String t){
        if(t.length()>2048||t.codePoints().anyMatch(Character::isISOControl))return;
        if(selected){draft="";cursor=0;selected=false;}
        if(draft.length()+t.length()>2048)return;
        draft=draft.substring(0,cursor)+t+draft.substring(cursor);cursor+=t.length();
    }
    void tap(PhoneScreen screen,double x,double y){
        if(!active)return;
        if(failed()){
            if(x>=17&&x<107&&y>=157&&y<175){screen.page=0;Suite.closeWeb();}
            return;
        }
        if(landscape()){
            if(x>=2&&x<33&&y>=2&&y<19){exitFullscreen();return;}
            if(engine.paused){
                if(x>=69&&x<153&&y>=68&&y<85)engine.resumeCapture();
                return;
            }
            press(x,y);return;
        }
        if(engine.paused){
            if(x>=20&&x<104&&y>=115&&y<132)engine.resumeCapture();
            else if(y>=184&&y<197&&x>=91){muted=!muted;engine.send("MUTE");}
            return;
        }
        if(y>=19&&y<Y){
            if(x<98)edit();else if(editing)submit();else engine.send("RELOAD");
            return;
        }
        editing=selected=false;
        if(y>=184&&y<197){
            if(x<19)engine.send("BACK");
            else if(x<34)engine.send("NEXT");
            else if(x<55)engine.send("GO "+BrowserEngine.encode(BrowserEngine.HOME));
            else if(x<72){zoom=zoom==15?19:zoom==19?11:15;engine.send("ZOOM "+zoom);say("Text "+(zoom*10)+"%");}
            else if(x<94){if(ready())engine.send("WIDE");}
            else{muted=!muted;engine.send("MUTE");}
            return;
        }
        press(x,y);
    }
    private void press(double x,double y){
        if(inside(x,y)&&ready()&&!engine.recovering){
            position(x,y);pressed=true;engine.send("DOWN "+mx+" "+my+" "+view);
        }
    }
    private boolean inside(double x,double y){
        return landscape()?PhoneGlass.contains(x,y):x>=X&&x<X+W&&y>=Y&&y<Y+H;
    }
    private void position(double x,double y){
        boolean wide=landscape();
        int w=BrowserEngine.width(view),h=BrowserEngine.height(view);
        mx=Math.clamp((int)((x-(wide?1:X))*w/(wide?220:W)),0,w-1);
        my=Math.clamp((int)((y-(wide?0:Y))*h/(wide?124:H)),0,h-1);
    }
    void move(double x,double y){
        if(!active||!ready()||engine.paused||engine.recovering||(!pressed&&!inside(x,y)))return;
        int a=mx,b=my;position(x,y);
        if(a!=mx||b!=my)engine.send("MOVE "+mx+" "+my+" "+view);
    }
    void release(double x,double y){
        if(active&&pressed&&ready()){
            pressed=false;position(x,y);engine.send("UP "+mx+" "+my+" "+view);
        }
    }
    void scroll(double d){
        if(active&&ready()&&!editing&&!engine.paused&&!engine.recovering&&d!=0)engine.send("SCROLL "+mx+" "+my+" "+Math.clamp((int)(-d*105),-550,550)+" "+view);
    }
    private int virtual(int k){
        return switch(k){
            case 256->27;case 257,335->13;case 258->9;case 259->8;case 261->46;
            case 262->39;case 263->37;case 264->40;case 265->38;
            case 266->33;case 267->34;case 268->36;case 269->35;
            default->k==32||k>=48&&k<=57||k>=65&&k<=90?k:0;
        };
    }
    boolean key(KeyEvent e){
        if(!active||failed())return false;
        int k=Keys.code(e);
        if(k==342||k==346)return false;
        if(landscape()&&(k==256||k==263&&e.hasAltDown()))return exitFullscreen();
        if(k==256){
            if(!editing)return false;
            editing=selected=false;return true;
        }
        if(engine.paused){if(k==257||k==335)engine.resumeCapture();return true;}
        if(e.hasControlDown()&&k==76){if(!landscape())edit();return true;}
        if(e.isPaste()){
            String t=mc().keyboardHandler.getClipboard().strip();
            if(editing)insert(t);
            else if(t.length()<=2048)engine.send("TEXT "+BrowserEngine.encode(t));
            return true;
        }
        if(editing){
            if(e.isSelectAll())selected=true;
            else if(e.isCopy()||e.isCut()){
                mc().keyboardHandler.setClipboard(draft);
                if(e.isCut()){draft="";cursor=0;selected=false;}
            }
            else if(k==257||k==335)submit();
            else if(k==259||k==261){
                if(selected){draft="";cursor=0;selected=false;}
                else if(k==259&&cursor>0){
                    int start=draft.offsetByCodePoints(cursor,-1);
                    draft=draft.substring(0,start)+draft.substring(cursor);cursor=start;
                }else if(k==261&&cursor<draft.length())draft=draft.substring(0,cursor)+draft.substring(draft.offsetByCodePoints(cursor,1));
            }else if(k==263||k==262||k==268||k==269){
                if(k==268)cursor=0;
                else if(k==269)cursor=draft.length();
                else if(k==263&&cursor>0)cursor=draft.offsetByCodePoints(cursor,-1);
                else if(k==262&&cursor<draft.length())cursor=draft.offsetByCodePoints(cursor,1);
                selected=false;
            }
        }else{
            if(e.hasControlDown()&&k==82)engine.send("RELOAD");
            else if(!e.hasControlDown()||k==65){
                int v=virtual(k);
                if(v!=0)engine.send("KD "+v+" "+((e.hasShiftDown()?8:0)+(e.hasControlDown()?2:0)));
            }
        }
        return true;
    }
    boolean releaseKey(KeyEvent e){
        if(!active||failed()||Keys.code(e)==342||Keys.code(e)==346||Keys.code(e)==256)return false;
        int v=virtual(Keys.code(e));
        if(v!=0&&!editing)engine.send("KU "+v+" 0");
        return true;
    }
    /** The page itself may have a focused field, so ask for text whenever the browser can take it. */
    boolean wantsText(){return active&&!failed()&&!engine.paused;}
    boolean typed(CharacterEvent e){
        if(!active||failed())return false;
        if(!engine.paused&&e.isAllowedChatCharacter()){
            String t=e.codepointAsString();
            if(editing)insert(t);else engine.send("TEXT "+BrowserEngine.encode(t));
        }
        return true;
    }
}
