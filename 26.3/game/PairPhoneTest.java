package dev.pocket;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.atomic.*;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;

/** Two actual Fabric clients in separate temporary worlds. No network server,
 * microphone, or webcam. Test transport moves video/control packets only.
 * The call answer is intentional; do not accept any subsequent invitation. */
final class PairPhoneTest {
    static JsonObject view(String mode){
        JsonObject v=new JsonObject();
        v.addProperty("mode",mode);v.addProperty("id","fixture");
        v.addProperty("videoCall",true);
        return v;
    }
    static final boolean answer=Boolean.getBoolean("pocket.test.answer");
    static final String us=answer?"gold":"diamond", them=answer?"diamond":"gold";
    static final Path dir=Path.of(System.getProperty("pocket.test.pipe"));
    final Video v=new Video(()->{});
    final AtomicBoolean run=new AtomicBoolean(true);
    final AtomicReference<Throwable> error=new AtomicReference<>();
    final AtomicInteger mics=new AtomicInteger();
    static final int FRAME_WIDTH=Boolean.getBoolean("pocket.test.legacy")?576:432;
    static int armor(int[] pixels, boolean gold){
        int w=VideoBench.width(pixels),h=VideoBench.height(pixels),count=0;
        for(int y=h*29/100;y<h*7/10;y++)
           for(int x=w*3/8;x<w*5/8;x++){
              int c=pixels[y*w+x],r=c>>16&255,g=c>>8&255,b=c&255;
              if(gold?r>b+50&&g>b+38:b>r+42&&g>r+42)count++;
           }
        return count;
    }
    static void marker(String name){
        try{Files.createFile(dir.resolve(us+"-"+name));}catch(IOException e){throw new AssertionError(e);}
    }
    private record Pending(long due,byte[] data){}
    void bridge(){
        try(var input=new RandomAccessFile(dir.resolve(them).toFile(),"r");
            var output=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(dir.resolve(us),StandardOpenOption.APPEND)))){
            int len=0;
            long delay=Integer.getInteger("pocket.test.delay-ms",0)*1_000_000L;
            var pending=new java.util.ArrayDeque<Pending>();
            while(run.get()){
                v.timer();
                byte[] data;
                while((data=v.poll())!=null){VideoBench.wire(data);output.writeInt(data.length);output.write(data);}
                output.flush();
                for(int n=0;n<200;n++){
                    long available=input.length()-input.getFilePointer();
                    if(len==0){
                        if(available<4)break;
                        len=input.readInt();available-=4;
                        if(len<1||len>4096)throw new IOException("bad local packet length");
                    }
                    if(available<len)break;
                    data=new byte[len];input.readFully(data);len=0;
                    if(delay==0)v.receive(data);
                    else if(pending.size()<300)pending.add(new Pending(System.nanoTime()+delay,data));
                }
                if(delay>0){
                    long now=System.nanoTime();
                    while(!pending.isEmpty()&&pending.peek().due<=now)v.receive(pending.remove().data);
                }
                Thread.sleep(2);
            }
        }catch(Throwable t){if(run.get())error.set(t);}
    }
    void check(net.minecraft.client.Minecraft m){
        if(error.get()!=null)throw new AssertionError(error.get());
        if(!m.options.getCameraType().isFirstPerson()||m.gameRenderer.mainCamera().isDetached())
            throw new AssertionError("game camera changed");
    }
    void test(ClientGameTestContext c){
        marker("ready");
        c.waitFor(m->Files.exists(dir.resolve(them+"-ready")),1200);
        v.direct=new ProfileWire();v.direct.compatible=true;
        var packets=Thread.startVirtualThread(this::bridge);
        try(var cloud=PhoneTest.makeReconnect()){
            cloud.next=Long.MAX_VALUE;cloud.work.submit(()->{}).get();
            var phone=c.computeOnClient(m->(PhoneScreen)m.gui.screen());
            c.runOnClient(m->{
                m.gui.toastManager().clear();m.options.setCameraType(CameraType.FIRST_PERSON);Active.on(m);
                if(Dialer.cloud!=null)throw new AssertionError("unexpected login");
                String op=answer?"answer":"video";
                Dialer.cloud=cloud;Dialer.mode=answer?"ring":"idle";Dialer.videoCall=true;
                cloud.view=view(Dialer.mode);
                CallDefaults.request(cloud,op);
                CallDefaults.response(cloud,op,view(answer?"live":"dial"));
                Dialer.cloud=null;
                Dialer.since=System.currentTimeMillis();Dialer.mode="live";Dialer.ready=true;
                Dialer.peer=answer?"Diamond":"Gold";
                Dialer.video=v;phone.callsPage();cloud.view=view("live");
            });
            c.waitFor(m->{
                check(m);Active.on(m);
                CallDefaults.advance(cloud,v,cloud.view,true,System.nanoTime(),
                    ()->{mics.incrementAndGet();Dialer.muted=false;});
                CameraFeed.update(m,v);
                return FaceCall.show(phone)&&CameraFeed.front()&&v.remote!=null;
            },300);
            long token=v.token;
            if(mics.get()!=1||token==0)throw new AssertionError("entry did not run exactly once");
            c.waitFor(m->{
                check(m);
                return v.remote!=null&&VideoBench.width(v.remote)==FRAME_WIDTH&&v.local!=null&&VideoBench.width(v.local)==FRAME_WIDTH;
            },400);
            c.waitTicks(8);c.takeScreenshot("pair-ready");
            int[] raw=v.local,decoded=v.remote;
            PhoneTest.saveFrame("raw-local",raw);PhoneTest.saveFrame("decoded-remote",decoded);
            int local=armor(raw,answer),remote=armor(decoded,!answer);
            System.out.println("Two clients: "+us+" local "+VideoBench.width(raw)+" with "+local+
                               " armor pixels, peer "+them+" "+VideoBench.width(decoded)+" with "+remote+" armor pixels");
            if(local<1800||remote<1800||VideoBench.width(raw)!=FRAME_WIDTH||VideoBench.width(decoded)!=FRAME_WIDTH)
                throw new AssertionError("expected independent local and remote HD avatar frames");
            marker("framed");
            c.waitFor(m->Files.exists(dir.resolve(them+"-framed")),450);
            VideoBench.record(c,"two-games-"+us,v,v);
            long prev=v.remoteAt;
            c.getInput().pressKey(InputConstants.KEY_LALT);
            c.waitFor(m->m.gui.screen()==null&&FaceCall.show(phone)&&m.mouseHandler.isMouseGrabbed(),100);
            PhoneTest.gameplay(c);
            c.waitFor(m->{check(m);return v.remoteAt>prev&&v.token==token&&FaceCall.show(phone);},120);
            c.takeScreenshot("pair-movement");
            c.getInput().pressKey(InputConstants.KEY_LALT);
            c.waitFor(m->m.gui.screen()==phone&&FaceCall.show(phone),120);
            PhoneTest.tap(c,40,158);PhoneTest.tap(c,40,158);
            PhoneTest.tap(c,106,149);
            c.runOnClient(m->{
                check(m);
                if(phone.page!=5||!Dialer.peer.equals(phone.messages.peer)||v.token!=token||v.state!=Video.State.ON)
                    throw new AssertionError("open active peer messages without sending or losing video");
                phone.callsPage();
            });
            c.waitFor(m->FaceCall.show(phone),120);
            marker("complete");
            c.waitFor(m->Files.exists(dir.resolve(them+"-complete")),300);
            System.out.println("PASS separate first-person client "+us+": one chosen video call or answer, automatic video handshake, two decoded armor colors, HD, gameplay camera and WASD");
        }catch(Exception e){throw new AssertionError(e);}
        finally{run.set(false);packets.interrupt();c.runOnClient(m->Dialer.reset());}
    }
}