package dev.pocket;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.*;
public class FullscreenPhoneTest implements FabricClientGameTest {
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
 static void hover(ClientGameTestContext c,int x,int y){
   c.runOnClient(m->{
     var s=(PhoneScreen)m.gui.screen();
     var p=s.pointOnDisplay(x+.5f,y+.5f);
     check(p.x>=0&&p.y>=0&&p.x<m.getWindow().getGuiScaledWidth()&&p.y<m.getWindow().getGuiScaledHeight(),"off-display pointer");
     Browser.move(x+.5,y+.5);
   });c.waitTicks(4);
 }
 static void orientation(ClientGameTestContext c,BrowserEngine same,boolean wide){
    c.waitFor(m->Browser.searchReady()&&Browser.landscape()==wide&&Suite.wideMode(Suite.owner)==wide&&Suite.turn.settled(wide),140);
    c.waitTicks(4);
    c.runOnClient(m->{
      check(m.gui.screen() instanceof PhoneScreen&&Browser.searchInteractive(),"returned to gameplay too early");
      PhoneScreen s=(PhoneScreen)m.gui.screen();
      check(s==Suite.owner&&s.page==Suite.SEARCH&&same==engine()&&!same.failed&&!same.closed,"app/tab lost");
      if(wide){
        var held=HandheldAssertions.bounds(s,true);
        check(held.width()>held.height()*1.3f,"handset not horizontal");
        HandheldAssertions.side(m,s);
      }
      try {
         var f=Browser.class.getDeclaredField("search");f.setAccessible(true);
         var preview=BrowserSearch.class.getDeclaredField("preview");preview.setAccessible(true);
         var p=((net.minecraft.client.renderer.texture.DynamicTexture)preview.get(f.get(null))).getPixels();
         check(p.getWidth()==(wide?1024:684)&&p.getHeight()==(wide?576:882),"wrong uploaded geometry");
      }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    });
 }
 static void player(ClientGameTestContext c,BrowserEngine same,int y){
    hover(c,101,y);tap(c,101,y);
    orientation(c,same,true);
    check((same.view&3)>=2,"manual Wide is not video fullscreen");
 }
 static void watchTurn(ClientGameTestContext c, BrowserEngine same, boolean wide){
    c.waitFor(m->Browser.landscape()==wide&&Suite.turn.amount()>.08f&&Suite.turn.amount()<.95f,120);
    c.runOnClient(m->{
       check(engine()==same&&same.navigations==1,"transition changed the tab");
       check(Browser.searchInteractive(),"transition stole focus");
    });
    c.takeScreenshot(wide?"browser-turn":"browser-return");
    orientation(c,same,wide);
 }
 static void controls(ClientGameTestContext c){
    System.setProperty("pocket.web.fixture.capture","");
    open(c);
    BrowserEngine same=c.computeOnClient(m->engine());
    c.waitTicks(12);
    c.takeScreenshot("portrait-controls");
    var left=c.computeOnClient(m->HandheldAssertions.bounds(Suite.owner,false));
    player(c,same,109);
    c.runOnClient(m->HandheldAssertions.rotated(Suite.owner,left));
    c.takeScreenshot("video-landscape");
    // Swap the mocked avatar's dominant hand in this disposable world only.
    c.runOnClient(m->m.player.setMainArm(net.minecraft.world.entity.HumanoidArm.LEFT));c.waitTicks(5);
    c.runOnClient(m->{
      check(m.player.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT,"test hand did not change");
      HandheldAssertions.side(m,Suite.owner);
    });
    c.takeScreenshot("right-hand-landscape");
    hover(c,197,116);tap(c,197,116);orientation(c,same,false);
    c.takeScreenshot("right-hand-portrait");
    var right=c.computeOnClient(m->HandheldAssertions.bounds(Suite.owner,false));
    player(c,same,109);
    c.runOnClient(m->HandheldAssertions.rotated(Suite.owner,right));
    hover(c,197,116);tap(c,197,116);orientation(c,same,false);
    c.runOnClient(m->m.player.setMainArm(net.minecraft.world.entity.HumanoidArm.RIGHT));c.waitTicks(5);
    System.out.println("PASS same-size straight handset in both hands, native HTML5 fullscreen with real 1024x576 texture and precise buttons");
    c.runOnClient(m->{var s=(PhoneScreen)m.gui.screen();s.mouseClicked(at(s,100,127),false);s.mouseReleased(at(s,100,127));});watchTurn(c,same,true);
    check((same.view&3)>=2,"custom fullscreen button");
    c.getInput().pressKey(InputConstants.KEY_ESCAPE);watchTurn(c,same,false);
    tap(c,82,190);orientation(c,same,true);
    check((same.view&3)==1,"manual Wide mode");
    tap(c,17,10);orientation(c,same,false);
    check(same.navigations==1,"reloaded across orientation");
    home(c);
    System.out.println("PASS animated custom HTML5 fullscreen, Escape, manual Wide and Back preserve same tab, cursor and upright texture");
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
      player(c,same,109);
      c.takeScreenshot("fallback-landscape");
    }
    var held=c.computeOnClient(m->Suite.owner.pointOnDisplay(111,62));
    focus(c,false);
    if(kind.equals("fallback"))c.runOnClient(m->{HandheldAssertions.same(Suite.owner,held);HandheldAssertions.side(m,Suite.owner);});
    int before=c.computeOnClient(m->Browser.searchFrames());
    int sample=c.computeOnClient(m->Browser.searchSample());
    gameplay(c);
    c.waitFor(m->!Browser.searchInteractive()&&Browser.searchFrames()>before+5&&sample!=Browser.searchSample(),160);
    c.runOnClient(m->check(engine()==same&&same.navigations==1,"reloaded in gameplay"));
    if(kind.equals("fallback")){
      check(c.computeOnClient(m->Browser.landscape()&&Suite.wideMode(Suite.owner)),"HUD lost landscape");
      c.takeScreenshot("fallback-hud");
      // Simulate a viewport event arriving after Alt. Only inject trusted test
      // commands to the helper; the Minecraft UI remains blurred the whole time.
      c.runOnClient(m->{same.send("FOCUS");same.send("EXITWIDE "+same.view);});
      c.waitFor(m->!Browser.landscape()&&Suite.turn.amount()>.08f&&Suite.turn.amount()<.95f,80);
      c.takeScreenshot("web-hud-turn-back");
      c.waitFor(m->!Browser.landscape()&&Suite.turn.settled(false)&&Browser.searchReady(),80);
      c.takeScreenshot("web-hud-portrait");
      c.runOnClient(m->same.send("WIDE"));
      c.waitFor(m->Browser.landscape()&&Suite.turn.amount()>.08f&&Suite.turn.amount()<.95f,80);
      c.takeScreenshot("web-hud-turn-out");
      c.waitFor(m->Browser.landscape()&&Suite.turn.settled(true)&&Browser.searchReady(),100);
      c.runOnClient(m->{
        check(!Browser.searchInteractive()&&m.gui.screen()==null,"test stole actual game focus");
        same.send("BLUR");
        HandheldAssertions.same(Suite.owner,held);HandheldAssertions.side(m,Suite.owner);
      });
      System.out.println("PASS Search remains in the same held corner in both focus modes; HUD turns preserve playback and tab");
    }
    focus(c,true);
    if(kind.equals("fallback")){
      tap(c,17,10);orientation(c,same,false);
    }
    home(c);c.waitTicks(4);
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
    c.waitTicks(25);
    var pre=new java.util.HashSet<Integer>();
    for(int i=0;i<7;i++){pre.add(c.computeOnClient(m->Browser.searchSample()));c.waitTicks(1);}
    if(pre.size()<4)tap(c,62,111);
    int navs=same.navigations;
    player(c,same,130);
    c.takeScreenshot("live-landscape");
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
    check(c.computeOnClient(m->Browser.landscape()&&Suite.wideMode(Suite.owner)),"lost wide UI");
    focus(c,true);tap(c,17,10);orientation(c,same,false);
    check(same.navigations==navs,"live page reloaded");
    c.takeScreenshot("live-restored");home(c);c.waitTicks(10);
    check(same.closed,"native cleanup");
    System.out.println("PASS live MP4 in same tab while playing and closing");
 }
 public void runTest(ClientGameTestContext c){
    try(var world=c.worldBuilder().create()){
      world.getConnection().waitForChunksDownload();c.waitForScreen(null);
      world.getServer().runCommand("item replace entity StudioTest armor.chest with minecraft:diamond_chestplate");
      world.getServer().runCommand("effect give StudioTest minecraft:absorption 60 4 true");
      world.getServer().runCommand("experience set StudioTest 12 levels");
      c.waitFor(m->m.player.getArmorValue()>0&&m.player.getAbsorptionAmount()>=20&&m.player.experienceLevel==12,80);
     c.runOnClient(m->m.gui.hud.getChat().clearMessages(false));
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
          controls(c);recovery(c,"glitch");recovery(c,"fallback");recovery(c,"stuck");
      }
      if(Boolean.getBoolean("pocket.test.live"))live(c);
    }
 }
}
