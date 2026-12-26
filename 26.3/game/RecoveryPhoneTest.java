package dev.pocket;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.*;
public class RecoveryPhoneTest implements FabricClientGameTest {
 static MouseButtonEvent at(PhoneScreen s,int x,int y){
   var p=s.pointOnDisplay(x+.5f,y+.5f);
   return new MouseButtonEvent(p.x,p.y,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
 }
 static void tap(ClientGameTestContext c,int x,int y){
   c.runOnClient(m->{Active.on(m);var s=(PhoneScreen)m.gui.screen();s.mouseClicked(at(s,x,y),false);s.mouseReleased(at(s,x,y));});c.waitTicks(4);
 }
 static void swipe(ClientGameTestContext c,int from,int to,int y){
   c.runOnClient(m->{
     Active.on(m);var s=(PhoneScreen)m.gui.screen();
     s.mouseClicked(at(s,from,y),false);s.mouseDragged(at(s,to,y),to-from,0);s.mouseReleased(at(s,to,y));
   });c.waitTicks(4);
 }
 static void home(ClientGameTestContext c){
   c.runOnClient(m->{var s=(PhoneScreen)m.gui.screen();s.mouseClicked(at(s,62,211),false);s.mouseDragged(at(s,62,158),0,-53);s.mouseReleased(at(s,62,158));});
   c.waitFor(m->((PhoneScreen)m.gui.screen()).page==0,150);c.waitTicks(4);
 }
 static void focus(ClientGameTestContext c,boolean interactive){
   var s=c.computeOnClient(m->(PhoneScreen)(m.gui.screen()==null?Suite.owner:m.gui.screen()));
   int last=c.computeOnClient(m->s.page);
   c.getInput().pressKey(InputConstants.KEY_LALT);
   c.waitFor(m->m.gui.screen()==(interactive?s:null)&&PocketClient.raised()&&Suite.visible(s),100);
   c.waitTicks(4);
   c.runOnClient(m->{
     if(s.page!=last||Suite.owner!=s||Suite.interactive(s)!=interactive)throw new AssertionError("focus lost app "+last);
     if(Suite.web(last)&&(!Suite.webOpen||Suite.webFocused!=interactive))throw new AssertionError("web focus");
     if(m.mouseHandler.isMouseGrabbed()==interactive)throw new AssertionError("mouse focus");
   });
 }
 static void gameplay(ClientGameTestContext c){
   var in=c.getInput();
   var pos=c.computeOnClient(m->m.player.position());
   float yaw=c.computeOnClient(m->m.player.getYRot());
   in.holdKeyFor(InputConstants.KEY_W,10);in.moveCursor(12,0);c.waitTicks(2);in.moveCursor(38,4);c.waitTicks(4);
   c.runOnClient(m->{
     if(m.player.position().distanceTo(pos)<.25)throw new AssertionError("movement blocked");
     if(m.player.getYRot()==yaw)throw new AssertionError("look blocked");
     if(m.gui.screen()!=null||!PocketClient.raised()||Suite.webFocused)throw new AssertionError("unexpected focus");
   });
 }
 static BrowserEngine engine(){
   try{
     var f=Browser.class.getDeclaredField("search");f.setAccessible(true);Object tab=f.get(null);
     var engine=BrowserSearch.class.getDeclaredField("engine");engine.setAccessible(true);
     return (BrowserEngine)engine.get(tab);
   }catch(ReflectiveOperationException e){throw new AssertionError(e);}
 }
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 static void open(ClientGameTestContext c){
   tap(c,62,132);
   c.waitFor(m->Suite.owner!=null&&Suite.owner.page==Suite.SEARCH&&Suite.webFocused,100);
   c.waitFor(m->Browser.searchReady()&&Browser.searchFrames()>3,450);
 }
 static void recovery(ClientGameTestContext c,String kind){
    System.setProperty("pocket.web.fixture.capture",kind);
    open(c);
    BrowserEngine same=c.computeOnClient(m->engine());
    c.waitFor(m->same.retries>0,280);
    if(kind.equals("stuck")){
      c.waitFor(m->same.paused,320);
      c.waitTicks(3);
      int shown=c.computeOnClient(m->Browser.searchSample());
      c.waitTicks(5);
      check(shown==c.computeOnClient(m->Browser.searchSample()),"last frame missing");
      c.takeScreenshot("paused");
      tap(c,61,123);
    }
    c.waitFor(m->same.recoveries==1&&!same.paused,260);
    c.waitTicks(3);
    c.runOnClient(m->{
      check(engine()==same&&same.navigations==1,"unexpected reload");
      if(kind.equals("fallback"))check(same.fallbacks==1,"no fallback delivered");
      if(kind.equals("glitch"))check(same.retries==1&&same.fallbacks==0,"expected native recovery");
    });
    if(kind.equals("fallback")){
      tap(c,45,125);c.getInput().typeChars("test");c.waitTicks(8);
      c.takeScreenshot("fallback");
    }
    focus(c,false);
    int before=c.computeOnClient(m->Browser.searchFrames());
    int sample=c.computeOnClient(m->Browser.searchSample());
    gameplay(c);
    c.waitFor(m->!Browser.searchInteractive()&&Browser.searchFrames()>before+5&&sample!=Browser.searchSample(),160);
    c.runOnClient(m->check(engine()==same&&same.navigations==1,"reloaded in gameplay"));
    focus(c,true);home(c);c.waitTicks(4);
    check(same.closed&&!same.failed,"session exit");
    System.out.println("PASS "+kind+" in game; one tab and navigation; resumed HUD motion, W and mouse look");
 }
 static void navigate(ClientGameTestContext c,String text){
    tap(c,44,26);
    c.getInput().typeChars(text);c.waitTicks(2);
    check(c.computeOnClient(m->Browser.searchAddress().equals(text)),"address input");
    c.getInput().pressKey(InputConstants.KEY_RETURN);c.waitTicks(3);
 }
 static void live(ClientGameTestContext c){
    System.clearProperty("pocket.web.fixture.capture");System.clearProperty("pocket.web.fixture");
    open(c);
    BrowserEngine same=c.computeOnClient(m->engine());
    c.waitTicks(60);
    check(same.source.startsWith("https://www.google.com/"),"Google not loaded");
    check(same.recoveries>=same.pauses&&!same.paused,"page stalled");
    System.out.println("PASS Google home in live engine");
    navigate(c,"https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4");
    c.waitFor(m->same.source.contains("/flower.mp4"),340);
    c.waitTicks(50);
    var pre=new java.util.HashSet<Integer>();
    for(int i=0;i<7;i++){pre.add(c.computeOnClient(m->Browser.searchSample()));c.waitTicks(1);}
    if(pre.size()<4)tap(c,62,111);
    c.waitTicks(4);c.takeScreenshot("live-start");
    focus(c,false);
    int before=c.computeOnClient(m->Browser.searchFrames());
    var samples=new java.util.HashSet<Integer>();
    for(int i=0;i<6;i++){samples.add(c.computeOnClient(m->Browser.searchSample()));c.waitTicks(2);}
    gameplay(c);c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);c.getInput().scroll(-1);c.waitTicks(1);
    for(int i=0;i<8;i++){samples.add(c.computeOnClient(m->Browser.searchSample()));c.waitTicks(2);}
    c.takeScreenshot("live-gameplay");
    int after=c.computeOnClient(m->Browser.searchFrames());
    System.out.println("Live: "+(after-before)+" new frames, "+samples.size()+" unique samples; "+same.retries+" retries, "+same.recoveries+" recoveries, "+same.pauses+" pauses");
    check(after>before+5&&samples.size()>=9&&!same.failed&&!same.closed,"MP4 motion");
    c.runOnClient(m->check(!Browser.searchInteractive()&&engine()==same&&same.source.contains("flower.mp4"),"lost tab"));
    focus(c,true);home(c);c.waitTicks(10);
    check(same.closed,"native cleanup");
    System.out.println("PASS live MP4 in same tab while playing and closing");
 }
 public void runTest(ClientGameTestContext c){
    try(var world=c.worldBuilder().create()){
      world.getConnection().waitForChunksDownload();c.waitForScreen(null);
      c.waitTicks(6);
      var in=c.getInput();in.resizeWindow(1280,800);c.waitTicks(5);in.pressKey(InputConstants.KEY_J);
      c.waitFor(m->PocketClient.raised(),100);c.waitTicks(12);
      in.pressKey(InputConstants.KEY_LALT);c.waitForScreen(PhoneScreen.class);c.waitTicks(10);
     c.runOnClient(m->{
       Active.on(m);var s=(PhoneScreen)m.gui.screen();
       s.mouseClicked(at(s,62,209),false);s.mouseDragged(at(s,62,110),0,-99);s.mouseReleased(at(s,62,110));
     });
     c.waitFor(m->!GlassHome.locked,60);c.waitTicks(2);
      c.runOnClient(m->{Active.on(m);m.gui.hud.getChat().clearMessages(false);});
      check(Boolean.getBoolean("pocket.web.fixture"),"offline mode required for injected tests");
      if(!Boolean.getBoolean("pocket.test.liveOnly")){
          recovery(c,"glitch");recovery(c,"fallback");recovery(c,"stuck");
      }
      if(Boolean.getBoolean("pocket.test.live"))live(c);
    }
 }
}
