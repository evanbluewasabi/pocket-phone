package dev.pocket;
import com.mojang.blaze3d.platform.InputConstants;
import java.time.LocalDateTime;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.*;
import static dev.pocket.PhoneScreen.*;

public final class Suite {
 public static boolean equip(net.minecraft.client.renderer.entity.state.AvatarRenderState avatar){
    if(!Lens.active()&&!CameraFeed.renderingFront())return PocketClient.raised();
    if(avatar.mainArm==net.minecraft.world.entity.HumanoidArm.RIGHT){
       avatar.leftHandItemState.clear();avatar.leftHandItemStack=net.minecraft.world.item.ItemStack.EMPTY;
    }else{
       avatar.rightHandItemState.clear();avatar.rightHandItemStack=net.minecraft.world.item.ItemStack.EMPTY;
    }
    return false;
 }
 public static boolean selfie(){return Lens.active()&&Lens.mode==1&&owner!=null&&owner.page==CAMERA&&!CameraFeed.showing();}
 static final int PAPER=0xfff3f5fa,INK=0xff192237,GRAY=0xff5c6880,BLUE=0xff1666e3,MINT=0xff008466,RED=0xffda3248,NIGHT=0xff101727;
 static final int CAMERA=9,ROLL=10,FIND=12,GAMES=13,MUSIC=14,WEB=15,SEARCH=16;
 static final String[] names={"Contacts","Maps","Camera","Photos","Music","Find My","Arcade","Search","Style","Phone","Messages","Me"};
 static final int[] colors={0xff8b97ac,0xff5fc395,0xffced6de,-1,0xffec325e,0xff2968cf,0xff674bd1,0xff2375e7,0xffe76394,0xff20bc65,0xff17b86c,0xff4283fa};
 static final int[] pages={6,8,CAMERA,ROLL,MUSIC,FIND,GAMES,SEARCH,3,4,5,2};
 static PhoneScreen owner;
 static final HandsetTurn turn=new HandsetTurn();
 private static int turnPage;
 static Minecraft mc(){return Minecraft.getInstance();}
 static Path folder(){return mc().gameDirectory.toPath().resolve("pocket-phone").resolve(mc().getUser().getName().replaceAll("[^a-zA-Z0-9_]","_"));}
 static void text(PhoneScreen s,GuiGraphicsExtractor g,String label,int x,int y,float scale,int col){s.messages.center(g,label,x,y,scale,col);}
 static void btn(PhoneScreen s,GuiGraphicsExtractor g,String label,int x,int y,int w,int col){
    round(g,x,y,w,17,5,col);text(s,g,label,x+w/2,y+5,.81f,-1);
 }
 static void dot(GuiGraphicsExtractor g,int x,int y,int r,int color){round(g,x-r,y-r,2*r,2*r,r,color);}
 static void page(PhoneScreen s,GuiGraphicsExtractor g,String title,boolean dark){
   round(g,4,4,116,214,6,dark?NIGHT:PAPER);
   text(s,g,title,62,26,1.13f,dark?-1:INK);
 }
 static boolean row(int y,int top){return y>=top&&y<top+18;}
 static void home(PhoneScreen s,GuiGraphicsExtractor g,int x,int y,LocalDateTime time){
   GlassHome.paint(s,g,x,y,time);
 }
 static void icon(PhoneScreen s,GuiGraphicsExtractor g,int i,int cx,int cy,boolean hover){
     if(hover)round(g,cx-14,cy-14,28,28,8,-1);
     round(g,cx-12,cy-11,24,24,6,0x35051323);
     round(g,cx-12,cy-12,24,24,6,colors[i]);
     switch(i){
      case 0,11 -> {dot(g,cx,cy-4,4,-1);round(g,cx-7,cy+2,14,7,3,-1);}
      case 1 -> {rect(g,cx-12,cy-2,24,5,-1);rect(g,cx-6,cy-12,4,24,-1);dot(g,cx+3,cy-2,5,BLUE);rect(g,cx+2,cy,2,7,BLUE);}
      case 2 -> {round(g,cx-9,cy-5,18,12,3,INK);rect(g,cx-4,cy-8,8,4,INK);dot(g,cx,cy+1,5,-1);dot(g,cx,cy+1,3,BLUE);}
      case 3 -> {for(int a=0;a<8;a++)dot(g,cx+(int)(6*Math.sin(a*.7854)),cy+(int)(6*Math.cos(a*.7854)),3,java.awt.Color.HSBtoRGB(a/8f,.72f,.95f));dot(g,cx,cy,2,-1);}
      case 4 -> Pod.defaultArt(g,cx-12,cy-12,24);
      case 5 -> {dot(g,cx,cy,10,0xff49d477);dot(g,cx,cy,7,-1);dot(g,cx,cy,5,BLUE);dot(g,cx+6,cy-6,2,-1);}
      case 6 -> {round(g,cx-10,cy-6,20,13,5,-1);rect(g,cx-8,cy,7,2,INK);rect(g,cx-6,cy-2,2,6,INK);dot(g,cx+4,cy+2,2,RED);dot(g,cx+7,cy-2,2,BLUE);}
      case 7 -> {
        dot(g,cx-2,cy-2,7,-1);dot(g,cx-2,cy-2,5,colors[i]);
        for(int k=2;k<=7;k++)rect(g,cx+k-1,cy+k-1,3,3,-1);
      }
      case 8 -> {dot(g,cx-4,cy-3,6,0xffffd594);dot(g,cx+4,cy-3,6,0xff98efff);dot(g,cx,cy+4,6,0xff704ac6);}
      case 9 -> Messages.handset(g,cx,cy,-1);
      case 10 -> {round(g,cx-9,cy-7,18,13,6,-1);rect(g,cx-6,cy+4,4,4,-1);}
     }
     String name=i==9&&Dialer.busy()?"Return":names[i];
     text(s,g,name,cx,cy+16,.71f,0xdd131628);text(s,g,name,cx,cy+15,.71f,-1);
     if(i==0&&Dialer.request()||i==10&&Inbox.unread()>0)dot(g,cx+10,cy-10,4,RED);

 }
 static PhoneScreen pressed;
 static int pressedPage;
 static boolean pressedWide;
 static double startX,startY;
 static boolean webOpen,webFocused;
 static boolean web(int page){return page==WEB||page==SEARCH;}
 // Minecraft's existing raised-phone HUD renders the same PhoneScreen while screen==null.
 // Visibility drives app updates, not permission to send input.
 static boolean visible(PhoneScreen s){
    var c=mc();
    return s!=null&&PocketClient.raised()&&(c.gui.screen()==null||c.gui.screen()==s)
       &&c.level!=null&&c.player!=null&&c.player.isAlive()&&c.isWindowActive()
       &&!c.gui.hud.isHidden()&&c.gui.overlay()==null&&!c.isPaused();
 }
 static boolean interactive(PhoneScreen s){return mc().gui.screen()==s&&visible(s);}
 static org.joml.Vector2f coordinates(org.joml.Vector2f local,PhoneScreen s){
   // Web content has a higher resolution than the logical phone UI.
   return web(s.page)?local:local.floor();
 }
 static void openWeb(PhoneScreen s,boolean search){
   if(webOpen)closeWeb();
   owner=s;s.page=search?SEARCH:WEB;webOpen=true;
   if(search)Browser.openSearch();else Browser.open();
   webFocus(interactive(s));
 }
 static void webFocus(boolean flag){
   if(!webOpen||webFocused==flag)return;
   if(flag&&owner!=null)owner.releaseMovement(); // A held W must not stick when the address bar takes over.
   webFocused=flag;Browser.focus(flag);
   if(!flag&&web(pressedPage))pressed=null;
 }
 static void blur(PhoneScreen s){
   GlassHome.cancel(s);if(pressed==s)pressed=null;
   if(owner==s)webFocus(false);
 }
 static void closeWeb(){
   if(webOpen){webFocus(false);Browser.close();webOpen=false;}
   if(web(pressedPage))pressed=null;
 }
 static void callTap(PhoneScreen s,int x,int y,org.joml.Vector2f point,boolean consent){
   pressed=null;
   if(!interactive(s))return;
   if(s.page==4&&Dialer.busy()){CallUI.interact(s,null,x,y,consent);return;}
   if(web(s.page)||s.page==CAMERA||s.page==ROLL){
     pressed=s;pressedPage=s.page;pressedWide=false;startX=point.x;startY=point.y;
     if(web(s.page)){webFocus(true);Browser.tap(s,startX,startY);}
     return;
   }
   if(s.page==0)return;
   switch(s.page){
    case FIND->Locator.tap(x,y);
    case GAMES->Arcade.tap(s,x,y);
    case MUSIC->Pod.tap(s,x,y);
    default->Extra.callTap(s,x,y);
   }
 }
 static void launch(PhoneScreen s,int id){
     int page=pages[id];
     if(page==SEARCH){openWeb(s,true);return;}
     if(page==4||page==5||page==6||page==8){Extra.callTap(s,page==6?25:page==8?62:page==4?37:87,page==6||page==8?75:122);return;}
     s.page=page;owner=s;
     switch(page){case CAMERA->Lens.open(s);case ROLL->Lens.roll();case MUSIC->Pod.open();case FIND->Locator.open();case GAMES->Arcade.menu();}
     return;
   }
 static boolean drag(PhoneScreen s,MouseButtonEvent e,org.joml.Vector2f p){
   if(e.button() == InputConstants.MOUSE_BUTTON_LEFT&&GlassHome.drag(s,p.x,p.y))return true;
   if(!interactive(s)||pressed!=s||e.button() != InputConstants.MOUSE_BUTTON_LEFT||s.page!=pressedPage)return false;
   if(web(s.page)&&pressedWide==wideMode(s))Browser.drag(p.x,p.y);
   return true;
 }
 static boolean release(PhoneScreen s,MouseButtonEvent e,org.joml.Vector2f p){
   if(e.button() == InputConstants.MOUSE_BUTTON_LEFT&&GlassHome.release(s,p.x,p.y))return true;
   if(pressed!=s||e.button() != InputConstants.MOUSE_BUTTON_LEFT)return false;
   pressed=null;
   if(!interactive(s)||s.page!=pressedPage)return true;
   if(pressedWide!=wideMode(s)){
     if(web(s.page))Browser.release(startX,startY);
     return true;
   }
   if(pressedWide&&s.page==ROLL){
     if(Math.abs(startX-p.x)<8&&Math.abs(startY-p.y)<8)Gallery.tapWide((int)startX,(int)startY);
     return true;
   }
   if(web(s.page))Browser.release(p.x,p.y);
   else {
     double dx=p.x-startX,dy=p.y-startY;
     if(Math.abs(dx)>=15&&Math.abs(dx)>Math.abs(dy)*1.25)Lens.swipe(s,dx);
     else if(s.page==ROLL&&Math.abs(dy)>=15&&Math.abs(dy)>Math.abs(dx)*1.25)Gallery.scroll(dy>0?-1:1);
     else if(Math.abs(dx)<8&&Math.abs(dy)<8)Lens.tap(s,(int)startX,(int)startY);
   }
   return true;
 }
 static void callScreen(PhoneScreen s,GuiGraphicsExtractor g,int x,int y,boolean consent){
   if(s.page==4&&Dialer.busy()){CallUI.interact(s,g,x,y,consent);return;}
   switch(s.page){
    case CAMERA,ROLL->Lens.draw(s,g);
    case FIND->Locator.draw(s,g);
    case GAMES->Arcade.draw(s,g,x,y);
    case MUSIC->Pod.draw(s,g);
    case WEB,SEARCH->{if(webOpen){
       webFocus(interactive(s));
       if(webFocused&&pressed!=s)Browser.move(x,y);
       Browser.draw(s,g,webFocused?x:-1,webFocused?y:-1);
    }}
    default->Extra.callScreen(s,g,x,y);
   }
 }
 static int statusRoute(PhoneScreen s){return s.page==FIND?5:Extra.statusRoute(s);}
 static void wheel(PhoneScreen s,double d){
    if(!interactive(s)||turning(s))return;
    int v=d>0?-1:1;
    switch(s.page){case FIND->Locator.scroll(v);case ROLL->Gallery.scroll(v);case WEB,SEARCH->Browser.scroll(d);default->Extra.wheel(s,d);}
 }
 static boolean wantsText(PhoneScreen s){
    return interactive(s)&&(s.page==FIND&&Locator.wantsText()||web(s.page)&&Browser.wantsText());
 }
 static boolean typed(PhoneScreen s,CharacterEvent e){
    if(!interactive(s))return false;
    if(s.page==FIND&&Locator.typed(e))return true;
    if(web(s.page))return Browser.typed(e);
    return false;
 }
 static boolean releaseKey(PhoneScreen s,KeyEvent e){return interactive(s)&&web(s.page)&&!PocketClient.cursor.matches(e)&&Browser.releaseKey(e);}
 static boolean key(PhoneScreen s,KeyEvent e){
   // Left Alt must escape text fields too, including the seed editor.
   if(PocketClient.cursor.matches(e)||!interactive(s))return false;
   if(GlassHome.key(s,Keys.code(e)))return true;
   if(s.page==FIND&&Locator.key(e))return true;
   if(web(s.page))return Browser.key(e);
   if(s.page==ROLL&&Gallery.key(Keys.code(e)))return true;
   if(s.page==CAMERA&&Lens.active()&&mc().options.keyTogglePerspective.matches(e)){
      Lens.view(mc().options.getCameraType().cycle());Lens.syncView();return true;
   }
   return s.page==GAMES&&Arcade.key(Keys.code(e));
 }
 static void lower(){GlassHome.close();turn.clear();turnPage=0;pressed=null;closeWeb();Pod.close();Lens.close();owner=null;}
 // Used only by the donor PocketClient HUD/Alt guards for third-person perspective.
 static boolean showing(){return PocketClient.held();}
 static boolean wideMode(PhoneScreen s){
    if(s==null||owner!=s)return false;
    return s.page==ROLL?Gallery.wide():webOpen&&s.page==SEARCH&&Browser.landscape();
 }
 static boolean turning(PhoneScreen s){
    return s==owner&&(s.page==ROLL||s.page==SEARCH)&&!turn.settled(wideMode(s));
 }
 // The donor sleeve runs inside the portrait pose, after this render hook.
 private static PhoneScreen raisedPortrait;
 private static HudClearance.Bands portraitHud;
 static boolean raisedPortraitSleeve(PhoneScreen s,GuiGraphicsExtractor g,org.joml.Matrix3x2f pose){
    if(s!=raisedPortrait||portraitHud==null)return false;
    var player=mc().player;
    if(player==null)return false;
    boolean right=player.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT;
    var handPose=new org.joml.Matrix3x2f(pose).translate(62,111)
        .rotate((right?-1f:1f)*(float)(Math.PI*.5)).translate(-111,-62);
    // Draw from screen space; the original sleeve is never drawn a second time.
    g.pose().pushMatrix().mul(new org.joml.Matrix3x2f(pose).invert());
    try{HudClearance.arm(g,handPose,right,0,player,portraitHud);}
    finally{g.pose().popMatrix();}
    return true;
 }
 static boolean wide(PhoneScreen s,GuiGraphicsExtractor g,int mx,int my,org.joml.Matrix3x2f pose,org.joml.Matrix3x2f inverse,boolean dragging,boolean goingHome){
    GlassHome.frame(s);raisedPortrait=null;portraitHud=null;
    int w=g.guiWidth(),h=g.guiHeight();
    if(w<8||h<8)return false;
    var hud=HudClearance.read(mc(),w,h);
    if(HudClearance.place(pose,124,222,hud)){
       pose.invert(inverse);raisedPortrait=s;portraitHud=hud;
    }
    if(dragging||goingHome||s!=owner||(s.page!=ROLL&&s.page!=SEARCH)){
       if(turnPage!=0){turn.clear();turnPage=0;}
       return false;
    }
    if(turnPage!=s.page){turn.clear();turnPage=s.page;}
    boolean horizontal=wideMode(s);
    turn.advance(horizontal,System.nanoTime());
    if(turn.settled(false))return false;
    // Focus changes only who gets clicks; the same hand continues to hold it.
    var player=mc().player;
    boolean right=player!=null&&player.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT;
    turn.project(pose,w,h,right,hud);
    HudClearance.place(pose,222,124,hud);pose.invert(inverse);
    HudClearance.arm(g,pose,right,turn.amount(),player,hud);
    var p=inverse.transformPosition(mx,my,new org.joml.Vector2f());
    g.pose().pushMatrix().mul(pose);
    try{
       PhoneGlass.shell(g);
       if(!turn.settled(true)){
          // No new tab, capture or decoder: use the app's current frames.
          if(s.page==ROLL){
             Lens.read();
             if(Lens.preview!=null){
                var im=Lens.preview.getPixels();
                turn.movie(g,Lens.id,im.getWidth(),im.getHeight(),true);
             }
          }else if(webOpen){webFocus(interactive(s));Browser.drawTurn(g,turn);}
       }else if(s.page==ROLL)Gallery.drawWide(s,g);
       else callScreen(s,g,(int)Math.floor(p.x),(int)Math.floor(p.y),false);
    }finally{g.pose().popMatrix();}
    return true;
 }
 static boolean widePress(PhoneScreen s,MouseButtonEvent e,org.joml.Vector2f p){
   if(PocketClient.phone.matchesMouse(e)||PocketClient.cursor.matchesMouse(e))return false;
   // Pointer events never hit either orientation's stale controls mid-flight.
   // The game retains its normal controls when the cursor is released.
   if(e.button() == InputConstants.MOUSE_BUTTON_LEFT&&GlassHome.press(s,p.x,p.y))return true;
   if(turning(s))return true;
   if(!wideMode(s)||e.button() != InputConstants.MOUSE_BUTTON_LEFT)return false;
   pressed=null;
   if(!interactive(s)||!PhoneGlass.contains(p.x,p.y))return true;
   pressed=s;pressedPage=s.page;pressedWide=true;startX=p.x;startY=p.y;
   if(s.page==SEARCH){webFocus(true);Browser.tap(s,p.x,p.y);}
   return true;
 }
 static void capture(){if(Lens.active())Lens.capture();}
 // A brief network error on a read-only status poll used to send an end command.
 static com.google.gson.JsonObject pollCall(Cloud cloud,String op,String to,String id,String addr)throws Exception{
    try{return cloud.post(op,to,id,addr);}
    catch(java.io.IOException | com.google.gson.JsonParseException error){
       if(!op.equals("sync")||cloud.closed||!cloud.ready()||!"live".equals(Cloud.str(cloud.view,"mode")))throw error;
       System.out.println("[Pocket Phone] Retrying interrupted call status poll");
       Thread.sleep(200);
       if(cloud.closed||!cloud.ready())throw error;
       return cloud.post(op,to,id,addr);
    }
 }
 private static long retryLoginAt;
 static void autoConnect(boolean eligible,long now,Runnable connect){
    // Cloud handles network retries itself. Back off only if local setup failed.
    if(!eligible||Dialer.cloud!=null){retryLoginAt=0;return;}
    if(retryLoginAt!=0&&now-retryLoginAt<0)return;
    connect.run();
    retryLoginAt=Dialer.cloud==null?now+15_000_000_000L:0;
 }
 static void tick(){
    var client=mc();
    var connection=client.getConnection();
    autoConnect(connection!=null&&!client.hasSingleplayerServer()&&connection.isAcceptingMessages()
       &&client.level!=null&&client.player!=null&&client.player.isAlive()&&!client.player.isSpectator(),
       System.nanoTime(),Dialer::connect);
    if(owner==null||owner.page!=MUSIC)Pod.close();
    if(webOpen){
       if(owner==null||!web(owner.page)||!PocketClient.held())closeWeb();
       else {webFocus(interactive(owner));Browser.tick();}
    }
    if(pressed!=null&&(client.gui.screen()!=pressed||pressed.page!=pressedPage||!client.isWindowActive()))pressed=null;
    if(owner!=null&&owner.page!=CAMERA&&owner.page!=ROLL)Lens.close();
    Lens.tick();Locator.tick();
 }
}
