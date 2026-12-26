package dev.pocket;

import java.nio.file.*;
import java.util.*;
import java.io.RandomAccessFile;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import static dev.pocket.PhoneScreen.*;
import static dev.pocket.Suite.*;
import static dev.pocket.Lens.*;

/** All previews are read-only. Only nine full-size tiles and five strip
 * thumbnails can be visible; keep a bounded LRU for one neighboring page. */
final class Gallery {
 static final int DARK=0xff0b0d11,FILL=0xff222831,ACCENT=0xff88bcff,MUTED=0xffb5bfcc;
 static final String[] tabs={"All","Photos","Videos"};
 static List<Path> all=List.of();
 static int filter,first;
 static boolean detail,fullscreen;
 static final LinkedHashMap<Path,Thumb> cache=new LinkedHashMap<>(24,.75f,true);
 static int serial;

 static final class Thumb {
   final Identifier key=Identifier.fromNamespaceAndPath("pocket","roll/t"+(++serial));
   final Path path;
   volatile boolean cancelled;
   boolean loaded,bad;
   String duration="";
   Thumb(Path p){path=p;io.execute(this::decode);}
   void decode(){
      if(cancelled)return;
      try{
         var image=Pictures.resize(firstFrame(path),96,80);
         int[] rgb=image.getRGB(8,0,80,80,null,0,80);
         String length="";
         if(movie(path))try(var f=new RandomAccessFile(path.toFile(),"r")){
           f.seek(48);
           int n=Integer.reverseBytes(f.readInt()),rate=Clip.rate(path);
           int sec=(n+rate-1)/rate;
           length=sec/60+":"+(sec%60<10?"0":"")+sec%60;
         }
         String label=length;
         mc().execute(()->{
           if(cancelled)return;
           duration=label;
           var t=new DynamicTexture(()->"Pocket thumbnail",80,80,false);
           var pix=t.getPixels();
           for(int i=0;i<rgb.length;i++)pix.setPixel(i%80,i/80,rgb[i]|0xff000000);
           mc().getTextureManager().register(key,t);t.upload();loaded=true;
         });
      }catch(Exception e){mc().execute(()->bad=true);}
   }
   void release(){cancelled=true;if(loaded)mc().getTextureManager().release(key);}
 }
 static void reset(){
   for(Thumb t:cache.values())t.release();
   cache.clear();all=List.of();first=filter=0;detail=fullscreen=false;
 }
 static void load(List<Path> list){all=list;select(0);}
 static boolean movie(Path path){return path.toString().endsWith(".avi");}
 static void select(int chosen){
    filter=chosen;first=0;index=0;
    files=filter==0?all:all.stream().filter(p->movie(p)==(filter==2)).toList();
    if(!files.isEmpty())move(0);
 }
 static void show(int i){detail=true;move(i-index);}
 static void back(){
   detail=false;move(0);first=Math.clamp(first,Math.max(0,index/3*3-6),index/3*3);
 }
 static void scroll(int delta){
   if(wide())return;
   if(detail){move(delta);return;}
   first=Math.clamp(first+delta*3,0,Math.max(0,(files.size()-7)/3*3));
 }
 static void swipe(int delta){
    if(detail)move(delta);
    else if(!all.isEmpty())select(Math.clamp(filter+delta,0,2));
 }
 static boolean key(int code){
    if(wide()){
      if(code==256||code==259||code==70)fullscreen=false;
      else if(code==32||code==257)toggle();
      else return code>=262&&code<=265;
      return true;
    }
    if(code==70&&detail&&video()){fullscreen=true;return true;}
    switch(code){
      case 259 -> {if(!detail)return false;back();}
      case 262 -> swipe(1);
      case 263 -> swipe(-1);
      case 264 -> scroll(1);
      case 265 -> scroll(-1);
      case 32 -> {if(!detail||!video())return false;toggle();}
      default -> {return false;}
    }
    return true;
 }
 static int strip(){return Math.clamp(index-2,0,Math.max(0,files.size()-5));}
 static int stripX(){return 62-Math.min(5,files.size())*11;}
 static void tap(PhoneScreen s,int x,int y){
   if(detail){
     if(y<45&&x<35){back();return;}
     if(y>=20&&y<45&&x>=91&&video()){fullscreen=true;return;}
     if(y>=166&&y<192&&x>=stripX()){
       int k=(x-stripX())/22;
       if(k<5&&k+strip()<files.size())show(k+strip());
     }else if(y>=45&&y<=162){
       if(y>=140&&x<40)move(-1);
       else if(y>=140&&x>84)move(1);
       else if(video())toggle();
     }
     return;
   }
   if(y>=39&&y<59&&x>=8&&x<116&&!all.isEmpty())select((x-8)/36);
   else if(y>=60&&y<168&&x>=8&&x<116){
      int i=first+(y-60)/36*3+(x-8)/36;
      if(i<files.size())show(i);
   }else if(y>=171&&y<=195){
      if(x<46){s.page=CAMERA;open(s);}
      else if(x>78&&dir!=null&&Files.isDirectory(dir))com.mojang.blaze3d.Blaze3D.openPath(dir);
   }
 }
 static void tile(PhoneScreen s,GuiGraphicsExtractor g,int i,int x,int y,int size,boolean selected){
    var path=files.get(i);
    var thumb=cache.computeIfAbsent(path,Thumb::new);
    while(cache.size()>18)cache.pollFirstEntry().getValue().release();
    if(selected)round(g,x-2,y-2,size+4,size+4,2,ACCENT);
    if(thumb.loaded)g.blit(RenderPipelines.GUI_TEXTURED,thumb.key,x,y,0f,0f,size,size,80,80,80,80);
    else{
      rect(g,x,y,size,size,FILL);
      text(s,g,thumb.bad?"!":"...",x+size/2,y+size/2-3,.75f,MUTED);
    }
    if(movie(path)&&size>=30){
       round(g,x+3,y+size-11,size-5,10,3,0xb0111722);
       for(int k=0;k<4;k++)rect(g,x+6+k,y+size-9+k,1,7-2*k,-1);
       text(s,g,thumb.duration,x+21,y+size-9,.69f,-1);
    }
 }
 static void grid(PhoneScreen s,GuiGraphicsExtractor g){
    text(s,g,"Photos",30,25,1.16f,-1);
    text(s,g,String.valueOf(files.size()),99,27,.84f,MUTED);
    round(g,8,40,108,17,8,FILL);round(g,9+36*filter,41,34,15,7,0xff4a5362);
    for(int i=0;i<3;i++)text(s,g,tabs[i],26+36*i,45,.78f,i==filter?-1:MUTED);
    for(int k=0;k<9&&k+first<files.size();k++)tile(s,g,k+first,9+(k%3)*36,60+(k/3)*36,34,false);
    if(files.size()>9){
      int rows=(files.size()+2)/3,h=Math.max(6,318/rows);
      round(g,117,60+(106-h)*(first/3)/(rows-3),2,h,1,MUTED);
    }
    if(files.isEmpty()){
      text(s,g,all.isEmpty()?note:filter==1?"No photos":"No videos",62,98,.87f,-1);
      if(!all.isEmpty()||"No shots yet".equals(note))text(s,g,"Open Camera below",62,114,.75f,MUTED);
    }
    round(g,9,174,106,19,8,FILL);
    text(s,g,"Camera",30,180,.8f,ACCENT);text(s,g,"Folder",94,180,.8f,ACCENT);
    if(files.size()>9)text(s,g,(first/3+1)+"/"+((files.size()-7)/3+1),62,180,.64f,MUTED);
 }
 static void blitPreview(GuiGraphicsExtractor g,int x,int y,int w,int h){
    var im=preview.getPixels();int sw=im.getWidth(),sh=im.getHeight();
    g.blit(RenderPipelines.GUI_TEXTURED,id,x,y,0f,0f,w,h,sw,sh,sw,sh);
 }
 static void viewer(PhoneScreen s,GuiGraphicsExtractor g){
    read();
    String name=files.get(index).getFileName().toString();
    text(s,g,"< Back",20,29,.86f,ACCENT);
    text(s,g,name.substring(0,10),66,24,.78f,-1);
    text(s,g,name.substring(11,19).replace('-',':'),66,35,.72f,MUTED);
    if(video()){round(g,96,22,20,20,8,FILL);corners(g,106,32,false);}
    else text(s,g,"PNG",106,29,.7f,MUTED);
    if(preview!=null)blitPreview(g,8,47,108,90);
    else text(s,g,note.isEmpty()?"Loading...":note,62,88,.8f,MUTED);
    text(s,g,"<",23,147,1.05f,ACCENT);text(s,g,">",101,147,1.05f,ACCENT);
    if(video()){
       round(g,41,143,42,16,7,FILL);
       text(s,g,playing?"Pause":"Play",62,147,.83f,-1);
    }else text(s,g,(index+1)+" / "+files.size(),62,148,.8f,MUTED);
    for(int k=0;k<5&&k+strip()<files.size();k++)tile(s,g,strip()+k,stripX()+k*22+2,169,18,strip()+k==index);
 }
 static boolean wide(){return fullscreen&&detail&&video();}
 static void corners(GuiGraphicsExtractor g,int x,int y,boolean inward){
    for(int dx:new int[]{-1,1})for(int dy:new int[]{-1,1}){
       int xx=x+(inward?2:6)*dx,yy=y+(inward?2:6)*dy;
       for(int i=0;i<4;i++){
          rect(g,xx+i*dx*(inward?1:-1)-1,yy-1,2,2,-1);
          rect(g,xx-1,yy+i*dy*(inward?1:-1)-1,2,2,-1);
       }
    }
 }
 static void tapWide(int x,int y){
    if(x<37&&y<37)fullscreen=false;
    else if(x>=37&&x<185||x>=185&&y>=42&&y<82)toggle();
 }
 static void drawWide(PhoneScreen s,GuiGraphicsExtractor g){
    read();
    // Recorded clips are 6:5; pillarbox rather than stretching or losing the sides.
    if(preview!=null)PhoneGlass.texture(g,id,37,0,185,124);
    else text(s,g,note.isEmpty()?"Loading...":note,111,57,.91f,MUTED);
    if(mc().gui.screen()==s){
       dot(g,18,18,11,FILL);corners(g,18,18,true);
       dot(g,203,62,12,FILL);
       if(playing){rect(g,199,57,3,10,-1);rect(g,204,57,3,10,-1);}
       else for(int i=0;i<8;i++)rect(g,200+i,57+i*5/7,1,11-2*(i*5/7),-1);
    }
 }
 static void draw(PhoneScreen s,GuiGraphicsExtractor g){
    round(g,4,4,116,214,6,DARK);
    if(detail&&!files.isEmpty())viewer(s,g);else grid(s,g);
 }
}
