package dev.pocket;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3x2f;

/** Screen-space envelopes of the bottom vanilla HUD. The phone is translated,
 * never scaled. The same envelopes protect stats from the sleeve on narrow GUIs. */
final class HudClearance {
    record Bands(int width,int height,int hotLeft,int statusLeft,int middle,int statusRight,int hotRight,
                 int base,int left,int right) {
        int[] cuts(){return new int[]{0,hotLeft,statusLeft,middle,statusRight,hotRight,width};}
        int[] ceilings(){return new int[]{height,base,left,right,base,height};}
    }
    static Bands read(Minecraft mc,int w,int h){
        LocalPlayer p=mc.player;
        boolean survival=p!=null&&mc.gameMode!=null&&mc.gameMode.canHurtPlayer();
        boolean armor=survival&&p.getArmorValue()>0;
        boolean breath=survival&&(p.isUnderWater()||p.getAirSupply()<p.getMaxAirSupply());
        int mountHearts=0;
        if(p!=null&&p.getVehicle() instanceof LivingEntity mount&&mount.showVehicleHealth()){
            mountHearts=Math.min(30,(int)(mount.getMaxHealth()+.5f)/2);
        }
        boolean offLeft=false,offRight=false;
        if(p!=null&&!p.getOffhandItem().isEmpty()){
            offLeft=p.getMainArm()==HumanoidArm.RIGHT;offRight=!offLeft;
        }
        // A hotbar-side attack indicator may appear during a swing.
        if(mc.options.attackIndicator().get()==net.minecraft.client.AttackIndicatorStatus.HOTBAR&&p!=null){
            if(p.getMainArm()==HumanoidArm.LEFT)offLeft=true;else offRight=true;
        }
        return layout(w,h,survival,survival?Math.max(p.getHealth(),p.getMaxHealth()):0,
                      survival?p.getAbsorptionAmount():0,armor,breath,mountHearts,offLeft,offRight);
    }
    static Bands layout(int w,int h,boolean survival,float health,float absorb,
                        boolean armor,boolean breath,int mountHearts,boolean offLeft,boolean offRight){
        int mid=w/2;
        int base=h-37; // hotbar, XP number/bar, and jump or locator bar
        int left=base,right=base;
        if(survival){
            int rows=Math.max(1,(int)Math.ceil((health+Math.ceil(absorb))/20d));
            int stride=Math.max(3,12-rows);
            // Vanilla starts at y=h-39; reserve 3 GUI px for regenerating/shaking hearts.
            left=Math.min(base,h-42-(rows-1)*stride-(armor?10:0));
            right=h-42;
        }
        if(mountHearts>0)right=Math.min(right,h-42-Math.max(0,(mountHearts+9)/10-1)*10);
        if(breath)right-=10;
        // Base and status bands are disjoint so a narrower upper row never
        // causes a lift when only the optional offhand/attack slot overlaps.
        return new Bands(w,h,Math.max(0,mid-(offLeft?123:94)),Math.max(0,mid-94),mid,
                         Math.min(w,mid+94),Math.min(w,mid+(offRight?123:94)),
                         Math.max(1,base),Math.max(1,left),Math.max(1,right));
    }
    private static float maxInStrip(float[] x,float[] y,int lo,int hi){
        float result=Float.NEGATIVE_INFINITY;
        for(int i=0;i<4;i++){
            int j=(i+1)&3;
            if(x[i]>=lo&&x[i]<=hi)result=Math.max(result,y[i]);
            if(x[i]!=x[j]){
                float t=(lo-x[i])/(x[j]-x[i]);
                if(t>=0&&t<=1)result=Math.max(result,y[i]+t*(y[j]-y[i]));
                t=(hi-x[i])/(x[j]-x[i]);
                if(t>=0&&t<=1)result=Math.max(result,y[i]+t*(y[j]-y[i]));
            }
        }
        return result;
    }
    static float lift(Matrix3x2f p,int localWidth,int localHeight,Bands hud){
        float tx=p.m20(),ty=p.m21();
        float ax=localWidth*p.m00(),ay=localWidth*p.m01();
        float bx=localHeight*p.m10(),by=localHeight*p.m11();
        float[] x={tx,tx+ax,tx+ax+bx,tx+bx};
        float[] y={ty,ty+ay,ty+ay+by,ty+by};
        float top=ty+Math.min(0,ay)+Math.min(0,by);
        float left=tx+Math.min(0,ax)+Math.min(0,bx),right=tx+Math.max(0,ax)+Math.max(0,bx);
        int[] cuts=hud.cuts(),ceilings=hud.ceilings();
        float needed=0;
        for(int i=1;i<5;i++){
            if(cuts[i+1]<=cuts[i]||right<=cuts[i]||left>=cuts[i+1])continue;
            needed=Math.max(needed,maxInStrip(x,y,cuts[i],cuts[i+1])-ceilings[i]+4);
        }
        // Leave a 4 GUI-pixel breathing gap. When there is not enough
        // vertical room, prefer a complete handset over clipping its top.
        if(needed<=0)return 0;
        return Math.min(needed,Math.max(0,top-1));
    }
    static boolean place(Matrix3x2f p,int w,int h,Bands hud){
        float delta=lift(p,w,h,hud);
        if(delta<=0)return false;
        p.set(p.m00(),p.m01(),p.m10(),p.m11(),p.m20(),p.m21()-delta);
        return true;
    }
    static void arm(GuiGraphicsExtractor g,Matrix3x2f pose,boolean right,float progress,LocalPlayer player,Bands hud){
        if(player==null)return;
        var hand=HandsetTurn.wrist(pose,right,progress);
        float k=(float)Math.sqrt(Math.abs(pose.determinant()));
        float outward=Math.max(0,hud.height-hand.y)*.5f+40*k;
        float x0=hand.x-(right?40*k:outward),x1=hand.x+(right?outward:40*k);
        // The sprite leans outwards. If it spans a vanilla meter, render it
        // through non-overlapping screen-space clips rather than over a stat.
        if(x1<=hud.hotLeft||x0>=hud.hotRight){
            HandsetTurn.sleeve(g,pose,right,progress,player);
            return;
        }
        int[] cuts=hud.cuts(),tops=hud.ceilings();
        for(int i=0;i<tops.length;i++){
            int a=cuts[i],b=cuts[i+1];
            if(b<=a||x1<=a||x0>=b)continue;
            g.enableScissor(a,0,b,tops[i]);
            try {HandsetTurn.sleeve(g,pose,right,progress,player);}
            finally {g.disableScissor();}
        }
    }
}
