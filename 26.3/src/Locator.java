package dev.pocket;
import com.google.gson.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import static dev.pocket.Suite.*;
import static dev.pocket.PhoneScreen.*;
final class Locator {
 static volatile boolean on;
 static volatile int epoch;
 static Cloud account;
 static Object world;
 static long next;
 static boolean pending;
 static String note="";
 record Pin(String name,int x,int y,int z,String dim,long until){}
 static List<Pin> pins=List.of();
 static boolean supported(){
   return Dialer.cloud!=null&&Dialer.cloud.view.has("findMy")&&Dialer.cloud.view.get("findMy").getAsBoolean();
 }

 // The only outbound location fields are the four in tick(). Seeds never enter Cloud.
 private static Object connection;
 private static final Map<String,Long> friendSeeds=new HashMap<>();
 private static Long personalSeed;
 private static final SeedAtlas atlas=new SeedAtlas();
 private static final Identifier textureId=Identifier.fromNamespaceAndPath("pocket","find/atlas");
 private static DynamicTexture texture;
 private static SeedAtlas.Frame drawn;
 private static boolean requested,editing,all;
 private static String value="",error="";
 static String focus="";
 private static int zoom=2,panX,panZ;
 private static final int CX=62,CZ=82;
 private static int step(){return 1<<zoom;}

 static void open(){
   if(connection!=mc().getConnection()){
     connection=mc().getConnection();personalSeed=null;friendSeeds.clear();releaseMap();
   }
   select("");
   if(!on){note="";if(!Dialer.connected)Dialer.connect();}
 }
 private static void releaseMap(){
   atlas.clear();drawn=null;requested=false;
   if(texture!=null){mc().getTextureManager().release(textureId);texture=null;}
 }
 static boolean mapReady(){return drawn!=null&&!drawn.failed();}
 private static void select(String name){
   focus=name;panX=panZ=0;closeEditor();
 }
 private static Pin me(){
   var m=mc();
   if(m.player==null||m.level==null)return null;
   var pos=m.player.blockPosition();
   return new Pin("",pos.getX(),pos.getY(),pos.getZ(),m.level.dimension().identifier().toString(),Long.MAX_VALUE);
 }
 private static int index(){
   for(int i=0;i<pins.size();i++)if(pins.get(i).name.equals(focus))return i+1;
   return 0;
 }
 private static Pin selected(){
   int i=index();
   return i==0?me():pins.get(i-1);
 }
 private static void prune(){
   friendSeeds.keySet().removeIf(name->pins.stream().noneMatch(p->p.name.equals(name)));
   if(!focus.isEmpty()&&index()==0){select("");releaseMap();}
 }
 private static Long seed(String who){return friendSeeds.getOrDefault(who,personalSeed);}
 private static boolean sameMap(Pin p,Pin center){
   return p!=null&&p.dim.equals(center.dim)&&Objects.equals(seed(p.name),seed(center.name));
 }
 private static int dx(Pin p,Pin center){return CX+(int)Math.round((p.x-(double)center.x-panX)/step());}
 private static int dz(Pin p,Pin center){return CZ+(int)Math.round((p.z-(double)center.z-panZ)/step());}

 static void stop(){
   on=false;epoch++;pins=List.of();pending=false;world=null;
   friendSeeds.clear();select("");releaseMap();
   Cloud c=account;account=null;note="Off";
   if(c!=null&&!c.closed)try{c.work.execute(()->{
      try{c.post("find","","","","off",0);}catch(Exception ignored){}
   });}catch(Exception ignored){}
 }

 static void tick(){
   if(connection!=null&&(mc().getConnection()!=connection||mc().level==null||mc().player==null)){
     connection=null;personalSeed=null;friendSeeds.clear();select("");releaseMap();
   }
   // Alt hands input to Minecraft without hiding this page. Keep the active
   // terrain job and texture; only a genuinely hidden page should discard them.
   if(owner==null||owner.page!=FIND||!Suite.visible(owner)){
     if(editing)closeEditor();
     if(requested)releaseMap();
   }
   if(!on)return;
   var m=mc();var c=account;long now=System.currentTimeMillis();
   if(m.level==null||m.level!=world||m.player==null||!m.player.isAlive()||m.player.isSpectator()||c!=Dialer.cloud||c.closed||!Dialer.connected){stop();return;}
   if(pins.stream().anyMatch(pin->pin.until<=now)){pins=pins.stream().filter(pin->pin.until>now).toList();prune();}
   if(pending||now<next)return;
   var pos=m.player.blockPosition();
   var data=new JsonObject();data.addProperty("x",pos.getX());data.addProperty("y",pos.getY());data.addProperty("z",pos.getZ());
   data.addProperty("dim",m.level.dimension().identifier().toString());
   int token=epoch;pending=true;next=now+8000;
   try{c.work.execute(()->{
      if(token!=epoch||!on)return;
      try{
        long sent=System.currentTimeMillis();
        if(sent-now>5000)throw new Exception();
        var result=c.post("find","","","",data.toString(),0);
        List<Pin> list=new ArrayList<>();
        for(var el:result.getAsJsonArray("pins")){
          var p=el.getAsJsonObject();list.add(new Pin(p.get("name").getAsString(),p.get("x").getAsInt(),p.get("y").getAsInt(),
             p.get("z").getAsInt(),p.get("dim").getAsString(),sent+Math.clamp(p.get("ttl").getAsLong(),0L,24000L)));
        }
        m.execute(()->{if(epoch==token){pending=false;note="";pins=list;prune();}});
      }catch(Exception e){m.execute(()->{if(epoch==token){stop();note="Sharing stopped";}});}
   });}catch(Exception e){stop();}
 }

 static void tap(int x,int y){
   if(editing){
     if(row(y,120)){if(x>=62)applySeed();else closeEditor();}
     else if(row(y,145)&&hasOwnSeed()){setSeed(null);closeEditor();}
     else if(row(y,73))all=false;
     return;
   }
   if(row(y,174)){
     if(on){stop();return;}
     if(!supported()||!Dialer.connected){Dialer.connect();note="Checking service";return;}
     account=Dialer.cloud;world=mc().level;epoch++;on=true;next=0;note="Starting...";tick();return;
   }
   if(x>=72&&y>=20&&y<38){
     if(owner!=null)owner.releaseMovement();
     editing=true;value="";all=false;error="";return;
   }
   if(y>=139&&y<173){
     int i=Math.floorMod(index()+(x<29?-1:x>=95?1:0),pins.size()+1);
     select(i==0?"":pins.get(i-1).name);return;
   }
   if(x<8||x>=116||y<39||y>=125)return;
   if(x>=97&&y<75){scroll(y<57?-1:1);return;}
   if(x<29&&y<60){select(focus);return;}
   Pin c=selected();
   if(c==null)return;
   for(Pin p:pins)if(hit(p,c,x,y)){select(p.name);return;}
   if(hit(me(),c,x,y)){select("");return;}
   panX=Math.clamp(panX+(x-CX)*step(),-30000000-c.x,30000000-c.x);
   panZ=Math.clamp(panZ+(y-CZ)*step(),-30000000-c.z,30000000-c.z);
 }
 private static boolean hit(Pin p,Pin c,int x,int y){
   return sameMap(p,c)&&Math.abs(dx(p,c)-x)<9&&Math.abs(dz(p,c)-y)<9;
 }
 static void scroll(int n){if(!editing)zoom=Math.clamp(zoom+n,0,5);}

 private static boolean hasOwnSeed(){return focus.isEmpty()?personalSeed!=null:friendSeeds.containsKey(focus);}
 private static void setSeed(Long seed){
   if(focus.isEmpty())personalSeed=seed;
   else if(seed==null)friendSeeds.remove(focus);
   else friendSeeds.put(focus,seed);
   releaseMap();
 }
 private static void closeEditor(){editing=false;value="";all=false;error="";}
 private static void applySeed(){
   try{setSeed(SeedAtlas.parse(value));closeEditor();}
   catch(NumberFormatException ex){error="Outside signed 64-bit range";}
   catch(IllegalArgumentException ex){error="Enter a seed first";}
 }
 static void insert(String str){
   if(!editing||str==null)return;
   String addition=str.equals(" ")?" ":str.stripTrailing();
   if(addition.chars().anyMatch(Character::isISOControl)){error="Use a single line";return;}
   if((all?0:value.length())+addition.length()>64){error="64 characters maximum";return;}
   value=(all?"":value)+addition;all=false;error="";
 }
 static boolean wantsText(){return editing;}
 static boolean typed(CharacterEvent e){
   if(!editing)return false;
   if(e.isAllowedChatCharacter())insert(e.codepointAsString());
   return true;
 }
 static boolean key(KeyEvent e){
   if(!editing)return false;
   int k=Keys.code(e);
   if(e.hasControlDown()&&k==86)insert(mc().keyboardHandler.getClipboard());
   else if(e.hasControlDown()&&k==65)all=true;
   else if(k==256)closeEditor();
   else if(k==257||k==335)applySeed();
   else if(k==259||k==261){
     value=all||value.isEmpty()?"":value.substring(0,value.offsetByCodePoints(value.length(),-1));
     all=false;error="";
   }
   return true;
 }

 private static void drawEditor(PhoneScreen s,GuiGraphicsExtractor g){
   page(s,g,"World seed",false);
   round(g,8,45,108,124,9,-1);
   String who=focus.isEmpty()?"My world":focus+"'s world";
   text(s,g,s.messages.fit(who,114),62,52,.86f,INK);
   text(s,g,"Only on this device",62,63,.71f,GRAY);
   round(g,13,73,98,17,5,all?0xffbad7ff:0xffeaf0fb);
   String shown=value.isEmpty()?"Type or paste seed":value;
   text(s,g,s.messages.fit(shown,128),62,78,.7f,value.isEmpty()?GRAY:BLUE);
   text(s,g,error.isEmpty()?"Number or text":error,62,94,.62f,error.isEmpty()?GRAY:RED);
   text(s,g,"Cleared on disconnect",62,105,.68f,GRAY);
   btn(s,g,"Cancel",13,120,47,GRAY);btn(s,g,"Map",64,120,47,BLUE);
   String help=focus.isEmpty()?"Clear seed":personalSeed==null?"Clear override":"Use my seed";
   if(hasOwnSeed())btn(s,g,help,13,145,98,MINT);
   else text(s,g,!focus.isEmpty()&&personalSeed!=null?"Using your seed":"No seed set",62,150,.7f,GRAY);
   text(s,g,"Vanilla terrain estimate",62,174,.72f,INK);
   text(s,g,"Servers may differ.",62,185,.68f,GRAY);
   text(s,g,"Builds and edits not shown.",62,195,.66f,GRAY);
 }

 private static void upload(SeedAtlas.Frame frame){
   if(texture==null){
     texture=new DynamicTexture(()->"Pocket terrain",SeedAtlas.W,SeedAtlas.H,false);
     mc().getTextureManager().register(textureId,texture);
   }
   var pixels=texture.getPixels();
   for(int z=0;z<SeedAtlas.H;z++)for(int x=0;x<SeedAtlas.W;x++)
       pixels.setPixel(x,z,frame.colors()[x+z*SeedAtlas.W]);
   texture.upload();drawn=frame;
 }
 private static String label(String key){
   String name=key.replace("minecraft:","").replace('_',' ');
   if(name.equals("the nether"))return "Nether";
   if(name.equals("the end"))return "End";
   return name.isBlank()?"Unknown":Character.toUpperCase(name.charAt(0))+name.substring(1);
 }
 private static void marker(PhoneScreen s,GuiGraphicsExtractor g,Pin p,Pin c){
   if(!sameMap(p,c))return;
   int x=dx(p,c),y=dz(p,c);
   if(x<16||x>108||y<47||y>117)return;
   boolean self=p.name.isEmpty(),picked=p.name.equals(focus);
   int color=self?BLUE:0xff744dc9;
   if(picked)dot(g,x,y,8,self?0x602767ef:0x60744dc9);
   dot(g,x,y+1,6,0x44102344);dot(g,x,y,6,-1);dot(g,x,y,5,color);
   if(!self)text(s,g,p.name.substring(0,1).toUpperCase(Locale.ROOT),x,y-3,.7f,-1);
   else dot(g,x,y,2,-1);
 }
 private static String drawMap(PhoneScreen s,GuiGraphicsExtractor g,Pin c){
   int x=c.x+panX,z=c.z+panZ,scale=step();
   Long seed=seed(focus);
   SeedAtlas.Frame frame=null;
   boolean normal=SeedAtlas.supported(c.dim);
   if(seed!=null&&normal){
     requested=true;
     frame=atlas.request(SeedAtlas.View.at(seed,c.dim,scale,x,c.y,z));
   }else if(requested)releaseMap();
   String title;
   if(frame!=null&&!frame.failed()){
     if(drawn!=frame)upload(frame);
     var view=frame.view();
     g.blit(RenderPipelines.GUI_TEXTURED,textureId,8,39,view.u(x)-54f,view.v(z)-43f,
            108,86,108,86,SeedAtlas.W,SeedAtlas.H);
     title=label(frame.biome(x,z))+(frame.refined()?"":" ...");
   }else{
     drawn=null;
     rect(g,8,39,108,86,0xffdde7f1);
     for(int i=8+Math.floorMod(CX-8-Math.floorDiv(x,scale),16);i<116;i+=16)
        rect(g,i,39,1,86,0xffc5d4e4);
     for(int j=39+Math.floorMod(CZ-39-Math.floorDiv(z,scale),16);j<125;j+=16)
        rect(g,8,j,108,1,0xffc5d4e4);
     title=!normal?"Custom dimension":seed==null?"Add a seed for terrain":
           frame!=null?"Terrain unavailable":"Mapping terrain...";
   }
   if(!focus.isEmpty())marker(s,g,me(),c);
   for(Pin p:pins)if(!p.name.equals(focus))marker(s,g,p,c);
   marker(s,g,c,c);
   if(panX!=0||panZ!=0){
     rect(g,CX-3,CZ,7,1,INK);rect(g,CX,CZ-3,1,7,INK);
     rect(g,CX-1,CZ,3,1,-1);rect(g,CX,CZ-1,1,3,-1);
   }
   // North up, tap the compass or the person's card to return to their pin.
   dot(g,19,50,8,-1);
   if(panX!=0||panZ!=0){dot(g,19,50,5,BLUE);dot(g,19,50,4,-1);dot(g,19,50,2,BLUE);}
   else text(s,g,"N",19,46,.86f,INK);
   round(g,99,42,14,31,6,-1);
   rect(g,101,57,10,1,0xffdae0ec);
   rect(g,102,49,8,1,zoom>0?BLUE:GRAY);rect(g,106,46,1,7,zoom>0?BLUE:GRAY);
   rect(g,102,65,8,1,zoom<5?BLUE:GRAY);
   round(g,11,110,26,13,4,0xdaffffff);
   text(s,g,(16*scale)+" b",24,112,.58f,INK);
   rect(g,16,119,16,1,INK);rect(g,16,117,1,3,INK);rect(g,31,117,1,3,INK);
   if(!on||panX!=0||panZ!=0){
     String coords=x+"   "+z;
     round(g,31,42,62,11,4,0xdaffffff);
     text(s,g,coords,62,45,coords.length()>15?.48f:.60f,INK);
   }
   if(seed!=null&&normal&&mapReady()){
     String badge=SeedAtlas.NETHER.equals(c.dim)?"Y "+frame.view().layer()+" est.":"Vanilla est.";
     round(g,68,112,45,10,4,0xdaffffff);
     text(s,g,badge,90,114,.61f,INK);
   }
   return title;
 }
 static void draw(PhoneScreen s,GuiGraphicsExtractor g){
   // Keep an unfinished seed draft private and show the moving map on the HUD.
   if(editing&&mc().gui.screen()==s){drawEditor(s,g);return;}
   page(s,g,"",false);
   dot(g,17,29,7,0xffb0e9cf);dot(g,17,29,5,MINT);dot(g,17,29,3,-1);dot(g,17,29,2,BLUE);
   text(s,g,"Find My",47,25,1.02f,INK);
   round(g,75,22,40,14,7,0xffdce9ff);
   text(s,g,seed(focus)==null?"+ Seed":"Seed",95,26,.78f,BLUE);
   Pin c=selected();
   if(c==null){text(s,g,"No location",62,78,.8f,GRAY);return;}
   String name=drawMap(s,g,c);
   text(s,g,s.messages.fit(name,136),62,128,.76f,INK);
   round(g,8,138,108,33,7,-1);
   if(!on){
     text(s,g,"Share XYZ + dimension",62,141,.74f,INK);
     text(s,g,"With opt-in friends only",62,151,.68f,GRAY);
     text(s,g,"Until stopped or world exit",62,161,.65f,GRAY);
   }else{
     if(!pins.isEmpty()){
       dot(g,18,154,7,0xffe7effe);dot(g,106,154,7,0xffe7effe);
       text(s,g,"<",18,150,.9f,BLUE);text(s,g,">",106,150,.9f,BLUE);
     }
     String who=focus.isEmpty()?"Me":focus;
     String coords=c.x+"  "+c.y+"  "+c.z;
     text(s,g,s.messages.fit(who+" / "+label(c.dim),102),62,141,.72f,INK);
     text(s,g,s.messages.fit(coords,124),62,151,.6f,BLUE);
     String status=focus.isEmpty()?pins.isEmpty()?"No friends sharing":pins.size()==1?"1 friend sharing":pins.size()+" friends sharing":
       personalSeed!=null&&!friendSeeds.containsKey(focus)?"Same seed assumed":"Server unverified";
     text(s,g,status,62,161,.62f,GRAY);
   }
   btn(s,g,on?"Stop sharing":supported()?"Start sharing":"Check service",10,174,104,on?RED:BLUE);
   String updates=focus.isEmpty()&&!pins.isEmpty()?"Servers may differ":"Updates every 8s";
   String status=on?note.isEmpty()?updates:note:
     !Dialer.connected?"Connecting...":!supported()?"Update Worker":!note.isEmpty()?note:"Location is off";
   text(s,g,status,62,195,.71f,GRAY);
 }
}
