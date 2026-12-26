package dev.pocket;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.*;
public class PhoneTest implements FabricClientGameTest {
 static MouseButtonEvent at(PhoneScreen s,int x,int y){
   var p=s.pointOnDisplay(x+.5f,y+.5f);
   return new MouseButtonEvent(p.x,p.y,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
 }
 static void tap(ClientGameTestContext c,int x,int y){
   c.runOnClient(m->{Active.on(m);var s=(PhoneScreen)m.gui.screen();s.mouseClicked(at(s,x,y),false);s.mouseReleased(at(s,x,y));});c.waitTicks(4);
 }
 static void rotate(ClientGameTestContext c,int x,int y,boolean forward){
   c.runOnClient(m->{
      var s=(PhoneScreen)m.gui.screen();
      s.mouseClicked(at(s,x,y),false);s.mouseReleased(at(s,x,y));
      if(Gallery.wide()!=forward||Suite.turn.settled(forward))throw new AssertionError("unexpected rotation start");
   });
   c.waitFor(m->{
      float q=Suite.turn.amount();
      if(q<.26f||q>.79f)return false;
      var s=(PhoneScreen)m.gui.screen();var a=s.pointOnDisplay(0,0);var b=s.pointOnDisplay(222,0);
      if(b.x-a.x<4||b.y-a.y<4||!Suite.turning(s))throw new AssertionError("missing diagonal pose at "+q+": "+a+" to "+b);
      // An accidental tap on the moving player cannot pause, exit or scroll.
      s.mouseClicked(at(s,111,62),false);s.mouseReleased(at(s,111,62));
      if(Gallery.wide()!=forward||!Lens.playing)throw new AssertionError("mid-turn input");
      return true;
   },60);
   c.takeScreenshot(forward?"turning-out":"turning-back");
   c.waitFor(m->Suite.turn.settled(forward),40);
   c.waitTicks(2);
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
     if(s.page!=last||Suite.owner!=s||Suite.interactive(s)!=interactive)throw new AssertionError("focus lost app "+last+" after "+s.page+" owner="+(Suite.owner==s)+" interactive="+Suite.interactive(s)+" expected="+interactive+" mode="+Dialer.mode);
     if(Suite.web(last)&&(!Suite.webOpen||Suite.webFocused!=interactive))throw new AssertionError("web focus");
     if(m.mouseHandler.isMouseGrabbed()==interactive)throw new AssertionError("mouse focus");
   });
 }
 /** 26.3 only delivers typed characters while the game has asked SDL for text input. */
 static int keep;
 static boolean accepts(net.minecraft.client.Minecraft m){
   try{var f=com.mojang.blaze3d.platform.TextInputManager.class.getDeclaredField("textInputEnabled");f.setAccessible(true);
     return f.getBoolean(m.textInputManager());}catch(ReflectiveOperationException e){throw new AssertionError(e);}
 }
 static void type(ClientGameTestContext c,String text){
   c.waitTicks(2);c.runOnClient(m->{if(!accepts(m))throw new AssertionError("text input is off, real typing would be lost: "+(m.gui.screen() instanceof PhoneScreen s?"page="+s.page+" typing="+s.messages.typing+" peer="+s.messages.peer+" connected="+Dialer.connected+" messages="+Inbox.available+" sending="+Inbox.sending:m.gui.screen()));});
   c.getInput().typeChars(text);
 }
 static void messageView(ClientGameTestContext c){
   c.runOnClient(m->{var s=(PhoneScreen)m.gui.screen();s.page=5;s.messages.open("Atlas");});
   c.waitTicks(3);c.runOnClient(m->{if(accepts(m))throw new AssertionError("text input on before tapping the field");});
   tap(c,66,184);type(c,"hello from 26.3");
   c.getInput().pressKey(InputConstants.KEY_BACKSPACE);c.waitTicks(2);
   c.runOnClient(m->{var s=(PhoneScreen)m.gui.screen();if(!s.messages.draft().equals("hello from 26."))throw new AssertionError("draft "+s.messages.draft());});
   c.takeScreenshot("message-typing");
   c.runOnClient(m->{((PhoneScreen)m.gui.screen()).messages.typing=false;});c.waitTicks(3);
   c.runOnClient(m->{if(accepts(m))throw new AssertionError("text input stuck on");});home(c);
   System.out.println("PASS message field turns text input on and off, typing and Backspace");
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
 static void searchHud(ClientGameTestContext c){
   var in=c.getInput();
   boolean fixture=Boolean.getBoolean("pocket.web.fixture");
   if(!fixture&&!Boolean.getBoolean("pocket.web.disabled"))throw new AssertionError("select the offline fixture or unavailable-engine path");
   tap(c,62,132);
   c.waitFor(m->Suite.owner!=null&&Suite.owner.page==Suite.SEARCH&&Suite.webFocused,100);
   if(fixture){
     c.waitFor(m->Browser.searchReady()&&Browser.searchFrames()>3&&Browser.searchInteractive(),480);
     c.takeScreenshot("browser");
     tap(c,44,26);type(c,"replace me");
     c.runOnClient(m->{if(!Browser.searchAddress().equals("replace me"))throw new AssertionError("tap-to-edit");});
     // Fabric TestInput.pressKey constructs KeyEvent(..., 0 modifiers), even after holdControl.
     c.runOnClient(m->{m.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_L,108,InputConstants.MOD_CONTROL));m.gui.screen().keyReleased(new KeyEvent(InputConstants.KEY_L,108,InputConstants.MOD_CONTROL));});
     in.pressKey(InputConstants.KEY_J);type(c,"jade valley");c.waitTicks(3);
     c.runOnClient(m->{if(!"jade valley".equals(Browser.searchAddress())||!Suite.webFocused)throw new AssertionError("search draft: "+Browser.searchAddress()+" / focused="+Suite.webFocused);});
   }
   focus(c,false);
   int before=c.computeOnClient(m->Browser.searchFrames());
   int sample=c.computeOnClient(m->Browser.searchSample());
   gameplay(c);in.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);in.scroll(-1);c.waitTicks(3);
   if(fixture){
     c.waitFor(m->!Browser.searchInteractive()&&Browser.searchFrames()>before+5&&Browser.searchSample()!=sample,250);
     c.runOnClient(m->{if(!"jade valley".equals(Browser.searchAddress()))throw new AssertionError("gameplay leaked input to Search");});
     System.out.println("PASS WebView2 offline video fixture: new frames, different pixels and untouched search draft while playing");
   }
   c.takeScreenshot("searchhud");focus(c,true);
   if(fixture){
      c.runOnClient(m->{if(!Browser.searchInteractive()||!"jade valley".equals(Browser.searchAddress()))throw new AssertionError("search refocus");});
      in.pressKey(InputConstants.KEY_ESCAPE);c.waitTicks(3);
   }
   in.pressKey(InputConstants.KEY_ESCAPE);c.waitFor(m->m.gui.screen()==null&&PocketClient.raised()&&!Suite.webFocused,100);
   focus(c,true);home(c);
   c.runOnClient(m->{if(Suite.webOpen||Browser.searchReady())throw new AssertionError("search leaked after home");});
   System.out.println("PASS Search replaces Clock, HUD preserves app, movement, mouse look, Escape and refocus");
 }
 static void hold(ClientGameTestContext c,int x,int y){
    c.runOnClient(m->{Active.on(m);var s=(PhoneScreen)m.gui.screen();s.mouseClicked(at(s,x,y),false);});
    c.waitFor(m->GlassHome.custom||GlassHome.editing,80);
    c.runOnClient(m->{var s=(PhoneScreen)m.gui.screen();s.mouseReleased(at(s,x,y));});c.waitTicks(2);
 }
 static void verifyLauncher(ClientGameTestContext c){
     c.takeScreenshot("lock-screen");
     tap(c,98,52);
     c.runOnClient(m->{if(!GlassHome.locked||((PhoneScreen)m.gui.screen()).page!=0||Lens.active())throw new AssertionError("tap through lock");});
     c.runOnClient(m->{var s=(PhoneScreen)m.gui.screen();s.mouseClicked(at(s,62,211),false);s.mouseDragged(at(s,62,200),0,-11);s.mouseReleased(at(s,62,200));});c.waitTicks(6);
     c.runOnClient(m->{if(!GlassHome.locked)throw new AssertionError("short swipe");});
     hold(c,70,88);c.takeScreenshot("lock-editor");tap(c,43,117);tap(c,36,138);tap(c,86,138);tap(c,36,161);
     c.runOnClient(m->{var a=GlassHome.model;if(!a.thin||!a.twelve||a.color!=1||a.paper!=1||!a.saved)throw new AssertionError("customization");});
     tap(c,62,186);c.takeScreenshot("custom-lock");unlock(c);
     System.out.println("PASS swipe to unlock, tap rejection, short-swipe cancellation, custom clock and wallpaper");
     hold(c,62,87);c.takeScreenshot("edit-apps");
     c.runOnClient(m->{var s=(PhoneScreen)m.gui.screen();s.mouseClicked(at(s,62,87),false);s.mouseDragged(at(s,115,89),53,2);});
     c.waitFor(m->GlassHome.page==1,80);c.waitTicks(6);
     c.runOnClient(m->{var s=(PhoneScreen)m.gui.screen();s.mouseDragged(at(s,25,49),-90,-40);s.mouseReleased(at(s,25,49));});
     tap(c,95,26);
     c.runOnClient(m->{if(GlassHome.model.count()!=2||GlassHome.model.at(1,0)!=4||GlassHome.editing)throw new AssertionError("drag page");});
     c.takeScreenshot("page-2");
     swipe(c,26,100,50);c.waitTicks(4);
     c.runOnClient(m->{if(GlassHome.page!=0||((PhoneScreen)m.gui.screen()).page!=0||Pod.media!=null)throw new AssertionError("paging");});
     c.takeScreenshot("page-1");
     c.getInput().pressKey(InputConstants.KEY_J);c.waitFor(m->!PocketClient.held(),80);c.waitTicks(2);
     c.getInput().pressKey(InputConstants.KEY_J);c.waitFor(m->PocketClient.raised(),80);c.waitTicks(3);c.takeScreenshot("scan");
     c.getInput().pressKey(InputConstants.KEY_LALT);c.waitForScreen(PhoneScreen.class);c.waitTicks(2);
     c.runOnClient(m->{var a=GlassHome.model;if(!GlassHome.locked||!a.thin||!a.twelve||a.paper!=1||a.color!=1||a.at(1,0)!=4)throw new AssertionError("reopen");});
     unlock(c);
     swipe(c,98,24,50);c.waitTicks(5);
     c.runOnClient(m->{if(GlassHome.page!=1||((PhoneScreen)m.gui.screen()).page!=0||Lens.active())throw new AssertionError("open vs swipe");});
     tap(c,26,49);c.waitTicks(3);
     c.runOnClient(m->{if(Pod.media==null||((PhoneScreen)m.gui.screen()).page!=Suite.MUSIC)throw new AssertionError("moved tile target");});
     home(c);
     hold(c,62,72);tap(c,24,28);tap(c,97,27);
     c.runOnClient(m->{if(GlassHome.editing||GlassHome.model.at(0,4)!=4||GlassHome.model.count()!=1||GlassHome.page!=0)throw new AssertionError("reset");});
     System.out.println("PASS drag to second page, page swipe versus tap, relock, layout reload, moved app launch, reset and dock");
 }
 static void unlock(ClientGameTestContext c){
     c.runOnClient(m->{
       Active.on(m);var s=(PhoneScreen)m.gui.screen();
       s.mouseClicked(at(s,62,209),false);s.mouseDragged(at(s,62,110),0,-99);s.mouseReleased(at(s,62,110));
     });
     c.waitFor(m->!GlassHome.locked,60);c.waitTicks(2);
 }

 public void runTest(ClientGameTestContext c){
   try(var world=c.worldBuilder().create()){
     world.getConnection().waitForChunksDownload();c.waitForScreen(null);
     c.waitTicks(6);
     c.runOnClient(m->{
       if(Dialer.cloud!=null||!m.hasSingleplayerServer()||!m.getConnection().isAcceptingMessages())throw new AssertionError("singleplayer login");
       int[] calls={0};
       Runnable failed=()->calls[0]++;
       Suite.autoConnect(false,1,failed);
       Suite.autoConnect(true,2,failed);
       Suite.autoConnect(true,3,failed);
       if(calls[0]!=1)throw new AssertionError("setup spam");
       Suite.autoConnect(true,15_000_000_003L,failed);
       if(calls[0]!=2)throw new AssertionError("setup retry");
       Suite.autoConnect(false,15_000_000_004L,failed);
       Runnable login=()->{
         try{
           calls[0]++;
           Dialer.cloud=new Cloud(java.nio.file.Path.of("config/login-fixture"),"StudioTest",(uri,bytes,sig)->
             new Cloud.Reply(200,"{\"people\":[],\"mode\":\"idle\"}"));
         }catch(Exception e){throw new RuntimeException(e);}
       };
       Suite.autoConnect(true,15_000_000_005L,login);
       for(int i=0;i<300;i++)Suite.autoConnect(true,16_000_000_000L+i,login);
       if(calls[0]!=3)throw new AssertionError("duplicate login");
     });
     c.waitFor(m->Dialer.connected,120);
     c.runOnClient(m->{
       if(Dialer.busy()||Locator.on||CameraFeed.showing()||PocketClient.held())throw new AssertionError("unexpected activity");
       Cloud first=Dialer.cloud;
       Dialer.reset();
       if(!first.closed||Dialer.cloud!=null)throw new AssertionError("disconnect");
       Suite.autoConnect(true,System.nanoTime(),()->Dialer.cloud=makeReconnect());
       if(Dialer.cloud==null||Dialer.cloud==first)throw new AssertionError("rejoin");
     });
     c.waitFor(m->Dialer.connected,120);
     c.runOnClient(m->Dialer.reset());
     System.out.println("PASS singleplayer offline, simulated multiplayer auto-login, setup retry, duplicate prevention, sign out and rejoin");
     var input=c.getInput();input.resizeWindow(1280,800);c.waitTicks(5);input.pressKey(InputConstants.KEY_J);c.waitFor(m->PocketClient.raised(),100);c.waitTicks(12);
     input.pressKey(InputConstants.KEY_LALT);c.waitForScreen(PhoneScreen.class);c.waitTicks(10);
     c.runOnClient(m->{Active.on(m);m.gui.hud.getChat().clearMessages(false);});
     if(Boolean.getBoolean("pocket.test.front")){
       unlock(c);
       world.getServer().runCommand("item replace entity StudioTest armor.chest with minecraft:diamond_chestplate");
       world.getServer().runCommand("item replace entity StudioTest armor.head with minecraft:diamond_helmet");
       if(Boolean.getBoolean("pocket.test.answer")){
         world.getServer().runCommand("item replace entity StudioTest armor.head with minecraft:golden_helmet");
         world.getServer().runCommand("item replace entity StudioTest armor.chest with minecraft:golden_chestplate");
       }
       world.getServer().runCommand("experience set StudioTest 12 levels");
       world.getServer().runCommand("execute at StudioTest run fill ~-6 ~ ~-6 ~6 ~4 ~-6 minecraft:stone_bricks");
       world.getServer().runCommand("execute at StudioTest run fill ~-6 ~4 ~-6 ~6 ~4 ~3 minecraft:prismarine");
       world.getServer().runCommand("execute at StudioTest run setblock ~-1 ~4 ~ minecraft:sea_lantern");
       if(System.getProperty("pocket.test.pipe")!=null||Boolean.getBoolean("pocket.test.measure")) {
         // Put some landmarks in each disposable world: the inside surface is
         // behind the player, the garden must only appear on the gameplay view.
         java.util.function.Consumer<String> add=cmd->world.getServer().runCommand("execute at StudioTest run "+cmd);
         add.accept("fill ~-14 ~ ~12 ~14 ~2 ~14 minecraft:grass_block");
         add.accept("fill ~-16 ~ ~15 ~16 ~4 ~20 minecraft:grass_block");
         add.accept("fill ~-13 ~ ~9 ~-1 ~ ~11 minecraft:grass_block");
         add.accept("fill ~3 ~ ~7 ~11 ~ ~14 minecraft:grass_block");
         for(int x:new int[]{-11,-8,-4,3,7,11}){
           int z=8+(Math.abs(x)%5),h=5+(Math.abs(x)%3);
           add.accept("fill ~"+(x-2)+" ~"+(h-2)+" ~"+(z-2)+" ~"+(x+2)+" ~"+h+" ~"+(z+2)+" minecraft:oak_leaves[persistent=true]");
           add.accept("fill ~"+(x-1)+" ~"+(h+1)+" ~"+(z-1)+" ~"+(x+1)+" ~"+(h+1)+" ~"+(z+1)+" minecraft:oak_leaves[persistent=true]");
           add.accept("fill ~"+x+" ~ ~"+z+" ~"+x+" ~"+(h-1)+" ~"+z+" minecraft:oak_log");
         }
         add.accept("setblock ~-2 ~ ~6 minecraft:poppy");
         add.accept("setblock ~2 ~ ~4 minecraft:short_grass");
       }
       c.waitTicks(10);c.runOnClient(m->m.gui.hud.getChat().clearMessages(false));
       if(System.getProperty("pocket.test.pipe")!=null)new PairPhoneTest().test(c);
       else callViews(c);
       System.out.println("PASS pocket studio game smoke test"); return;
     }
verifyLauncher(c); c.takeScreenshot("home");
     searchHud(c);
     for(int[] pos:new int[][]{{21,28},{8,20},{40,37},{84,21},{100,28},{115,36}}){
        tap(c,pos[0],pos[1]);
        c.runOnClient(m->{if(!(m.gui.screen() instanceof PhoneScreen s)||s.page!=0||Suite.webOpen||Pod.media!=null)
          throw new AssertionError("removed top shortcut still activates");});
     }
     c.waitTicks(3);
     c.takeScreenshot("home-music-tile");
     System.out.println("PASS both top shortcut hit regions stay on Home; Search still opens");
     tap(c,62,93);
     c.runOnClient(m->{
       // The launcher opens the real Pod UI, without touching personal Windows media.
       var s=(PhoneScreen)m.gui.screen();
       if(!Boolean.getBoolean("pocket.music.fixture")||s.page!=Suite.MUSIC||Suite.owner!=s||Pod.media==null||
          !Suite.names[4].equals("Music")||Suite.pages[4]!=Suite.MUSIC)
         throw new AssertionError("Music grid slot didn't open the player");
       if(Thread.getAllStackTraces().keySet().stream().anyMatch(t->t.getName().equals("Pocket Music"))||
          !Pod.media.state.title().equals("Connecting..."))throw new AssertionError("Real Windows media runner must stay disabled");
       Pod.media.state=new NowPlaying.Track("Sunset Railway","Pocket Stereo",72000,193000,true);
     });
     c.waitTicks(4);c.takeScreenshot("music");
     var track=c.computeOnClient(m->Pod.media);
     focus(c,false);input.holdKeyFor(InputConstants.KEY_W,5);
     input.pressKey(InputConstants.KEY_F5);c.waitFor(m->!m.options.getCameraType().isFirstPerson(),100);c.waitTicks(3);
     c.takeScreenshot("music-hud");
     focus(c,true);
     c.runOnClient(m->{if(Pod.media!=track||Pod.media.commands.size()!=0||!Pod.media.state.playing())
       throw new AssertionError("Music lost its active session, or accepted gameplay input");
       m.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);});
     System.out.println("PASS Music opens from the former Notes slot and persists in third-person gameplay");
     tap(c,39,165);tap(c,85,165);tap(c,62,165);tap(c,52,186);tap(c,72,186);
     c.runOnClient(m->{if(!Pod.media.commands.toString().equals("[back, forward, toggle, prev, next]"))throw new AssertionError();Pod.media.commands.clear();});
     tap(c,62,107);c.runOnClient(m->{if(!"50".equals(Pod.media.commands.poll()))throw new AssertionError();});
     tap(c,62,142);c.waitFor(m->m.gui.screen() instanceof PhoneScreen s&&s.page==0&&Pod.media==null,80);
     tap(c,100,28);c.runOnClient(m->{if(((PhoneScreen)m.gui.screen()).page!=0||Pod.media!=null)throw new AssertionError("removed Music shortcut reopens");});
     System.out.println("PASS simulated Music playback controls, wheel, timeline and Menu return to Home");
     tap(c,26,132);c.takeScreenshot("arcade");
     for(int n=0;n<4;n++){tap(c,60,54+n*30);tap(c,60,128);c.takeScreenshot("play"+n);tap(c,24,29);}home(c);
     tap(c,98,52);c.waitTicks(12);c.takeScreenshot("first");
     for(int expected:new int[]{2,1,0,2,1}){
       input.pressKey(InputConstants.KEY_F5);
       c.waitFor(m->Lens.active()&&Lens.mode==expected&&Lens.preview!=null&&m.gui.screen() instanceof PhoneScreen,100);
     }
     c.waitTicks(10);c.takeScreenshot("selfie");
     tap(c,62,168);c.waitFor(m->Lens.note.equals("Photo saved"),140);
     c.runOnClient(m->m.player.setXRot(20));c.waitTicks(8);c.takeScreenshot("angled");
     c.runOnClient(m->m.player.setXRot(0));c.waitTicks(4);
     tap(c,102,168);tap(c,84,136);
     c.runOnClient(m->{if(!Lens.videoMode||Lens.recording)throw new AssertionError("tap Video");});
     swipe(c,33,89,99);c.runOnClient(m->{if(Lens.videoMode)throw new AssertionError("swipe Photo");});
     swipe(c,90,31,92);c.runOnClient(m->{if(!Lens.videoMode)throw new AssertionError("swipe Video");});
     tap(c,62,168);c.waitTicks(12);swipe(c,30,91,91);
     c.runOnClient(m->{if(!Lens.videoMode||!Lens.recording)throw new AssertionError("record lock");});
     c.takeScreenshot("recording");focus(c,false);focus(c,true);
     c.runOnClient(m->m.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
     c.waitFor(m->Lens.recording&&Lens.mode==1&&Lens.preview!=null,100);
     input.pressKey(InputConstants.KEY_F5);c.waitFor(m->Lens.recording&&Lens.mode==0&&Lens.preview!=null,100);
     tap(c,102,168);c.waitFor(m->Lens.recording&&Lens.mode==1&&Lens.preview!=null,100);
     c.waitTicks(14);tap(c,62,168);c.waitFor(m->Lens.note.equals("Video saved"),180);
     System.out.println("PASS repeated F5, external perspective and Flip while filming");
     tap(c,22,168);c.waitFor(m->Lens.files.size()==2&&Gallery.cache.size()==2&&Gallery.cache.values().stream().allMatch(t->t.loaded),180);
     c.takeScreenshot("gallery");
     tap(c,60,48);c.runOnClient(m->{if(Lens.files.size()!=1||Lens.video())throw new AssertionError("photos");});
     swipe(c,90,25,90);c.runOnClient(m->{if(Lens.files.size()!=1||!Lens.video())throw new AssertionError("videos");});
     tap(c,24,48);tap(c,24,74);c.waitFor(m->Gallery.detail&&Lens.video()&&Lens.preview!=null,150);
     tap(c,62,152);
     c.waitFor(m->Lens.playing&&Lens.playback.fps==30&&Lens.playback.shown>=6,120);
     tap(c,62,152);int paused=c.computeOnClient(m->Lens.playback.shown);
     c.waitTicks(5);c.runOnClient(m->{if(Lens.playback.shown!=paused)throw new AssertionError();});
     tap(c,62,152);c.waitFor(m->Lens.playback.shown>paused+3,100);
     focus(c,false);
     int before=c.computeOnClient(m->Lens.playback.shown);
     c.waitFor(m->m.gui.screen()==null&&Lens.playing&&Lens.playback.shown>before+7,150);c.takeScreenshot("rollhud");
     focus(c,true);System.out.println("PASS buffered playback and pause/resume; 30 FPS playback advances in gameplay HUD");c.takeScreenshot("roll");
     var clip=c.computeOnClient(m->Lens.playback);
     var portrait=c.computeOnClient(m->HandheldAssertions.bounds(Suite.owner,false));
     rotate(c,106,31,true);c.waitFor(m->Gallery.wide()&&Lens.playback==clip&&Lens.playing,90);
     c.runOnClient(m->{
        var s=(PhoneScreen)m.gui.screen();
        var wide=HandheldAssertions.bounds(s,true);
        if(wide.width()<wide.height()*1.3f)throw new AssertionError("phone did not rotate");
        HandheldAssertions.side(m,s);HandheldAssertions.rotated(s,portrait);
        if(Lens.preview==null||Lens.preview.getPixels().getWidth()!=Clip.W||Lens.preview.getPixels().getHeight()!=Clip.H)throw new AssertionError("wide clip resolution");
     });
     world.getServer().runCommand("item replace entity StudioTest armor.chest with minecraft:diamond_chestplate");
     world.getServer().runCommand("effect give StudioTest minecraft:absorption 60 4 true");
     world.getServer().runCommand("experience set StudioTest 12 levels");
     c.waitFor(m->m.player.getArmorValue()>0&&m.player.getAbsorptionAmount()>=20&&m.player.experienceLevel==12,80);
     c.runOnClient(m->m.gui.hud.getChat().clearMessages(false));
     c.waitTicks(3);
     c.runOnClient(m->HandheldAssertions.side(m,Suite.owner));
     c.takeScreenshot("gallery-wide");
     System.out.println("PASS level focus and taps clear armor, stacked absorption hearts, hunger, XP and the hotbar");
     tap(c,203,62);c.runOnClient(m->{if(Lens.playing||Lens.playback!=clip)throw new AssertionError("wide pause");});
     tap(c,203,62);c.waitFor(m->Lens.playing,80);
     var held=c.computeOnClient(m->Suite.owner.pointOnDisplay(111,62));
     focus(c,false);c.runOnClient(m->{HandheldAssertions.same(Suite.owner,held);HandheldAssertions.side(m,Suite.owner);});int wideStart=c.computeOnClient(m->clip.shown);
     c.waitFor(m->Gallery.wide()&&clip.shown>wideStart+5,150);
     c.takeScreenshot("gallery-hud");
     world.getServer().runOnServer(server->server.getPlayerList().getPlayers().get(0).setAirSupply(100));
     c.waitFor(m->m.player.getAirSupply()<m.player.getMaxAirSupply(),45);
     c.runOnClient(m->HandheldAssertions.side(m,Suite.owner));
     c.waitTicks(2);c.takeScreenshot("gallery-hud-breath");
     world.getServer().runOnServer(server->{
         var p=server.getPlayerList().getPlayers().get(0);p.setAirSupply(p.getMaxAirSupply());
     });
     c.waitFor(m->m.player.getAirSupply()>=m.player.getMaxAirSupply(),60);
     c.runOnClient(m->{Gallery.fullscreen=false;});
     c.waitFor(m->Suite.turn.amount()>.08f&&Suite.turn.amount()<.94f,60);
     c.takeScreenshot("hud-gallery-turn-back");
     c.waitFor(m->Suite.turn.settled(false),40);
     c.takeScreenshot("gallery-portrait-hud");
     c.runOnClient(m->{Gallery.fullscreen=true;});
     c.waitFor(m->Suite.turn.amount()>.08f&&Suite.turn.amount()<.94f,60);
     c.takeScreenshot("hud-gallery-turn-out");
     c.waitFor(m->Suite.turn.settled(true),40);
     focus(c,true);rotate(c,18,18,false);c.waitFor(m->!Gallery.wide()&&Lens.playback==clip&&Lens.playing,80);
     System.out.println("PASS constant handset edges, level frame, unchanged focus position, HUD turns both ways, same clip");
     System.out.println("PASS intermediate diagonal poses in both directions, moving controls ignore taps, same decoder retained");
     tap(c,106,31);c.waitFor(m->Gallery.wide()&&Suite.turn.settled(true),100);input.pressKey(InputConstants.KEY_ESCAPE);
     c.waitFor(m->m.gui.screen() instanceof PhoneScreen&&!Gallery.wide()&&Suite.turn.settled(false)&&Lens.playback==clip&&Lens.playing,80);
     System.out.println("PASS Photos native 768x640 landscape fullscreen, right-side pause and play, HUD video advancement, Back and Escape restore same clip");
     swipe(c,90,27,87);c.waitFor(m->!Lens.video()&&!Lens.playing&&Lens.preview!=null,150);
     c.takeScreenshot("still");
     tap(c,20,32);c.runOnClient(m->{if(Gallery.detail||Lens.files.size()!=2)throw new AssertionError("back");});home(c);
     tap(c,26,93);c.waitFor(m->Lens.files.size()==2&&!Gallery.detail,150);home(c);
     System.out.println("PASS Photo/Video swipe both ways, recording lock, thumbnails, media filters, viewer swipe, back and reopen");
     tap(c,62,53);c.waitTicks(6);c.takeScreenshot("map");home(c);
     c.runOnClient(m->{if(Locator.on||Lens.active())throw new AssertionError();});
     mockFind(c);
     callViews(c);
     input.pressKey(InputConstants.KEY_J);c.waitFor(m->m.gui.screen()==null&&!PocketClient.held()&&Suite.owner==null,100);
     System.out.println("PASS explicit J lowers phone and cleans up apps");
     System.out.println("PASS pocket studio game smoke test");
   }
 }
 static Cloud makeReconnect(){
   try{return new Cloud(java.nio.file.Path.of("config/login-fixture"),"StudioTest",(uri,bytes,sig)->
      new Cloud.Reply(200,"{\"people\":[],\"mode\":\"idle\"}"));}
   catch(Exception e){throw new RuntimeException(e);}
 }
 static void saveFrame(String name,int[] data){
   int width=VideoBench.width(data),height=VideoBench.height(data);
   var image=new java.awt.image.BufferedImage(width,height,java.awt.image.BufferedImage.TYPE_INT_RGB);
   image.setRGB(0,0,width,height,data,0,width);
   try{java.nio.file.Files.createDirectories(java.nio.file.Path.of("screenshots"));javax.imageio.ImageIO.write(image,"png",new java.io.File("screenshots/"+name+".png"));}catch(Exception e){throw new AssertionError(e);}
 }
 static void callViews(ClientGameTestContext c){
   var a=new Video(()->{});var b=new Video(()->{});
   a.direct=new ProfileWire(); b.direct=new ProfileWire(); a.direct.compatible=b.direct.compatible=true;
   a.invite();b.receive(a.poll());b.accept();a.receive(b.poll());b.receive(a.poll());
   long token=a.token;
   var run=new java.util.concurrent.atomic.AtomicBoolean(true);
   var bridge=Thread.startVirtualThread(()->{
      try{
        while(run.get()){
          a.timer();b.timer();
          byte[] packet;
          while((packet=a.poll())!=null){VideoBench.wire(packet);b.receive(packet);}
          if(b.remote!=null&&b.reserveCapture(System.nanoTime()))b.picture(token,b.remote);
          while((packet=b.poll())!=null)a.receive(packet);
          Thread.sleep(3);
        }
      }catch(InterruptedException e){Thread.currentThread().interrupt();}
   });
   try{
     c.runOnClient(m->{
       if(Dialer.cloud!=null)throw new AssertionError("unexpected network");
       Active.on(m);
       m.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
       Dialer.since=System.currentTimeMillis();Dialer.mode="live";Dialer.ready=true;Dialer.peer="Loopback";Dialer.video=a;
       ((PhoneScreen)m.gui.screen()).callsPage();CameraFeed.update(m,a);
     });
     c.waitFor(m->a.remote!=null&&m.options.getCameraType().isFirstPerson()&&CameraFeed.front(),150);
     c.waitTicks(40);VideoBench.record(c,"one-game-with-local-packet-peer",a,b);c.takeScreenshot("before-move");saveFrame("raw-local",a.local);saveFrame("decoded-peer",b.remote);saveFrame("decoded-return",a.remote);
     var phone=c.computeOnClient(m->(PhoneScreen)m.gui.screen());
       c.getInput().pressKey(InputConstants.KEY_LALT);
       c.waitFor(m->m.gui.screen()==null&&FaceCall.show(phone)&&m.mouseHandler.isMouseGrabbed(),100);
       gameplay(c);c.takeScreenshot("call-playing");
       c.getInput().pressKey(InputConstants.KEY_LALT);
       c.waitFor(m->m.gui.screen()==phone&&FaceCall.show(phone)&&!m.mouseHandler.isMouseGrabbed(),100);
     c.runOnClient(m->{if(!m.options.getCameraType().isFirstPerson()||m.gameRenderer.mainCamera().isDetached())throw new AssertionError("changed player perspective");});
     c.waitTicks(6);c.takeScreenshot("call-selfie");
     for(int i=0;i<8;i++){
       boolean outward=i%2==0;
       if(i==2||i==3)c.getInput().pressKey(InputConstants.KEY_F5);
       
       else tap(c,84,152);
       long stamp=System.nanoTime();
       c.waitFor(m->m.gui.screen() instanceof PhoneScreen&&m.options.getCameraType().isFirstPerson()&&CameraFeed.front()!=outward
          &&a.token==token&&b.token==token&&a.remoteAt>stamp&&b.remoteAt>stamp&&a.local!=null,100);
       if(i==0)c.takeScreenshot("call-world");
     }
     c.runOnClient(m->{for(int i=0;i<10;i++)CameraFeed.flip();});
     long now=System.nanoTime();
     c.waitFor(m->a.remoteAt>now&&b.remoteAt>now&&a.token==token&&b.token==token,100);
     tap(c,62,155);
     c.waitFor(m->!CameraFeed.showing()&&a.state==Video.State.OFF&&b.state==Video.State.OFF&&Dialer.ready&&m.options.getCameraType().isFirstPerson(),100);
     c.takeScreenshot("call-voice");tap(c,62,170);c.takeScreenshot("video-consent");tap(c,85,99);c.runOnClient(m->{if(a.state!=Video.State.OFF||!Dialer.ready)throw new AssertionError("video cancel");});
     System.out.println("PASS loopback call, selfie default, Flip, F5, always first-person, rapid toggles, bidirectional frames and camera off");
   }finally{run.set(false);bridge.interrupt();c.runOnClient(m->Dialer.reset());}
 }
 static void mockFind(ClientGameTestContext c){
    try{
      var pin=new java.util.concurrent.atomic.AtomicInteger(231);
      var fake=new Cloud(java.nio.file.Path.of("config/fixture"),"StudioTest",(uri,bytes,sig)->{
         String body=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
         return new Cloud.Reply(200,"{\"people\":[{\"name\":\"Atlas\",\"type\":\"friend\",\"online\":true}],\"mode\":\"idle\",\"messages\":[],\"findMy\":true,\"pins\":[{\"name\":\"Atlas\",\"x\":231,\"y\":70,\"z\":-40,\"dim\":\"minecraft:overworld\",\"ttl\":21000}]}".replace("231",pin.toString()));
      });
      c.runOnClient(m->Dialer.cloud=fake);
      c.waitFor(m->Dialer.connected&&Locator.supported(),150);
      tap(c,98,92);c.takeScreenshot("optin");
      c.runOnClient(m->{if(Locator.on)throw new AssertionError();});
      tap(c,54,181);c.waitFor(m->!Locator.pins.isEmpty(),120);c.takeScreenshot("friends");
      tap(c,105,152);
      c.runOnClient(m->{if(!Locator.focus.equals("Atlas"))throw new AssertionError("friend select");});
      tap(c,94,29);type(c,"12345");tap(c,85,129);
      c.waitFor(m->Locator.mapReady(),600);c.takeScreenshot("friendseed");
      focus(c,false);c.waitTicks(12);
      c.runOnClient(m->{if(!Locator.mapReady()||!Locator.on||!Locator.focus.equals("Atlas")||Locator.pins.isEmpty())throw new AssertionError("Find My HUD lost terrain/pins");});
      pin.set(480);
      c.waitFor(m->m.gui.screen()==null&&Locator.mapReady()&&!Locator.pins.isEmpty()&&Locator.pins.get(0).x()==480,600);
      c.waitTicks(10);c.takeScreenshot("findhud");focus(c,true);
      System.out.println("PASS map fallback, friend selection and local seed map; live pin moved from 231 to 480 in HUD");
      c.runOnClient(m->PhoneTest.keep=((PhoneScreen)m.gui.screen()).page);
      messageView(c);c.runOnClient(m->((PhoneScreen)m.gui.screen()).page=keep);c.waitTicks(3);
      tap(c,54,181);
      c.runOnClient(m->{if(Locator.on||Locator.mapReady()||!Locator.pins.isEmpty())throw new AssertionError();Dialer.reset();});
    }catch(Exception e){throw new RuntimeException(e);}
 }
}
