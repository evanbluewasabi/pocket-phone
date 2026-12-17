import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.security.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import static org.objectweb.asm.Opcodes.*;
class Patch {
 static String p="dev/pocket/";
 static MethodInsnNode hook(String f,String sig){return new MethodInsnNode(INVOKESTATIC,p+"Suite",f,sig,false);}
 static int hits;
 static byte[] edit(byte[] data) {
   var r=new ClassReader(data);var c=new ClassNode();r.accept(c,0);
   for(var m:c.methods){
    LauncherPatch.edit(c,m);CallPatch.edit(c,m);var code=m.instructions;
    if(c.name.endsWith("/PlayerRenderMixin")&&m.name.equals("pocket$equip")){
      for(var i:code.toArray())if(i instanceof MethodInsnNode n&&n.owner.equals(p+"PocketClient")&&n.name.equals("raised")){
        code.insertBefore(n,new VarInsnNode(ALOAD,2));
        code.set(n,hook("equip","(Lnet/minecraft/class_10055;)Z"));hits++;
      }
    }
    if(c.name.endsWith("/PhoneScreen")){
     if(m.name.equals("sleeve")&&m.desc.equals("(Lnet/minecraft/class_332;)V")){
       var list=new InsnList();var stock=new LabelNode();
       list.add(new VarInsnNode(ALOAD,0));list.add(new VarInsnNode(ALOAD,1));list.add(new VarInsnNode(ALOAD,0));
       list.add(new FieldInsnNode(GETFIELD,c.name,"pose","Lorg/joml/Matrix3x2f;"));
       list.add(hook("raisedPortraitSleeve","(Ldev/pocket/PhoneScreen;Lnet/minecraft/class_332;Lorg/joml/Matrix3x2f;)Z"));
       list.add(new JumpInsnNode(IFEQ,stock));list.add(new InsnNode(RETURN));
       list.add(stock);list.add(new FrameNode(F_SAME,0,null,0,null));code.insert(list);hits++;
     }
     // Escape releases interaction just like Left Alt. The explicit J binding still puts the phone away.
     if(m.name.equals("method_25419"))for(var i:code.toArray())
       if(i instanceof MethodInsnNode n&&n.owner.equals(c.name)&&n.name.equals("putAway")){
         n.name="releaseCursor";hits++;
       }
     // Stop forwarding web input before Minecraft reclaims the keyboard and mouse.
     if(m.name.equals("method_25432")){
       var list=new InsnList();list.add(new VarInsnNode(ALOAD,0));
       list.add(hook("blur","(Ldev/pocket/PhoneScreen;)V"));code.insert(list);hits++;
     }
     if(m.name.equals("local"))for(var i:code.toArray())
       if(i instanceof MethodInsnNode n&&n.owner.equals("org/joml/Vector2f")&&n.name.equals("floor")){
         code.insertBefore(i,new VarInsnNode(ALOAD,0));
         code.set(i,hook("coordinates","(Lorg/joml/Vector2f;Ldev/pocket/PhoneScreen;)Lorg/joml/Vector2f;"));hits++;
       }
     if(m.name.equals("perspective")){
       var list=new InsnList();var l=new LabelNode();
       list.add(new MethodInsnNode(INVOKESTATIC,p+"CameraFeed","showing","()Z",false));
       list.add(new JumpInsnNode(IFEQ,l));
       list.add(new MethodInsnNode(INVOKESTATIC,p+"CameraFeed","flip","()V",false));
       list.add(new InsnNode(RETURN));list.add(l);list.add(new FrameNode(F_SAME,0,null,0,null));
       code.insert(list);hits++;
     }
     for(var i:code.toArray())if(i instanceof LdcInsnNode n&&"Flip".equals(n.cst)){
       code.set(i,new MethodInsnNode(INVOKESTATIC,p+"CameraFeed","flipLabel","()Ljava/lang/String;",false));hits++;
     }
     // Keep the donor's original transforms for portrait. In cinema mode reshape the
     // phone before its portrait-only controls and status bar are drawn. Use these
     // same two matrices for all pointer, drag, and HUD calculations.
     if(m.name.equals("method_25394"))for(var i:code.toArray())
       if(i instanceof MethodInsnNode n&&n.owner.equals(c.name)&&n.name.equals("layout")&&n.desc.equals("(II)V")){
          var list=new InsnList();var resume=new LabelNode();
          list.add(new VarInsnNode(ALOAD,0));list.add(new VarInsnNode(ALOAD,1));
          list.add(new VarInsnNode(ILOAD,2));list.add(new VarInsnNode(ILOAD,3));
          for(String f:List.of("pose","inverse")){
             list.add(new VarInsnNode(ALOAD,0));
             list.add(new FieldInsnNode(GETFIELD,c.name,f,"Lorg/joml/Matrix3x2f;"));
          }
          for(String f:List.of("dragging","goingHome")){
             list.add(new VarInsnNode(ALOAD,0));
             list.add(new FieldInsnNode(GETFIELD,c.name,f,"Z"));
          }
          list.add(hook("wide","(Ldev/pocket/PhoneScreen;Lnet/minecraft/class_332;IILorg/joml/Matrix3x2f;Lorg/joml/Matrix3x2f;ZZ)Z"));
          list.add(new JumpInsnNode(IFEQ,resume));list.add(new InsnNode(RETURN));
          list.add(resume);list.add(new FrameNode(F_SAME,0,null,0,null));code.insert(i,list);hits++;
       }
     for(var i:code.toArray())if(i instanceof MethodInsnNode n && n.owner.equals(p+"Extra")&&Set.of("home","callScreen","callTap","statusRoute","wheel").contains(n.name)){
       if(n.name.equals("callScreen")||n.name.equals("callTap")){
         // Use the donor screen's own inverse projection and consent state, not a second approximation.
         boolean tap=n.name.equals("callTap");
         if(tap)code.insertBefore(n,new VarInsnNode(ALOAD,3));
         code.insertBefore(n,new VarInsnNode(ALOAD,0));
         code.insertBefore(n,new FieldInsnNode(GETFIELD,p+"PhoneScreen","confirmVideo","Z"));
         n.desc=n.desc.replace(")V",(tap?"Lorg/joml/Vector2f;":"")+"Z)V");
       }
       n.owner=p+"Suite";hits++;
     }
     if(m.name.equals("method_25402")||m.name.equals("method_25403")||m.name.equals("method_25406")){
       var list=new InsnList();var l=new LabelNode();
       list.add(new VarInsnNode(ALOAD,0)); list.add(new VarInsnNode(ALOAD,1));
       list.add(new VarInsnNode(ALOAD,0));
       for(String method:List.of("comp_4798","comp_4799")){
         list.add(new VarInsnNode(ALOAD,1));
         list.add(new MethodInsnNode(INVOKEVIRTUAL,"net/minecraft/class_11909",method,"()D",false));
       }
       list.add(new MethodInsnNode(INVOKEVIRTUAL,p+"PhoneScreen","local","(DD)Lorg/joml/Vector2f;",false));
       list.add(hook(m.name.equals("method_25402")?"widePress":m.name.equals("method_25403")?"drag":"release","(Ldev/pocket/PhoneScreen;Lnet/minecraft/class_11909;Lorg/joml/Vector2f;)Z"));
       list.add(new JumpInsnNode(IFEQ,l));list.add(new InsnNode(ICONST_1));list.add(new InsnNode(IRETURN));list.add(l);
       list.add(new FrameNode(F_SAME,0,null,0,null));code.insert(list);hits++;
     }
     if(m.name.equals("method_25400")||m.name.equals("method_25404")||m.name.equals("method_16803")){
       var list=new InsnList();var l=new LabelNode();
       list.add(new VarInsnNode(ALOAD,0));list.add(new VarInsnNode(ALOAD,1));
       list.add(hook(m.name.equals("method_25400")?"typed":m.name.equals("method_16803")?"releaseKey":"key","(Ldev/pocket/PhoneScreen;"+m.desc.substring(1)));
       list.add(new JumpInsnNode(IFEQ,l));list.add(new InsnNode(ICONST_1));list.add(new InsnNode(IRETURN));list.add(l);
       list.add(new FrameNode(F_SAME,0,null,0,null));code.insert(list);hits++;
     }
    }
    if(c.name.endsWith("/Cloud")&&m.name.equals("exchange"))
      for(var i:code.toArray())if(i instanceof MethodInsnNode n&&n.owner.equals(p+"Cloud")&&n.name.equals("post")){
         code.set(i,hook("pollCall","(Ldev/pocket/Cloud;"+n.desc.substring(1)));hits++;break;
      }
    if(c.name.endsWith("/PocketClient")){
      for(var i:code.toArray())if(i instanceof MethodInsnNode n&&n.owner.equals(p+"CameraFeed")&&n.name.equals("showing")){n.owner=p+"Suite";hits++;}
      if(m.name.equals("lower")){code.insert(hook("lower","()V"));hits++;}
      if(m.name.startsWith("lambda$")&&m.desc.equals("(Lnet/minecraft/class_310;)V")){code.insert(hook("tick","()V"));hits++;}
    }
   }
   var w=new ClassWriter(r,ClassWriter.COMPUTE_MAXS); c.accept(w);return w.toByteArray();
 }
 public static void main(String[] args)throws Exception{
   var src=Path.of(args[0]);if(!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(src))).equals("646913aaa0cc026b6ea082160bc831266f67e49eff486a007e6fd4563c65d48e"))throw new Exception("Expected released 1.9.1");
   var all=new LinkedHashMap<String,byte[]>();
   for(String file:new String[]{args[0],args[1]})try(var z=new ZipFile(file)){
     for(var e:z.stream().toList()){
       var n=e.getName();if(file.equals(args[1])&&(!n.endsWith(".class")||n.matches("dev/pocket/Memo([$][^/]*)?[.]class")))continue;
       var b=z.getInputStream(e).readAllBytes();
       if(n.equals("pocket.mixins.json"))b=new String(b).replace("\"WorldCameraMixin\"","\"WorldCameraMixin\", \"SelfieMixin\", \"ReachMixin\", \"FrontRenderMixin\", \"FrontTargetMixin\", \"FrontCameraContextMixin\"").getBytes();
       if(Set.of(p+"PhoneScreen.class",p+"PocketClient.class",p+"Cloud.class",p+"Dialer.class",p+"Sound.class",p+"mixin/PlayerRenderMixin.class").contains(n))b=edit(b);
       if(n.equals("fabric.mod.json")){
         var utf8=java.nio.charset.StandardCharsets.UTF_8;
         var metadata=new String(b,utf8);
         var version="\"version\": \"1.9.1+1.21.11\",";
         var name="\"name\": \"Pocket Phone\",";
         if(!metadata.contains(version)||!metadata.contains(name)||metadata.contains("\"authors\"")||metadata.contains("\"contributors\""))
           throw new Exception("Unexpected donor metadata; preserve existing author and contributor credits");
         b=metadata.replace(version,"\"version\": \"2.0.32+1.21.11\",")
           .replace(name,name+"\n  \"authors\": [\"evanredwasabi\"],\n  \"contributors\": [\"GumpDisease\"],").getBytes(utf8);
       }
       if(all.put(n,b)!=null&&!n.matches("dev/pocket/(Video(Rate)?|CameraFeed)([$][^/]*)?[.]class"))throw new Exception(n);
     }
   }
   // The native helper is not a Minecraft class and must not be remapped. Bundle
   // exactly the reviewed artifacts, not the SDK directory or a browser profile.
   Path browser=Path.of("browser","webview2");
   for(String file:List.of("PocketPhoneWeb.exe","Microsoft.Web.WebView2.Core.dll","WebView2Loader.dll","LICENSE.txt","NOTICE.txt")){
      Path input=browser.resolve(file);
      if(!Files.isRegularFile(input,LinkOption.NOFOLLOW_LINKS)||Files.size(input)==0)throw new Exception("Missing web dependency "+file);
      if(all.putIfAbsent("webview2/"+file,Files.readAllBytes(input))!=null)throw new Exception("Duplicate resource "+file);
   }
   Path codec=Path.of("codec","PocketCodec.exe");
   if(!Files.isRegularFile(codec,LinkOption.NOFOLLOW_LINKS)||Files.size(codec)<1000||Files.size(codec)>245760)
      throw new Exception("Missing reviewed codec helper");
   if(all.putIfAbsent("pocket-codec/PocketCodec.exe",Files.readAllBytes(codec))!=null)
      throw new Exception("Duplicate codec resource");
   if(CallPatch.hits!=10)throw new Exception("Call hooks "+CallPatch.hits);if(LauncherPatch.hits!=2)throw new Exception("Launcher hooks");if(hits!=25)throw new Exception("Hooks "+hits);
   int count=0;
   for(var e:all.entrySet())if(e.getKey().endsWith(".class")){
     var c=new ClassNode();new ClassReader(e.getValue()).accept(c,0);
     for(var m:c.methods){new Analyzer<BasicValue>(new BasicVerifier()).analyze(c.name,m);count++;}
   }
   try(var out=new ZipOutputStream(Files.newOutputStream(Path.of("pocket-phone-2.0.32+1.21.11.jar")))){
     for(var e:all.entrySet()){var ze=new ZipEntry(e.getKey());ze.setTime(0);out.putNextEntry(ze);out.write(e.getValue());out.closeEntry();}
   }
   System.out.println("PASS "+hits+" hooks, "+count+" methods verified");
 }
}