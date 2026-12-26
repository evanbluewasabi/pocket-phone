package dev.pocket;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import static dev.pocket.PhoneScreen.*;
import static dev.pocket.Suite.*;
final class Pod {
 static NowPlaying media;
 static void open(){
   close();media=new NowPlaying();
   if(!(System.getProperty("fabric.client.gametest")!=null&&Boolean.getBoolean("pocket.music.fixture")))
     Thread.ofPlatform().daemon().name("Pocket Music").start(media::run);
 }
 static final net.minecraft.resources.Identifier artId=net.minecraft.resources.Identifier.fromNamespaceAndPath("pocket","music/cover");
 static int[] shown;
 static void close(){if(media!=null){media.close();media=null;}release();}
 static void release(){if(shown!=null){mc().getTextureManager().release(artId);shown=null;}}
 static void art(GuiGraphicsExtractor g,int[] pixels){
   if(shown!=pixels){
     release();
     if(pixels!=null){
       var tex=new net.minecraft.client.renderer.texture.DynamicTexture(()->"Music cover",128,128,false);
       var im=tex.getPixels();
       for(int i=0;i<128*128;i++)im.setPixel(i%128,i/128,pixels[i]|0xff000000);
       mc().getTextureManager().register(artId,tex);tex.upload();shown=pixels;
     }
   }
   if(shown!=null)g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,artId,38,30,0f,0f,48,48,48,48);
   else defaultArt(g,38,30,48);
 }
 // Reuse the pixelated Now Playing placeholder on the launcher.
 static void defaultArt(GuiGraphicsExtractor g,int x,int y,int size){
   g.pose().pushMatrix().translate(x,y).scale(size/48f);
   try{
     round(g,0,0,48,48,9,0xffec325e);
     for(int i=0;i<16;i++)rect(g,16+i,15-i/4,1,5,-1);
     rect(g,16,16,3,17,-1);rect(g,29,13,3,17,-1);
     round(g,10,29,9,7,3,-1);round(g,23,26,9,7,3,-1);
   }finally{g.pose().popMatrix();}
 }
 static void triangle(GuiGraphicsExtractor g,int x,int y,int dir){
   for(int i=0;i<5;i++)rect(g,x+dir*i,y-3+i*3/4,1,7-2*(i*3/4),INK);
 }
 static String time(long ms){long t=ms/1000;return t/60+":"+(t%60<10?"0":"")+t%60;}
 static String fit(String str){
   var font=mc().font;
   return font.width(str)<=116?str:font.plainSubstrByWidth(str,105)+"...";
 }
 static void draw(PhoneScreen s,GuiGraphicsExtractor g){
   round(g,4,4,116,214,6,NIGHT);
   round(g,5,21,114,182,8,0xffdce1e9);
   round(g,9,24,106,105,5,INK);
   round(g,11,26,102,101,4,0xfff8fbff);
   if(media==null)return;
   var t=media.state;
   art(g,media.cover);
   text(s,g,fit(t.title().isBlank()?"Untitled":t.title()),62,82,.81f,INK);
   text(s,g,fit(media.unsupported>System.currentTimeMillis()?"Control unavailable":t.artist()),62,93,.72f,GRAY);
   round(g,18,105,88,4,2,0xffced8e7);
   int fill=t.duration()>0?(int)Math.min(88,88.0*t.pos()/t.duration()):0;
   if(fill>0)rect(g,18,105,fill,4,BLUE);
   dot(g,18+fill,107,3,BLUE);
   text(s,g,time(t.pos()),31,114,.72f,GRAY);
   text(s,g,t.duration()>0?time(t.duration()):"--:--",93,114,.72f,GRAY);
   dot(g,62,166,34,0xffa4afc0);dot(g,62,165,33,-1);
   dot(g,62,165,13,0xffa4afc0);dot(g,62,165,12,0xffdce1e9);
   text(s,g,"MENU",62,139,.68f,GRAY);
   for(int d:new int[]{-1,1}){
     triangle(g,62+d*18,165,d);triangle(g,62+d*24,165,d);
     triangle(g,62+d*7,186,d);rect(g,62+d*13,183,2,7,INK);
   }
   if(t.playing()){rect(g,58,161,3,8,INK);rect(g,63,161,3,8,INK);}
   else triangle(g,60,165,1);
 }
 static void tap(PhoneScreen s,int x,int y){
   if(media==null)return;
   int dx=x-62,dy=y-165,r=dx*dx+dy*dy;
   if(y>=101&&y<=112&&x>=14&&x<=110)media.commands.offer(""+Math.clamp((x-18)*100/88,0,100));
   else if(r<=34*34){
     if(r<=13*13)media.commands.offer("toggle");
     else if(Math.abs(dx)>Math.abs(dy))media.commands.offer(dx<0?"back":"forward");
     else if(dy>0)media.commands.offer(dx<0?"prev":"next");
     else {s.page=0;close();}
   }
 }
}
