package dev.pocket;

import com.google.gson.*;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class SharedIconTest {
   static BufferedReader replies;
   static PrintWriter send;
   static int denied;
   static synchronized Cloud.Reply relay(URI u, byte[] raw, String sig) throws Exception {
      send.println(sig+" "+Cloud.b64(raw));
      String result=replies.readLine();
      if(result==null) throw new IOException("Worker stopped");
      int status=Integer.parseInt(result.substring(0,3));
      if(status==403) denied++;
      return new Cloud.Reply(status,result.substring(4));
   }
   static void check(boolean ok,String label){
      if(!ok)throw new AssertionError(label);
      System.out.println("PASS "+label);
   }
   static JsonObject op(Cloud c,String op,String target,String body) throws Exception {
      return c.post(op,target,"","",body,0L);
   }
   static void sync(Cloud c)throws Exception{op(c,"sync","",null);}
   static void reject(Cloud c,String target,String body,String why)throws Exception{
      try{op(c,"icon",target,body);throw new AssertionError("Expected "+why);}
      catch(Cloud.Problem ex){check(ex.getMessage().equals(why),why+" / "+target);}
   }
   static String color(int rgb){
      byte[] data=new byte[6912];
      for(int i=0;i<data.length;i+=3){
         data[i]=(byte)(rgb>>16); data[i+1]=(byte)(rgb>>8); data[i+2]=(byte)rgb;
      }
      return Cloud.b64(data);
   }
   public static void main(String[] args)throws Exception{
      Process worker=new ProcessBuilder("node","tests/local-worker.mjs").redirectError(ProcessBuilder.Redirect.INHERIT).start();
      replies=worker.inputReader(StandardCharsets.UTF_8);
      send=new PrintWriter(worker.outputWriter(StandardCharsets.UTF_8),true);
      Path tmp=Files.createTempDirectory("pocket-icon-test");
      try {
         Cloud a=new Cloud(tmp,"Alice",SharedIconTest::relay);
         Cloud b=new Cloud(tmp,"Bob",SharedIconTest::relay);
         Cloud c=new Cloud(tmp,"Cara",SharedIconTest::relay);
         Cloud d=new Cloud(tmp,"Dan",SharedIconTest::relay);
         var clients=List.of(a,b,c,d);
         for(int i=0;i<200 && clients.stream().anyMatch(x->!x.connected);i++)Thread.sleep(20);
         check(clients.stream().allMatch(x->x.connected && x.icons.tag!=null),"signed Java sync against existing database");
         String photo=color(0x1673ea), group=color(0xd6303b);
         op(a,"icon","",photo);
         sync(b);
         check(b.icons.entries.isEmpty(),"no photo before friendship");
         op(a,"add","Bob",null);sync(b);
         check(b.icons.entries.isEmpty(),"no photo for pending request");
         op(b,"accept","Alice",null);
         op(a,"add","Cara",null);op(c,"accept","Alice",null);
         op(a,"message","Bob","Hello");
         String id=Cloud.str(op(a,"group","Bob,Cara","Team"),"created");
         op(a,"bye","",null);
         JsonObject view=op(b,"sync","",null);
         check(view.get("mode").getAsString().equals("idle") && view.getAsJsonArray("people").get(0).getAsJsonObject().get("type").getAsString().equals("offline")
            && b.icons.entries.get("$alice")[42]==0xff1673ea,"offline friend visible without calling");
         var prior=b.icons;sync(b);check(prior==b.icons,"unchanged cache reused");
         reject(d,id,group,"Members only");
         reject(d,"Alice",photo,"Members only");
         reject(c,id,"not an image","Invalid icon");
         op(b,"icon",id,group);
         sync(c);sync(d);
         check(c.icons.entries.get(id)[0]==0xffd6303b && d.icons.entries.isEmpty(),"icon shared only with group members");
         check(op(b,"sync","",null).getAsJsonArray("messages").size()==1,"icon changes produce no messages");
         op(c,"icon",id,photo);sync(b);
         check(b.icons.entries.get(id)[1]==0xff1673ea,"another member can update group");
         Thread.sleep(1050);
         op(c,"icon",id,"");sync(b);
         check(!b.icons.entries.containsKey(id),"remove group icon");
         op(b,"icon",id,group);
         op(c,"leave",id,null);
         check(!c.icons.entries.containsKey(id),"leaving revokes group picture");
         op(a,"remove","Bob",null);sync(b);
         check(!b.icons.entries.containsKey("$alice") && b.icons.entries.containsKey(id),"friend removal evicts only friend photo");
         op(a,"icon","","");sync(c);
         check(!c.icons.entries.containsKey("$alice"),"hide from remaining friends");
         op(b,"leave",id,null);
         sync(a);
         check(a.icons.entries.isEmpty() && denied>=2,"dissolved room removed");
         for(var client:clients)client.close();
         Thread.sleep(150);
         synchronized(SharedIconTest.class){
            send.println("finish");
            check("ok".equals(replies.readLine()),"no orphan icons or calls");
         }
      } finally {
         send.close();
         if(!worker.waitFor(2,java.util.concurrent.TimeUnit.SECONDS))worker.destroy();
         for(String name:List.of("alice.key","bob.key","cara.key","dan.key","worker.txt"))Files.deleteIfExists(tmp.resolve(name));
         Files.deleteIfExists(tmp);
      }
   }
}
