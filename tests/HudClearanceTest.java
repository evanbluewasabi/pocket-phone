package dev.pocket;

import org.joml.Matrix3x2f;
import org.joml.Vector2f;

public final class HudClearanceTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    static void close(float a,float b,String reason){check(Math.abs(a-b)<.008f,reason+": "+a+" vs "+b);}
    static void transition(int w,int h,boolean right){
        float scale=Math.min(h*.67f/222,w*.204f/124),side=right?-1:1;
        float cx=right?.80f*w:.20f*w;
        var start=new Matrix3x2f().set(.975f*scale,.066f*scale*side,-.15f*scale*side,scale,cx,h*.62f).translate(-62,-111);
        var hud=HudClearance.layout(w,h,true,40,20,true,true,23,true,true);
        var turn=new HandsetTurn();long startAt=1_000_000L;
        turn.advance(false,startAt);turn.advance(true,startAt+1_000_000L);
        for(int frame=0;frame<=220;frame+=2){
            turn.advance(true,startAt+(1L+frame)*1_000_000L);
            var p=new Matrix3x2f(start);
            HudClearance.place(p,124,222,hud);
            turn.project(p,w,h,right,hud);HudClearance.place(p,222,124,hud);
            close((float)Math.hypot(p.m00(),p.m01()),(float)Math.hypot(start.m10(),start.m11()),"no width scale");
            close((float)Math.hypot(p.m10(),p.m11()),(float)Math.hypot(start.m00(),start.m01()),"no height scale");
            for(int a:new int[]{0,222})for(int b:new int[]{0,124}){
               Vector2f q=p.transformPosition(a,b,new Vector2f());
               check(q.x>=.99&&q.x<=w-.99&&q.y>=.99&&q.y<=h-.99,"never clips browser frame");
            }
            check(HudClearance.lift(p,222,124,hud)<.02f,"no meter overlap when room exists");
        }
    }
    public static void main(String[] args){
        var normal=HudClearance.layout(426,266,true,20,0,false,false,0,false,false);
        var stacked=HudClearance.layout(426,266,true,20,20,true,true,30,true,true);
        check(normal.left()==224&&normal.right()==224,"normal survival envelope");
        check(stacked.left()<normal.left()&&stacked.right()<normal.right(),"armor/extra hearts and mount/air raise the split bounds");
        check(stacked.hotLeft()<normal.hotLeft()&&stacked.hotRight()>normal.hotRight(),"optional adjacent slots");
        var p=new Matrix3x2f().set(.70f,0,0,.70f,9,176);
        check(HudClearance.place(p,222,124,normal),"overlap moves upward");
        close(p.m21()+124*.7f,normal.left()-4,"minimum gap");
        close(p.m20(),9,"does not move sideways");close(p.m00(),.70f,"does not resize");
        var narrow=new Matrix3x2f().set(.50f,0,0,.50f,3,92);
        close(HudClearance.lift(narrow,124,222,normal),0,"clear portrait left stays put");
        int count=0;
        for(boolean right:new boolean[]{false,true})for(int[] dims:new int[][]{{320,240},{426,266},{640,400},{960,540},{720,960},{920,240},{1700,720}}){
            transition(dims[0],dims[1],right);count++;
        }
        System.out.println("PASS split vanilla HUD envelopes, minimal conditional lift, safe portrait and both hands across "+count+" viewport layouts");
    }
}
