package dev.pocket;
import java.util.*;
import java.util.zip.*;
import java.nio.file.*;
import java.awt.image.BufferedImage;
public class Checks {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
   try(var input=new ZipFile(args[0]);var output=new ZipFile(args[1])){
    int unchanged=0,classes=0;
    var web=Set.of("PocketPhoneWeb.exe","Microsoft.Web.WebView2.Core.dll","WebView2Loader.dll","LICENSE.txt","NOTICE.txt");
    for(String name:web){
      var entry=output.getEntry("webview2/"+name);
      check(entry!=null&&entry.getSize()>0&&Arrays.equals(output.getInputStream(entry).readAllBytes(),Files.readAllBytes(Path.of("browser","webview2",name))));
    }
    check(output.stream().filter(e->e.getName().startsWith("webview2/")).count()==web.size());
    System.out.println("PASS helper, WebView2 libraries and bundled notices match build inputs");
    var screen=new String(output.getInputStream(output.getEntry("dev/pocket/PhoneScreen.class")).readAllBytes(),java.nio.charset.StandardCharsets.ISO_8859_1);
    var suite=new String(output.getInputStream(output.getEntry("dev/pocket/Suite.class")).readAllBytes(),java.nio.charset.StandardCharsets.ISO_8859_1);
    check(screen.contains("widePress")&&suite.contains("landscape")&&suite.contains("drawWide"));
    check(!screen.contains("net/minecraft/class_490")&&!suite.contains("net/minecraft/class_490"));
     check(!suite.contains("dev/pocket/Memo")&&output.getEntry("dev/pocket/Memo.class")==null);
    check(screen.contains("raisedPortraitSleeve")&&suite.contains("HudClearance"));
    System.out.println("PASS landscape and clearance hooks, no decorative player render hook");
    for(var e:input.stream().toList()){
      String name=e.getName();
      if(Arrays.equals(input.getInputStream(e).readAllBytes(),output.getInputStream(output.getEntry(name)).readAllBytes()))unchanged++;
      else if(!name.matches("dev/pocket/(PocketClient|PhoneScreen|Sound|Dialer|Cloud|(CameraFeed|Video(Rate)?)([$][^/]*)?|mixin/PlayerRenderMixin)[.]class|fabric[.]mod[.]json|pocket[.]mixins[.]json"))throw new Exception(name);
    }
    for(var e:output.stream().toList())if(e.getName().endsWith(".class")){
      Class<?> c=Class.forName(e.getName().replace('/','.').replace(".class",""),false,Checks.class.getClassLoader());
      c.getDeclaredMethods();c.getDeclaredConstructors();classes++;
    }
    System.out.println("PASS "+classes+" classes, "+unchanged+" unchanged entries");
   }
   var dir=Files.createTempDirectory(Path.of("."),"test-media-");
   var file=dir.resolve("sample.avi");
   var image=new BufferedImage(Clip.W,Clip.H,BufferedImage.TYPE_INT_RGB);
   try(var clip=new Clip(file)){
     for(int i=0;i<40;i++){
       var g=image.createGraphics();g.setColor(new java.awt.Color(i*5,100,50));g.fillRect(0,0,768,640);g.dispose();
       clip.frame(image,i);
     }
   }
   for(int i=0;i<80;i++)check(Math.abs((Clip.read(file,i).getRGB(0,0)>>16&255)-(i%40)*5)<5);
   check(Clip.rate(file)==30);
   if(args.length>2){
     Path legacy=Path.of(args[2]);check(Clip.rate(legacy)==20);
     long begin=System.nanoTime();
     for(int i=0;i<450;i++)check(Clip.read(legacy,i).getWidth()==Clip.W);
     System.out.println("PASS 450 legacy frames, 20 FPS, decode ms "+(System.nanoTime()-begin)/1000000);
   }
   System.out.println("PASS AVI encoding, indexing, looping");
   Arcade.start(1);Arcade.hand[0]=0;Arrays.fill(Arcade.board,0,7,1);Arcade.place(7,0);check(Arcade.score==13&&Arcade.board[7]==0);
   Arcade.start(2);Arcade.gates.clear();Arcade.gates.add(new Arcade.Gate(1,2,.13));Arcade.update(.05);check(Arcade.over);
   Arcade.start(2);Arcade.gates.clear();Arcade.gates.add(new Arcade.Gate(1,1,.13));Arcade.jump=.3;Arcade.update(.05);check(!Arcade.over);
   Arcade.start(3);Arcade.food=78;Arcade.update(.25);check(Arcade.snake.size()==4&&Arcade.score==1);
   Arcade.start(4);for(int i=0;i<16;i++)if(Arcade.cards[i]!=0){Arcade.pick(i);for(int j=i+1;j<16;j++)if(Arcade.cards[j]==Arcade.cards[i]){Arcade.pick(j);break;}Arcade.hide=0;Arcade.update(.1);}
   check(Arcade.over&&Arcade.score==80);System.out.println("PASS shapes, lanes, jump, snake growth, memory win");
 }
}
