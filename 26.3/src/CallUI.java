package dev.pocket;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import static dev.pocket.PhoneScreen.*;
import static dev.pocket.Suite.*;

/** The same circles drive drawing and hits. Forward to the existing, stateful call
 * controller so that permissions, video negotiation and group calls stay intact. */
final class CallUI {
 static final int SLATE=0xff344358, POS=0xff16b961, NEG=0xffee3e4b, SECONDARY=0xffbfcee0, SPEAK=0xff74f0b8;
 enum Glyph { ANSWER,END,MIC,CAMERA,OFF,FLIP,LESS,MORE,CANCEL,CHECK }
 static boolean hit(int x,int y,int cx,int cy,int r){return (x-cx)*(x-cx)+(y-cy)*(y-cy)<=r*r;}
 static void symbol(GuiGraphicsExtractor g,int x,int y,Glyph kind,int ink,int bg){
    switch(kind){
      case ANSWER -> Messages.handset(g,x,y,ink);
      case END -> {
        round(g,x-8,y-4,16,8,4,ink);round(g,x-4,y-1,8,6,3,bg);
        rect(g,x-7,y,3,4,ink);rect(g,x+4,y,3,4,ink);
      }
      case LESS,MORE -> {rect(g,x-4,y-1,8,2,ink);if(kind==Glyph.MORE)rect(g,x-1,y-4,2,8,ink);}
      case MIC -> {
        round(g,x-2,y-7,4,9,2,ink);rect(g,x-1,y+4,2,3,ink);rect(g,x-4,y+6,8,1,ink);
        for(int d:new int[]{-1,1}){rect(g,x+d*5,y-2,1,4,ink);rect(g,x+d*4,y+2,1,2,ink);}
        rect(g,x-3,y+4,7,1,ink);
        if(Dialer.muted)slash(g,x,y,NEG);
      }
      case CAMERA,OFF -> {
        round(g,x-7,y-4,9,8,2,ink);
        for(int i=0;i<4;i++)rect(g,x+3+i,y-1-i,1,3+i*2,ink);
        if(kind==Glyph.OFF)slash(g,x,y,NEG);
      }
      case FLIP -> {
        for(int d:new int[]{-1,1}){
          rect(g,x-5,y-3*d,11,1,ink);
          for(int i=0;i<4;i++)rect(g,x+(6-i)*d,y-3*d-i,1,2*i+1,ink);
        }
      }
      case CANCEL -> {for(int i=-4;i<=4;i++){rect(g,x+i-1,y+i,2,1,ink);rect(g,x+i-1,y-i,2,1,ink);}}
      case CHECK -> {for(int i=0;i<=3;i++)rect(g,x-5+i,y-1+i,2,2,ink);for(int i=0;i<7;i++)rect(g,x-2+i,y+2-i,2,2,ink);}
    }
 }
 static void slash(GuiGraphicsExtractor g,int x,int y,int col){for(int i=-5;i<=5;i++)rect(g,x+i-1,y+i,2,1,col);}
 static boolean circle(PhoneScreen s,GuiGraphicsExtractor g,int x,int y,int cx,int cy,int r,int color,Glyph icon,String label,int oldX,int oldY){
    boolean inside=hit(x,y,cx,cy,r);
    if(g==null){if(inside)s.callTap(oldX,oldY);return inside;}
    if(inside)dot(g,cx,cy,r+1,-1);
    dot(g,cx,cy,r,color);symbol(g,cx,cy,icon,color==-1?NIGHT:-1,color);
    if(!label.isEmpty())text(s,g,label,cx,cy+r+3,label.length()>=6?.66f:.72f,-1);
    return false;
 }
 static void portrait(PhoneScreen s,GuiGraphicsExtractor g,int y){
    dot(g,62,y,24,0xff334b6e);dot(g,62,y,21,0xff3973cb);
    if(!Profiles.draw(g,Dialer.peer,47,y-15,30))text(s,g,Dialer.peer.isEmpty()?"?":Dialer.peer.substring(0,1),62,y-8,2,-1);
 }
 static void interact(PhoneScreen s,GuiGraphicsExtractor g,int x,int y,boolean consent){
    boolean group=Dialer.group(),ring="ring".equals(Dialer.mode),live="live".equals(Dialer.mode)&&Dialer.ready;
    Video v=Dialer.video;
    boolean withVideo=live&&v!=null&&(!group||v.group),on=withVideo&&v.state==Video.State.ON;
    boolean incoming=withVideo&&!group&&v.state==Video.State.INVITED,asked=withVideo&&!group&&v.state==Video.State.REQUESTING;
    if(on&&!group&&g==null){FaceCall.controls(s,null,x,y);return;}
    boolean prompt=withVideo&&!on&&(consent||incoming||asked);
    if(g!=null){
      round(g,4,4,116,214,6,0xff111b29);
      round(g,7,22,110,108,14,0xff1b2b3f);
      String name=mc().font.plainSubstrByWidth(Dialer.peer,99);
      if(on){
        text(s,g,name,62,25,1f,-1);
        if(group){
          int count=v.participants(System.nanoTime());
          text(s,g,count==0?"Waiting for video":"Video / "+(count+1),62,37,.82f,SPEAK);
          CameraFeed.drawGroup(g,v);
        }else{
          text(s,g,Dialer.duration(),62,37,.82f,SPEAK);
          rect(g,14,48,96,80,0xff0d1724);text(s,g,v.pictureStatus(),62,84,.78f,SECONDARY);
          CameraFeed.draw(g,v);
          if(v.reduced()&&v.remote!=null&&System.nanoTime()-v.remoteAt<1_500_000_000L){
            round(g,16,116,24,10,3,0xcc111722);text(s,g,"Lite",28,118,.8f,SPEAK);
          }
          round(g,16,50,12,8,3,0xbb111722);dot(g,22,54,2,NEG);
        }
      }else if(prompt){
        text(s,g,group?"Group video":incoming?"Video invite":asked?"Waiting...":"Start video?",62,31,1.05f,-1);
        text(s,g,group?"Share your game":"Share Minecraft",62,48,.83f,SECONDARY);
        text(s,g,group?"with everyone":"selfie and world",62,61,.83f,SECONDARY);
        if(group)text(s,g,"who joins video?",62,73,.83f,SECONDARY);
      }else if(group){
        text(s,g,name,62,29,1f,-1);
        int count=withVideo?v.participants(System.nanoTime()):0;
        text(s,g,ring?"Group call":live?(count>0?count+" on video":Dialer.duration()):"live".equals(Dialer.mode)?"Connecting...":"Calling...",62,42,.85f,SPEAK);
        int top=57;
        for(String who:Dialer.joined){
           if(top>119)break;
           if(!Profiles.draw(g,who,14,top,9))dot(g,18,top+4,3,0xff7ab5f7);
           g.text(mc().font,mc().font.plainSubstrByWidth(who,82),27,top,-1,false);top+=11;
        }
      }else{
        text(s,g,Dialer.videoCall?"Video call":ring?"Incoming call":live?"Voice call":"live".equals(Dialer.mode)?"Connecting...":"Calling...",62,31,.82f,SECONDARY);
        portrait(s,g,68);
        text(s,g,name,62,98,1f,-1);
        if(live)text(s,g,withVideo&&!v.videoError.isEmpty()?mc().font.plainSubstrByWidth(v.videoError,119):Dialer.duration(),62,114,.83f,SPEAK);
      }
    }
    if(!live){
      if(ring&&circle(s,g,x,y,91,161,16,POS,Glyph.ANSWER,group?"Join":Dialer.videoCall?"Join video":"Answer",62,group?154:140))return;
      circle(s,g,x,y,ring?33:62,161,16,NEG,Glyph.END,ring?"Decline":"Cancel",62,group?184:172);
      return;
    }
    if(prompt){
      if(!asked&&circle(s,g,x,y,39,99,11,POS,Glyph.CHECK,group?"Share":incoming?"Join":"Send",37,110))return;
      if(circle(s,g,x,y,asked?62:85,99,11,SLATE,Glyph.CANCEL,asked?"Cancel video":"Cancel",87,110))return;
    }
    if(g!=null)text(s,g,"Vol. "+Sound.volume+"%",62,138,.8f,Sound.volume>100?0xffffce66:SECONDARY);
    if(circle(s,g,x,y,24,141,9,SLATE,Glyph.LESS,"",25,140))return;
    if(circle(s,g,x,y,100,141,9,SLATE,Glyph.MORE,"",97,140))return;
    int r=on?11:13;
    if(circle(s,g,x,y,on?20:withVideo?26:38,170,r,Dialer.muted?-1:SLATE,Glyph.MIC,Dialer.muted?"Unmute":"Mute",37,162))return;
    if(on&&circle(s,g,x,y,48,170,r,-1,Glyph.OFF,"Cam off",37,184))return;
    if(withVideo&&!asked&&!incoming&&circle(s,g,x,y,on?76:62,170,r,consent&&!on?-1:SLATE,on?Glyph.FLIP:Glyph.CAMERA,on?CameraFeed.flipLabel():"Video",87,162))return;
    if(circle(s,g,x,y,on?104:withVideo?98:86,170,r,NEG,Glyph.END,group?"Leave":"End",87,184))return;
    if(g==null&&on&&group&&y<130)CameraFeed.selectTile(x,y);
 }
}

