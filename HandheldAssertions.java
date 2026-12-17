package dev.pocket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Vector2f;
final class HandheldAssertions {
    record Bounds(float left,float top,float right,float bottom,float longEdge,float shortEdge,float angle){
        float width(){return right-left;}
        float height(){return bottom-top;}
    }
    static Bounds bounds(PhoneScreen s, boolean horizontal){
        float w=horizontal?222:124,h=horizontal?124:222;
        float lx=Float.POSITIVE_INFINITY,ly=lx,rx=Float.NEGATIVE_INFINITY,ry=rx;
        for(float x:new float[]{0,w})for(float y:new float[]{0,h}){
            Vector2f p=s.pointOnDisplay(x,y);
            lx=Math.min(lx,p.x);rx=Math.max(rx,p.x);ly=Math.min(ly,p.y);ry=Math.max(ry,p.y);
        }
        Vector2f a=s.pointOnDisplay(0,0);
        Vector2f major=s.pointOnDisplay(horizontal?w:0,horizontal?0:h).sub(a);
        Vector2f minor=s.pointOnDisplay(horizontal?0:w,horizontal?h:0).sub(a);
        float angle=(float)(horizontal?Math.atan2(major.y,major.x):Math.atan2(-major.x,major.y));
        return new Bounds(lx,ly,rx,ry,major.length(),minor.length(),angle);
    }
    static void side(Minecraft m, PhoneScreen s){
        int w=m.getWindow().getGuiScaledWidth(), h=m.getWindow().getGuiScaledHeight();
        var a=bounds(s,true);
        boolean right=m.player.getMainArm()==HumanoidArm.LEFT;
        boolean side=right?a.left>w*.51f:a.right<w*.49f;
        if(!side||a.top<.99f||a.bottom>h-3||a.width()>w*.43f||a.left<3||a.right>w-3)
            throw new AssertionError("fullscreen must stay in the held corner: "+a+" "+w+" x "+h);
        var hud=HudClearance.read(m,w,h);
        var cuts=hud.cuts();var tops=hud.ceilings();
        for(int i=1;i<5;i++)
            if(cuts[i+1]>cuts[i]&&a.right>cuts[i]&&a.left<cuts[i+1]&&a.bottom>tops[i]-.5f)
                throw new AssertionError("phone overlaps vanilla HUD: "+a+" ceiling="+tops[i]);
    }
    static void rotated(PhoneScreen s,Bounds portrait){
        Bounds wide=bounds(s,true);
        if(Math.abs(wide.longEdge()-portrait.longEdge())>.008f||Math.abs(wide.shortEdge()-portrait.shortEdge())>.008f||
           Math.abs(wide.angle())>.0001f||Math.abs(wide.width()-wide.longEdge())>.008f||
           Math.abs(wide.height()-wide.shortEdge())>.008f)
            throw new AssertionError("landscape not level or changed size: portrait="+portrait+" landscape="+wide);
        System.out.printf(java.util.Locale.ROOT,"[Handset] physical edges %.3f x %.3f GUI px; tilt %+2.1f degrees%n",wide.longEdge(),wide.shortEdge(),Math.toDegrees(wide.angle()));
    }
    static void same(PhoneScreen s,Vector2f was){
        Vector2f p=s.pointOnDisplay(111,62);
        if(p.distance(was)>.04f)throw new AssertionError("focus moved the phone "+was+" to "+p);
    }
}
