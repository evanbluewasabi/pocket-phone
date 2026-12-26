package dev.pocket;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import static dev.pocket.Suite.*;
import static dev.pocket.PhoneScreen.*;
import static dev.pocket.CallUI.Glyph;

/** Live direct calls alone are submitted before the vanilla survival HUD.
 * The on-screen phone and cursor-free phone use the same display projection. */
final class FaceCall {
    private static PhoneScreen held;
    private static boolean early;
    private static Video session;
    private static long token,arrived;
    private static boolean speaker;
    private static final Matrix3x2f projection=new Matrix3x2f();

    static void active(PhoneScreen phone){held=phone;if(phone==null){session=null;speaker=false;CallDefaults.clear();}}
    static boolean show(PhoneScreen s){
        Video v=Dialer.video;
        return s!=null&&s==held&&s.page==4&&Dialer.ready&&"live".equals(Dialer.mode)
            &&v!=null&&!v.group&&!Dialer.group()&&v.state==Video.State.ON&&PocketClient.raised();
    }
    static void init(){
        HudElementRegistry.attachElementBefore(VanillaHudElements.HOTBAR,
            Identifier.fromNamespaceAndPath("pocket","call_under_hud"), (g,time)->{
                if(!show(held)){session=null;return;}
                early=true;
                try{held.extractRenderState(g,-1,-1,0f);}
                finally{early=false;}
                // Avoid batching a later hotbar icon behind a textured phone band.
                g.nextStratum();
            });
    }

    // The upper edge recedes away from the eye. Build the small number of
    // changes in half width once rather than submitting a mesh every frame.
    private static List<PhoneGlass.Band> edge(int inset){
        var out=new ArrayList<PhoneGlass.Band>();
        int radius=(9-inset)*4;
        inset*=4;
        for(int y=inset;y<888-inset;y++){
            double dy=Math.max(0,radius-Math.min(y-inset+.5,887.5-inset-y));
            int x=inset+(int)Math.round((1-(y+.5)/888)*40+radius-Math.sqrt(radius*radius-dy*dy));
            if(!out.isEmpty()&&out.getLast().left()==x){
                var last=out.removeLast();
                out.add(new PhoneGlass.Band(x,last.top(),496-x,y+1));
            }else out.add(new PhoneGlass.Band(x,y,496-x,y+1));
        }
        return List.copyOf(out);
    }
    private static final List<PhoneGlass.Band> CASE=edge(0),LIP=edge(1),GLASS=edge(4);
    private static final List<PhoneGlass.Band> SELF=PhoneGlass.bands(340,80,428,232,16);
    static void surface(GuiGraphicsExtractor g,List<PhoneGlass.Band> outline,int color){
        for(var b:outline)g.fill(b.left(),b.top(),b.right(),b.bottom(),color);
    }
    static void movie(GuiGraphicsExtractor g,Identifier id,boolean self,boolean portrait){
        // The aspect fill is identical for both formats; older peers still send 6:5.
        if(self)round(g,336,76,96,160,20,0x99ffffff);
        int top=self?80:16,h=self?152:856;
        float mid=self?384:248,du=1.245f/(h*(portrait?PortraitPictures.ASPECT:1.2f));
        for(var b:self?SELF:GLASS)
            g.blit(id,b.left(),b.top(),b.right(),b.bottom(),.5f+(b.left()-mid)*du,.5f+(b.right()-mid)*du,
                (b.top()-top)/(float)h,(b.bottom()-top)/(float)h);
    }

    private static void pose(GuiGraphicsExtractor g,boolean right,float enter,float pull){
        int w=g.guiWidth(),h=g.guiHeight();
        float scale=Math.min(h*.75f/222f,w*.274f/154f);
        float width=154f*scale;
        float inset=Math.max(4,Math.min(w*.15f,w*.5f-92-width*.68f));
        float x=right?w-inset-width:inset;
        float y=h-5-222*scale;
        // Let vanilla meters cover the far rim, never a button. Reserve
        // headroom for the lowest controls when multiple heart rows are up.
        var bands=HudClearance.read(mc(),w,h);
        float actionX=x+width*(right?.17f:.83f);
        float lower=right?bands.right():bands.left();
        if(right?actionX<bands.statusRight():actionX>bands.statusLeft())
            y-=Math.max(0,y+172*scale-lower+2);
        if(right?x+width*.38f<bands.statusRight():x+width*.62f>bands.statusLeft())
            y-=Math.max(0,y+198*scale-lower+2);
        y=Math.max(2,y);
        float d=right?-1:1;
        projection.set(1.245f*scale,.019f*scale*d,-.014f*scale*d,scale,
                       x+1.5f*d*scale,y-1.2f*d*scale);
        projection.translate(62,111).translate(0,(1-enter)*14-pull*30)
             .scale(1-(1-enter)*.085f-pull*.23f).translate(-62,-111);
    }

    static void paint(PhoneScreen s,GuiGraphicsExtractor g,Matrix3x2f p,Matrix3x2f inv,float pull){
        if(!show(s))return;
        if(!early){ p.set(projection);p.invert(inv);return; }
        Video v=Dialer.video;
        if(session!=v||token!=v.token){
            session=v;token=v.token;arrived=System.nanoTime();speaker=false;
        }
        float t=Math.clamp((System.nanoTime()-arrived)/260_000_000f,0f,1f);
        float ease=1-(1-t)*(1-t)*(1-t);
        var player=mc().player;
        boolean right=player.getMainArm()==HumanoidArm.LEFT;
        pose(g,right,ease,pull);p.set(projection);p.invert(inv);
        var arm=new Matrix3x2f(p).translate(62,111)
            .rotate((right?-1f:1f)*(float)(Math.PI*.5)).translate(-111,-62);
        HandsetTurn.sleeve(g,arm,right,0,player);
        var point=new Vector2f(-100,-100);
        if(interactive(s))inv.transformPosition((float)mc().mouseHandler.getScaledXPos(mc().getWindow()),
                (float)mc().mouseHandler.getScaledYPos(mc().getWindow()), point);
        g.pose().pushMatrix().mul(p);
        try{
            g.pose().pushMatrix().scale(.25f);
            surface(g,CASE,0xff464b56);surface(g,LIP,0xff10111a);surface(g,GLASS,0xff152033);
            g.pose().popMatrix();
            text(s,g,v.pictureStatus(),62,94,.8f,0xffc8daea);
            g.pose().pushMatrix().scale(.25f);
            CameraFeed.portrait(g,v);
            for(var b:GLASS){
                if(b.top()>=192)break;
                int last=Math.min(b.bottom(),192);
                g.fillGradient(b.left(),b.top(),b.right(),last,((192-b.top())*3/4)<<24,((192-last)*3/4)<<24);
            }
            g.pose().popMatrix();
            // Keep the reference's small clock, central status, and self inset.
            text(s,g,Apps.TIME.format(LocalDateTime.now()),30,10,.64f,-1);
            round(g,51,8,22,6,3,0xff06070b);dot(g,69,11,1,0xff65ef91);
            for(int k=0;k<3;k++)rect(g,89+2*k,13-k,1,1+k,-1);
            round(g,96,10,8,4,1,0xeaffffff);rect(g,104,11,1,2,-1);
            var name=mc().font.plainSubstrByWidth(Dialer.peer,69);
            text(s,g,name,56,27,.89f,-1);text(s,g,Dialer.duration(),56,37,.62f,-1);
            g.pose().pushMatrix().scale(.25f);
            for(var b:GLASS){
                int first=Math.max(484,b.top());
                if(first<b.bottom())g.fillGradient(b.left(),first,b.right(),b.bottom(),
                    ((first-484)/4)<<24,((b.bottom()-484)/4)<<24);
            }
            g.pose().popMatrix();
            controls(s,g,(int)point.x,(int)point.y);
            round(g,44,211,36,2,1,0xecffffff);
        }finally{g.pose().popMatrix();}
    }
    private static boolean control(PhoneScreen s,GuiGraphicsExtractor g,int x,int y,int cx,int cy,int r,
                       int color,Glyph icon,String title,int oldX,int oldY){
        if(g==null){
            if(!CallUI.hit(x,y,cx,cy,r))return false;
            if(oldX==-2){speaker=false;s.messages.open(Dialer.peer);s.page=5;}
            else if(oldX<0)speaker=!speaker;
            else s.callTap(oldX,oldY);
            return true;
        }
        // Keep the controls circular on the slightly wider camera surface.
        boolean hover=CallUI.hit(x,y,cx,cy,r);
        g.pose().pushMatrix().translate(cx,cy).scale(1/1.245f,1f).translate(-cx,-cy);
        try{
            if(hover)dot(g,cx,cy,r+1,0xb0ffffff);
            dot(g,cx,cy,r,color);
            if(oldX==-2){
                round(g,cx-6,cy-5,12,9,4,-1);
                rect(g,cx-4,cy+2,4,3,-1);rect(g,cx-4,cy+5,2,1,-1);
            }else if(oldX<0){
                int ink=speaker?NIGHT:-1;
                rect(g,cx-6,cy-2,3,4,ink);
                for(int k=0;k<4;k++)rect(g,cx-4+k,cy-2-k,1,4+k*2,ink);
                rect(g,cx+2,cy-2,1,4,ink);rect(g,cx+5,cy-3,1,6,ink);
            }else CallUI.symbol(g,cx,cy,icon,color==-1?NIGHT:-1,color);
            if(!title.isEmpty()){
                text(s,g,title,cx,cy+r+3,.64f,0x99000000);
                text(s,g,title,cx,cy+r+2,.64f,-1);
            }
        }finally{g.pose().popMatrix();}
        return false;
    }
    static void controls(PhoneScreen s,GuiGraphicsExtractor g,int x,int y){
        int glass=0x99595868;
        if(speaker){
            if(g!=null){
                round(g,16,114,92,23,11,0xc61a2030);
                text(s,g,Sound.volume+"%",62,122,.78f,-1);
            }
            if(control(s,g,x,y,28,125,9,glass,Glyph.LESS,"",25,140))return;
            if(control(s,g,x,y,96,125,9,glass,Glyph.MORE,"",97,140))return;
        }
        if(control(s,g,x,y,18,161,10,Dialer.muted?-1:glass,Glyph.MIC,Dialer.muted?"Unmute":"Mute",37,162))return;
        if(control(s,g,x,y,40,158,10,speaker?-1:glass,Glyph.MORE,"Speaker",-1,0))return;
        if(control(s,g,x,y,62,155,10,glass,Glyph.CAMERA,"Camera",37,184))return;
        if(control(s,g,x,y,84,152,10,glass,Glyph.FLIP,CameraFeed.flipLabel(),87,162))return;
        if(control(s,g,x,y,106,149,10,glass,Glyph.MORE,"Message",-2,0))return;
        control(s,g,x,y,62,185,12,0xffe73441,Glyph.END,"",87,184);
    }
}