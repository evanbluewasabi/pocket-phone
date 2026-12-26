package dev.pocket;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

/** Each permission comes from this client's outgoing command or an explicit
 * answer to a particular ring. A retrieved live session is not a new answer. */
final class CallDefaults {
    private static volatile Intent intent;
    private static final long WINDOW = 90_000_000_000L;
    private static final long VIDEO_WINDOW = 26_000_000_000L;

    private record Intent(Cloud cloud,String op,String ring,boolean incomingVideo,long when,
                          String id,boolean started,Video channel,long videoUntil) {}

    static synchronized void clear(){ intent=null; }

    // Main thread: bind the decision to the ring actually displayed to the player.
    static synchronized void request(Cloud c,String op){
        if(c!=Dialer.cloud || c.closed)return;
        if("end".equals(op)){ clear();return; }
        boolean answer="answer".equals(op);
        if(!answer&&!"video".equals(op)&&!"call".equals(op)&&!"groupcall".equals(op))return;
        if(answer&&(!"ring".equals(Dialer.mode)||!"ring".equals(Cloud.str(c.view,"mode"))))return;
        if(!answer&&Dialer.busy())return;
        String ring=answer?Cloud.str(c.view,"id"):"";
        if(answer&&ring.isEmpty())return;
        intent=new Intent(c,op,ring,answer&&Dialer.videoCall,System.nanoTime(),"",false,null,0);
    }
    // Relay worker: the initial request must itself return a matching call id.
    static synchronized void response(Cloud c,String op,JsonObject view){
        var i=intent;
        if(i==null||i.cloud!=c||!i.op.equals(op)||!i.id.isEmpty())return;
        String id=Cloud.str(view,"id"),mode=Cloud.str(view,"mode");
        if(id.isEmpty()||(!"dial".equals(mode)&&!"live".equals(mode))||
           (!i.ring.isEmpty()&&!i.ring.equals(id))) {clear(); return;}
        intent=new Intent(c,op,i.ring,i.incomingVideo,i.when,id,false,null,0);
    }
    static void legacyPrompt(){
        if(Dialer.video!=null&&Dialer.video.state!=Video.State.OFF)return;
        var i=intent;
        if(i==null||i.cloud!=Dialer.cloud||!"video".equals(i.op)||!i.id.equals(Cloud.str(i.cloud.view,"id")))
            PocketClient.askVideo();
    }

    // Apply once after relay readiness. Never retry after a user toggles mute,
    // declines an invitation, hangs up, or changes world / active video channel.
    static void ready(Minecraft mc,Video video){
        Cloud c=Dialer.cloud;
        if(c!=null) synchronized(c) {
            if(c.ready()&&Dialer.ready&&!c.closed&&c.video()==video&&video!=null){
                boolean visible=PocketClient.raised()&&mc.isWindowActive()&&!mc.gui.hud.isHidden();
                // Never open either device underneath a modal or pause screen.
                // A transient resource-loading overlay is not an explicit decline.
                if(!visible || (mc.gui.overlay()==null&&!mc.isPaused()))
                    advance(c,video,c.view,visible,System.nanoTime(),()->{
                    if(c.muted)c.toggle();
                    Dialer.muted=c.muted;
                });
            }
        }
        CameraFeed.update(mc,video);
    }

    // An absent/denied microphone previously propagated the same fatal callback
    // as a broken audio transport. Keep the call listening-only in this case,
    // without retrying until the user deliberately presses Unmute.
    static void micUnavailable(Sound sound,long generation){
        Cloud c=Dialer.cloud;
        if(c==null)return;
        synchronized(c){
            if(c!=Dialer.cloud||c.closed||sound.closed||sound.generation!=generation||c.muted)return;
            c.muted=true;
            c.note("Microphone unavailable");
        }
    }

    static synchronized void advance(Cloud c,Video v,JsonObject view,boolean foreground,long now,Runnable enable){
        var i=intent;
        if(i==null||i.cloud!=c||i.id.isEmpty())return;
        if(c.closed||!foreground||now-i.when>WINDOW||!i.id.equals(Cloud.str(view,"id"))){clear();return;}
        // The relay publishes view and audio readiness on its worker. The client
        // tick can still be drawing the previous dial/ring page for one frame.
        // Keep the *same* pending decision; neither start early nor forget it.
        String mode=Cloud.str(view,"mode");
        if(!"live".equals(mode)||!"live".equals(Dialer.mode)){
            String previous="answer".equals(i.op)?"ring":"dial";
            if(i.started||(!previous.equals(mode)&&!"live".equals(mode))||
               (!previous.equals(Dialer.mode)&&!"live".equals(Dialer.mode)))clear();
            return;
        }
        if(!i.started){
            boolean outgoing="video".equals(i.op);
            boolean video=(outgoing||i.incomingVideo)&&!v.group&&!view.has("groupId")
                        &&"true".equals(Cloud.str(view,"videoCall"));
            if(video&&!Dialer.videoCall)return;  // Wait for the matching UI snapshot.
            enable.run();
            if(!video){clear();return;}
            if(outgoing){
                clear();
                // A matching invitation can beat this client's first ready tick.
                // A previous explicit camera-off always wins over the default.
                v.beginFirstVideo(true);
                return;
            }
            i=new Intent(c,i.op,i.ring,true,i.when,i.id,true,v,now+VIDEO_WINDOW);
            intent=i;
        }
        if(v!=i.channel||now>=i.videoUntil||v.state==Video.State.ON||v.state==Video.State.REQUESTING){clear();return;}
        if(!"true".equals(Cloud.str(view,"videoCall"))||!Dialer.videoCall||v.group||view.has("groupId")){clear();return;}
        if(v.beginFirstVideo(false))clear();
    }
}