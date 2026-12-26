package dev.pocket;

import org.joml.Matrix3x2f;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** One physical handset. The render clock, not simulation ticks or a webpage
 * callback, drives its pose. A reversal retraces the same curve from this frame. */
final class HandsetTurn {
    static final long DURATION=220_000_000L;
    private long last;
    private boolean target;
    private long phase;
    private float eased;
    private float angle;
    private int side=1;

    void clear(){last=0;target=false;phase=0;eased=0;angle=0;}
    float amount(){return eased;}
    boolean settled(boolean horizontal){return target==horizontal&&phase==(horizontal?DURATION:0L);}
    void advance(boolean horizontal,long now){
        // Charge elapsed time to the PREVIOUS direction, including a long
        // pause. Opening the video after being idle must still start at zero.
        if(last!=0){
            long dt=Math.clamp(now-last,0L,DURATION);
            phase=Math.clamp(phase+(target?dt:-dt),0L,DURATION);
        }
        last=now;target=horizontal;
        double t=phase/(double)DURATION; eased=(float)(t*t*(3d-2d*t));
    }
    static org.joml.Vector2f wrist(Matrix3x2f p,boolean right,float progress){
        float u=right?blend(22,167,progress):blend(200,55,progress);
        return p.transformPosition(u,blend(112,119,progress),new org.joml.Vector2f());
    }
    static void sleeve(GuiGraphicsExtractor g,Matrix3x2f p,boolean right,float progress,
                       net.minecraft.client.player.LocalPlayer player) {
        if(player==null)return;
        // This replaces the portrait sleeve draw while turning and in
        // landscape. Keep the near wrist attached; start at the donor's grip.
        var wrist=wrist(p,right,progress);
        float scale=(float)Math.sqrt(Math.abs(p.determinant()));
        var skin=player.getSkin();
        var texture=skin.body().texturePath();
        boolean slim=skin.model()==net.minecraft.world.entity.player.PlayerModelType.SLIM;
        int texWidth=slim?3:4, width=slim?30:40, depth=13;
        int front=right?44:36, v=right?20:52;
        int sleeveFront=right?44:52, sleeveV=right?36:52;
        var part=right?net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE:
                       net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE;
        boolean outer=player.isModelPartShown(part);
        float tilt=right?-.38f:.38f;
        int length=Math.max(128,(int)((g.guiHeight()-wrist.y)/(scale*.92f))+22);
        var stack=g.pose();
        stack.pushMatrix().translate(wrist.x,wrist.y).rotate(tilt).scale(scale);
        try {
            // Draw the side and the short end cap as separate planes, just as
            // a Minecraft arm is a box. No part is ever drawn over the glass.
            stack.pushMatrix().translate(right?-width/2f-depth:width/2f,right?-.6f*depth:0).mul(new Matrix3x2f().set(1f,right?.6f:-.6f,0,1,0,0));
            try {
                face(g,texture,0,0,depth,length,front+texWidth,v,4,12,true);
                if(outer)face(g,texture,0,0,depth,length,sleeveFront+texWidth,sleeveV,4,12,true);
                g.fill(0,0,depth,length,0x4b10121a);
            }finally {stack.popMatrix();}
            stack.pushMatrix().translate(-width/2f+(right?-depth:depth),-.38f*17).mul(new Matrix3x2f().set(1,0,right?.78f:-.78f,.38f,0,0));
            try {
                face(g,texture,0,0,width,17,front+texWidth,v-4,texWidth,4,false);
                g.fill(0,0,width,17,0x18131922);
            }finally {stack.popMatrix();}
            // Skin UVs run from shoulder to wrist. The visible end closest to
            // the phone is the wrist, so sample bottom-to-top on the side faces.
            face(g,texture,-width/2,0,width,length,front,v,texWidth,12,true);
            if(outer)face(g,texture,-width/2,0,width,length,sleeveFront,sleeveV,texWidth,12,true);
            g.fill(-width/2,0,width/2,length,0x20141a22);
        }finally {stack.popMatrix();}
    }
    private static void face(GuiGraphicsExtractor g,Identifier texture,int x,int y,int w,int h,
                             int u,int v,int tw,int th,boolean reverseV){
        float top=(v+(reverseV?th:0))/64f,bottom=(v+(reverseV?0:th))/64f;
        g.blit(texture,x,y,x+w,y+h,u/64f,(u+tw)/64f,top,bottom);
    }
    private static float blend(float a,float b,float t){return a+(b-a)*t;}

    // Interpolate the directions, never the lengths, of the same two edges.
    // Unwind the portrait's hand skew during the quarter turn so both
    // landscape axes finish aligned to the HUD rather than on a slant.
    void project(Matrix3x2f p,int width,int height,boolean right){project(p,width,height,right,null);}
    void project(Matrix3x2f p,int width,int height,boolean right,HudClearance.Bands hud){
        side=right?-1:1;
        float a=p.m00(),b=p.m01(),c=p.m10(),d=p.m11();
        float startX=p.m20()+62*a+111*c,startY=p.m21()+62*b+111*d;
        float margin=Math.max(3f,width*.022f),bottom=Math.max(8f,height*.055f);
        float longScale=(float)Math.hypot(c,d),shortScale=(float)Math.hypot(a,b);
        float wideRX=111*longScale,wideRY=62*shortScale;
        float endX=right?width-margin-wideRX:margin+wideRX,endY=height-bottom-wideRY;
        if(hud!=null){
            var end=new Matrix3x2f().set(longScale,0,0,shortScale,endX-wideRX,endY-wideRY);
            endY-=HudClearance.lift(end,222,124,hud);
        }
        float uHeading=(1-eased)*(float)Math.atan2(side*d,side*c);
        float vHeading=(1-eased)*(float)Math.atan2(side*a,-side*b);
        angle=(1f-eased)*side*(float)(Math.PI*.5);
        float u=longScale*(float)Math.cos(uHeading),v=longScale*(float)Math.sin(uHeading);
        float x=-shortScale*(float)Math.sin(vHeading),y=shortScale*(float)Math.cos(vHeading);
        float rx=111*Math.abs(u)+62*Math.abs(x),ry=111*Math.abs(v)+62*Math.abs(y);
        float cx=Math.clamp(blend(startX,endX,eased),rx+1,width-rx-1);
        float cy=Math.clamp(blend(startY,endY,eased),ry+1,height-ry-1);
        p.set(u,v,x,y,cx-111*u-62*x,cy-111*v-62*y);
    }

    // A separate counter-rotation keeps the live image upright while the frame
    // turns. Fit it inside the moving aperture rather than cropping the edges.
    void movie(GuiGraphicsExtractor g,Identifier id,int w,int h,boolean local){
        float offset=local?-19f*side*(1-eased):0;
        float c=Math.abs((float)Math.cos(angle)),s=Math.abs((float)Math.sin(angle));
        // The transition keeps the old/new live frame inside the rounded
        // aperture's safe rectangle, even at the most diagonal intermediate angle.
        float scale=Math.min((204-2*Math.abs(offset))/(w*c+h*s),106/(w*s+h*c));
        if(local)scale=Math.min(scale,blend(117,148,eased)/w);
        else if(w<h)scale=Math.min(scale,121f/w);
        g.pose().pushMatrix().translate(111+offset,62).rotate(-angle).scale(scale).translate(-w*.5f,-h*.5f);
        try {g.blit(id,0,0,w,h,0f,1f,0f,1f);}
        finally {g.pose().popMatrix();}
    }
}
