package dev.pocket;
import java.nio.file.*;
import java.time.*;
import java.time.format.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import static dev.pocket.PhoneScreen.*;
import static dev.pocket.Suite.*;
final class Lens {
 static final ExecutorService io=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Pocket Photos").factory());
 static final Identifier id=Identifier.fromNamespaceAndPath("pocket","roll/preview");
 static final CameraType[] modes={CameraType.FIRST_PERSON,CameraType.THIRD_PERSON_FRONT,CameraType.THIRD_PERSON_BACK};
 static final String[] labels={"First person","Side selfie","Third person"};
 static CameraType saved;
 static int mode,version,index,angle;
 static void syncView(){
    if(!active()||CameraFeed.showing())return;
    CameraType actual=mc().options.getCameraType();
    if(actual==modes[mode])return;
    mode=actual.isFirstPerson()?0:actual==CameraType.THIRD_PERSON_FRONT?1:2;
    angle++;next=0;clear();note=recording?"Recording":labels[mode];
 }
 static long next,start,play;
 static boolean pending,shot,recording,reading,playing,videoMode;
 static final Semaphore slots=new Semaphore(4);
 static Playback playback;
 static Clip clip;
 static GpuBuffer buffer;
 static DynamicTexture preview;
 static List<Path> files=List.of();
 static Path dir;
 static String note="";
 static boolean active(){return saved!=null;}
 static void view(CameraType t){
   var m=mc();m.options.setCameraType(t);
   if(m.level!=null){m.gameRenderer.checkEntityPostEffect(t.isFirstPerson()?m.getCameraEntity():null);m.levelRenderer.needsUpdate();}
 }
 static void open(PhoneScreen s){
   close();if(CameraFeed.showing()){s.page=0;return;}
   saved=mc().options.getCameraType();mode=0;view(modes[mode]);dir=folder().resolve("Camera Roll");
   videoMode=false;note="Swipe for video";next=0;
 }
 static void clear(){
    if(preview!=null){mc().getTextureManager().release(id);preview=null;}
 }
 static void release(){if(!pending&&buffer!=null){buffer.close();buffer=null;}}
 static void close(){
    if(!active()&&dir==null)return;
    version++;stop();shot=false;playing=false;playback=null;clear();release();
    if(saved!=null&&!CameraFeed.showing())view(saved);
    saved=null;dir=null;files=List.of();Gallery.reset();
 }
 static boolean allowed(){
   var m=mc();return active()&&owner!=null&&owner.page==CAMERA&&PocketClient.raised()&&m.isWindowActive()&&
    m.level!=null&&m.player!=null&&!m.options.hideGui&&m.getOverlay()==null&&!m.isPaused()&&!CameraFeed.showing();
 }
 static void tick(){
   if(active()){
      if(!allowed()){stop();shot=false;}
      if(recording&&System.nanoTime()-start>=120_000_000_000L)stop();
      syncView();
   }
 }
 static Path name(String suffix){return dir.resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS"))+suffix);}
 static void record(){
    if(recording){stop();return;}
    if(!allowed())return;
    start=System.nanoTime();next=0;recording=true;note="Recording";Path path=name(".avi");int v=version;
    io.execute(()->{try{Files.createDirectories(path.getParent());clip=new Clip(path);}
       catch(Exception e){mc().execute(()->{if(v==version){recording=false;note="Can't record";}});}});
 }
 static void stop(){
   if(!recording)return;
   recording=false;note="Saving...";int v=version;
   io.execute(()->{
     var movie=clip;clip=null;
     try{if(movie==null)throw new java.io.IOException();movie.close();
        mc().execute(()->{if(v==version)note="Video saved";});
     }catch(Exception bad){mc().execute(()->{if(v==version)note="Clip save failed";});}
   });
 }
 static void upload(int[] rgb,int w,int h){
   // Feed the gallery native clip pixels. The live camera and still thumbnails
   // retain the small preview texture to avoid extra GPU work during capture.
   boolean clipFrame=!active()&&w==Clip.W&&h==Clip.H&&video();
   int pw=clipFrame?w:240,ph=clipFrame?h:200;
   if(preview!=null&&(preview.getPixels().getWidth()!=pw||preview.getPixels().getHeight()!=ph))clear();
   if(preview==null){
      preview=new DynamicTexture(()->"Pocket studio",pw,ph,false);
      mc().getTextureManager().register(id,preview);
   }
   var im=preview.getPixels();
   for(int y=0;y<ph;y++)for(int x=0;x<pw;x++)im.setPixel(x,y,0xff000000|rgb[clipFrame?y*w+x:(y*h/ph)*w+x*w/pw]);
   preview.upload();
 }
 static void frame(int[] pixels,int w,long now){
   int h=w*5/6;upload(pixels,w,h);
   if(!shot&&!recording||!slots.tryAcquire())return;
   boolean still=shot,video=recording;shot=false;
   int t=(int)((now-start)*Clip.FPS/1_000_000_000L),v=version;
   Path file=still?name(".png"):null;
   io.execute(()->{
     try{
       var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
       System.arraycopy(pixels,0,((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData(),0,w*h);
       if(video&&clip!=null)clip.frame(image,Math.max(0,t));
       if(still){
          Files.createDirectories(file.getParent());
          try(var out=Files.newOutputStream(file,StandardOpenOption.CREATE_NEW)){
            if(!ImageIO.write(image,"png",out))throw new java.io.IOException();
          }
          mc().execute(()->{if(v==version)note="Photo saved";});
       }
     }catch(Exception e){mc().execute(()->{if(version==v){stop();note="Write failed";}});}
     finally{slots.release();}
   });
 }
 static void capture(){
   long now=System.nanoTime();
   syncView();
   if(pending||!allowed()||now<next&&!shot)return;
   var target=mc().getMainRenderTarget();var src=target.getColorTexture();
   int w=target.width,h=target.height;
   if(src==null||w<64||h<64||src.getFormat().pixelSize()!=4){note="Unsupported view";return;}
   int unit=(int)(Math.min(w/6.,h/5.)*(mode==1?.62:1.0)),cw=unit*6,ch=unit*5;
   int left=Math.max(0,(w-cw)/2-(mode==1?cw/5:0)),top=(h-ch)/2-(mode==1?ch/16:0);
   int v=version,viewId=angle;
   // Align with the recording clock so render frame delays don't accumulate.
   long slot=(now-start)*Clip.FPS/1_000_000_000L;
   next=recording?start+((slot+1)*1_000_000_000L+Clip.FPS-1)/Clip.FPS:now+65_000_000L;
   try{
      var device=RenderSystem.getDevice();var cmd=device.createCommandEncoder();
      if(buffer==null||buffer.size()!=4L*w*h){release();buffer=device.createBuffer(()->"Pocket roll",9,4L*w*h);}
      pending=true;
      cmd.copyTextureToBuffer(src,buffer,0L,()->{
        try{
          if(v!=version||viewId!=angle||mc().options.getCameraType()!=modes[mode]||!allowed()||recording&&now<start)return;
          try(var mapped=cmd.mapBuffer(buffer,true,false)){
            int size=recording?Clip.W:shot?1200:240;
            frame(Pictures.sample(mapped.data(),cw,ch,size),size,now);
          }
        }catch(RuntimeException e){stop();note="Capture error";}
        finally{pending=false;if(!active())release();}
      },0,left,top,cw,ch);
   }catch(RuntimeException e){pending=false;release();stop();note="Camera error";}
 }
 static void roll(){
    close();Path path=dir=folder().resolve("Camera Roll");index=0;note="Loading...";
    int v=version;
    io.execute(()->{
      try{Files.createDirectories(path);
       try(var list=Files.list(path)){
         var result=list.filter(f->Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS)&&f.getFileName().toString().matches("[0-9_-]{23}[.](png|avi)")).sorted(Comparator.reverseOrder()).toList();
         mc().execute(()->{if(v==version){note="No shots yet";Gallery.load(result);}});
       }
      }catch(Exception e){mc().execute(()->{if(v==version)note="Can't open roll";});}
    });
 }
 static boolean video(){return !files.isEmpty()&&files.get(index).toString().endsWith(".avi");}
 static void move(int n){
   if(files.isEmpty())return;
   version++;playing=false;playback=null;index=Math.floorMod(index+n,files.size());clear();next=0;note="";
 }
 static final class Playback {
   final Path file;
   final ArrayBlockingQueue<int[]> ready=new ArrayBlockingQueue<>(6);
   volatile boolean busy,failed;
   volatile int fps;
   int decoded,shown=-1;
   Playback(Path file){this.file=file;}
   void fill(){
     if(busy||failed||ready.remainingCapacity()==0)return;
     busy=true;
     io.execute(()->{
       try{
         if(fps==0)fps=Clip.rate(file);
         int count=ready.remainingCapacity();
         for(int i=0;i<count;i++){
           var image=Clip.read(file,decoded++);
           ready.add(image.getRGB(0,0,Clip.W,Clip.H,null,0,Clip.W));
         }
       }catch(Exception e){failed=true;}
       finally{busy=false;}
     });
   }
   void draw(){
     if(failed){playing=false;note="Can't read file";return;}
     if(shown<0&&ready.size()<3){fill();return;}
     long now=System.nanoTime();
     if(shown<0)play=now;
     int due=(int)((now-play)*fps/1_000_000_000L);
     int[] latest=null;
     while(shown<due){
       int[] frame=ready.poll();
       if(frame==null){play=now-shown*1_000_000_000L/fps;break;}
       latest=frame;shown++;
     }
     if(latest!=null)upload(latest,Clip.W,Clip.H);
     fill();
   }
 }
 static BufferedImage firstFrame(Path path)throws java.io.IOException{
   if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))throw new java.io.IOException("Missing media");
   if(path.toString().endsWith(".avi"))return Clip.read(path,0);
   try(var data=ImageIO.createImageInputStream(path.toFile())){
     var decoder=ImageIO.getImageReadersByFormatName("png").next();
     try{
       decoder.setInput(data);
       if(decoder.getWidth(0)>1200||decoder.getHeight(0)>1000)throw new java.io.IOException();
       return decoder.read(0);
     }finally{decoder.dispose();}
   }
 }
 static void read(){
   if(playing&&playback!=null){playback.draw();return;}
   if(reading||files.isEmpty()||System.nanoTime()<next)return;
   int v=version;Path path=files.get(index);
   next=Long.MAX_VALUE;reading=true;
   io.execute(()->{
     try{
       var image=firstFrame(path);
       var frame=path.toString().endsWith(".avi")?image:Pictures.resize(image,240,200);
       int w=frame.getWidth(),h=frame.getHeight();int[] rgb=frame.getRGB(0,0,w,h,null,0,w);
       mc().execute(()->{reading=false;if(version==v)upload(rgb,w,h);});
     }catch(Exception e){mc().execute(()->{reading=false;if(version==v){note="Can't read file";playing=false;next=Long.MAX_VALUE;}});}
   });
 }
 static void toggle(){
   if(!video())return;
   version++;playing=!playing;next=Long.MAX_VALUE;
   if(playing){
     if(playback==null||playback.failed)playback=new Playback(files.get(index));
     else if(playback.shown>=0)play=System.nanoTime()-playback.shown*1_000_000_000L/playback.fps;
     note="";
   }
 }
 static void selectMode(boolean movie){
   if(recording||shot||videoMode==movie)return;
   videoMode=movie;note=movie?"Tap to record":"Tap shutter";
 }
 static void swipe(PhoneScreen s,double dx){
   if(s.page==CAMERA)selectMode(dx<0);
   else Gallery.swipe(dx<0?1:-1);
 }
 static void tap(PhoneScreen s,int x,int y){
   if(s.page==ROLL){Gallery.tap(s,x,y);return;}
   if(!active()){open(s);return;}
   if(y>=128&&y<150){selectMode(x>=62);return;}
   if(CallUI.hit(x,y,62,168,16)){
     if(videoMode)record();
     else if(allowed()){shot=true;note="Saving...";}
   }else if(CallUI.hit(x,y,102,168,12)){
     view(modes[(mode+1)%3]);syncView();
   }else if(!recording&&!shot&&CallUI.hit(x,y,22,168,13)){
     s.page=ROLL;roll();
   }
 }
 static void draw(PhoneScreen s,GuiGraphics g){
   if(s.page==ROLL){Gallery.draw(s,g);return;}
   round(g,4,4,116,214,6,0xff090a0d);
   if(recording){
      long sec=(System.nanoTime()-start)/1_000_000_000L;
      round(g,37,22,50,12,5,0xffc92f3d);
      dot(g,45,28,2,-1);text(s,g,String.format(java.util.Locale.ROOT,"%02d:%02d",sec/60,sec%60),66,24,.84f,-1);
   }else text(s,g,active()?labels[mode]:"Tap to reopen",62,24,.85f,-1);
   rect(g,8,36,108,90,0xff161920);
   if(preview!=null)g.blit(RenderPipelines.GUI_TEXTURED,id,8,36,0f,0f,108,90,240,200,240,200);
   else text(s,g,"Preparing...",62,77,.8f,-1);
   int active=0xffffd55b,off=0xffbdc2c9;
   text(s,g,"PHOTO",40,133,.84f,!videoMode?active:recording?GRAY:off);
   text(s,g,"VIDEO",84,133,.84f,videoMode?active:off);
   round(g,videoMode?78:34,144,12,2,1,active);
   dot(g,62,168,16,-1);dot(g,62,168,14,0xff090a0d);
   if(recording)round(g,55,161,14,14,3,0xffff453a);
   else dot(g,62,168,12,videoMode?0xffff453a:-1);
   dot(g,102,168,11,0xff33363d);CallUI.symbol(g,102,168,CallUI.Glyph.FLIP,-1,0xff33363d);
   if(!recording){
     round(g,12,158,20,20,5,0xffc2d8f4);round(g,13,159,18,18,4,0xff304967);dot(g,26,164,2,0xffffdf72);
     for(int i=0;i<14;i++){int h=Math.max(8-Math.abs(4-i),5-Math.abs(10-i));rect(g,15+i,175-h,1,h,0xff97dab9);}
   }
   text(s,g,note,62,189,.71f,recording?0xffff8385:off);
 }
}
