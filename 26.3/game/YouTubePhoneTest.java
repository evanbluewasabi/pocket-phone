package dev.pocket;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.*;
public class YouTubePhoneTest implements FabricClientGameTest {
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
 static void navigate(ClientGameTestContext c,String text){
    tap(c,44,26);
    c.getInput().typeChars(text);c.waitTicks(2);
    check(c.computeOnClient(m->Browser.searchAddress().equals(text)),"address input");
    c.getInput().pressKey(InputConstants.KEY_RETURN);c.waitTicks(3);
 }
 static void youtube(ClientGameTestContext c){
    check(Boolean.getBoolean("pocket.test.youtube")&&!Boolean.getBoolean("pocket.web.fixture"),"live opt in");
    open(c);
    BrowserEngine same=c.computeOnClient(m->engine());
    tap(c,104,190); // Mute this ephemeral tab before play.
    navigate(c,"https://www.youtube.com/watch?v=M7lc1UVf-VE");
    c.waitFor(m->same.source.startsWith("https://www.youtube.com/watch?")&&!same.loading,400);
    c.waitTicks(76);
    var portrait=c.computeOnClient(m->HandheldAssertions.bounds(Suite.owner,false));
    check(same.source.contains("M7lc1UVf-VE"),"unexpected page");
    int navs=same.navigations;
    c.takeScreenshot("youtube-ready");
    hover(c,13,108);tap(c,13,108);c.waitTicks(89);
    hover(c,55,83);hover(c,108,108);tap(c,108,108);c.waitTicks(20);
    if(!c.computeOnClient(m->Browser.landscape())){
      // The watch page also serves a compact control strip. Dismiss Settings
      // (the rightmost button in that layout), open the control-strip arrow,
      // then use the player's own fullscreen icon instead of phone Wide.
      tap(c,108,108);hover(c,98,108);tap(c,98,108);c.waitTicks(6);
      hover(c,108,108);c.takeScreenshot("youtube-fullscreen-button");tap(c,108,108);
      c.waitTicks(20);
      if(!c.computeOnClient(m->Browser.landscape())){
        // Use YouTube’s own keyboard shortcut if the service hides its icon
        // entirely. The test still requires a real player fullscreen state
        // and exits via its normal on-player fullscreen button.
        tap(c,108,108);hover(c,55,83);
        c.getInput().pressKey(InputConstants.KEY_F);c.waitTicks(20);
      }
    }
    c.waitTicks(20);c.takeScreenshot("youtube-entered");
    orientation(c,same,true);
    check((same.view&3)>=2,"manual Wide is not fullscreen");
    c.runOnClient(m->HandheldAssertions.rotated(Suite.owner,portrait));
    var anchor=c.computeOnClient(m->Suite.owner.pointOnDisplay(111,62));
    c.waitTicks(68);c.takeScreenshot("youtube-playing");
    focus(c,false);
    int before=c.computeOnClient(m->Browser.searchFrames());
    var samples=new java.util.HashSet<Integer>();
    for(int i=0;i<8;i++){samples.add(c.computeOnClient(m->Browser.searchSample()));c.waitTicks(2);}
    gameplay(c);
    for(int i=0;i<8;i++){samples.add(c.computeOnClient(m->Browser.searchSample()));c.waitTicks(2);}
    int after=c.computeOnClient(m->Browser.searchFrames());
    c.takeScreenshot("youtube-hud");
    System.out.println("Live: "+(after-before)+" frames, "+samples.size()+" unique HUD samples");
    check(after>before+5&&samples.size()>=6&&!same.failed&&!same.closed,"no live movement");
    c.runOnClient(m->{HandheldAssertions.same(Suite.owner,anchor);HandheldAssertions.rotated(Suite.owner,portrait);});
    check(c.computeOnClient(m->Browser.landscape()&&Suite.wideMode(Suite.owner)),"lost landscape");
    focus(c,true);
    hover(c,135,96);hover(c,210,115);c.takeScreenshot("youtube-exit-button");tap(c,210,115);c.waitTicks(18);
    c.takeScreenshot("youtube-after-exit");orientation(c,same,false);
    check(same.navigations==navs&&same.source.contains("M7lc1UVf-VE"),"watch page changed");
    home(c);c.waitTicks(10);
    check(same.closed,"native cleanup");
    System.out.println("PASS YouTube player fullscreen: visible watch page, same player enter/exit, 1024x576 upload, unchanged handset edges and level shape, W and mouse, no reload");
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
      youtube(c);
    }
 }
}
