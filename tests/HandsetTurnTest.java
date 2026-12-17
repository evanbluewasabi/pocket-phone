package dev.pocket;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

public final class HandsetTurnTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    static void eq(float a,float b,String what){check(Math.abs(a-b)<.002f,what+" "+a+" vs "+b);}
    static float edge(float a,float b){return (float)Math.hypot(a,b);}
    static void run(int width,int height,boolean right){
        float sign=right?-1:1, k=Math.min(height*.67f/222,width*.204f/124);
        float cx=right?width*.82f:width*.18f,cy=.63f*height;
        var start=new Matrix3x2f().set(.975f*k,.066f*k*sign,-.15f*k*sign,k,cx,cy).translate(-62,-111);
        float oldLong=222*edge(start.m10(),start.m11()),oldShort=124*edge(start.m00(),start.m01());
        var turn=new HandsetTurn();long first=10_000_000L;
        turn.advance(false,first);first+=90_000_000_000L;
        turn.advance(true,first);eq(turn.amount(),0,"start without jumping");
        float[] forward=new float[221];
        for(int i=0;i<=440;i++){
            turn.advance(i<220,first+i*1_000_000L);
            float t=turn.amount();
            if(i<=220)forward[i]=t;else eq(forward[440-i],t,"symmetry");
            if(i==55)eq(t,.15625f,"ease at quarter");
            if(i==110||i==330)eq(t,.5f,"ease at half");
            if(i==220)eq(t,1,"ends at 220 ms");
            var p=new Matrix3x2f(start);
            turn.project(p,width,height,right);

            eq(222*edge(p.m00(),p.m01()),oldLong,"long edge at frame "+i);
            eq(124*edge(p.m10(),p.m11()),oldShort,"short edge at frame "+i);
            if(i>0&&i<220)check(t>=forward[i-1],"monotonic turn");
            for(float a:new float[]{0,222})for(float b:new float[]{0,124}){
                var pos=p.transformPosition(a,b,new Vector2f());
                check(pos.x>=.999f&&pos.x<=width-.999f&&pos.y>=.999f&&pos.y<=height-.999f,"case clipped");
                new Matrix3x2f(p).invert().transformPosition(pos);
                eq(pos.x,a,"inverse x");eq(pos.y,b,"inverse y");
            }
            if(i==220){
                eq(p.m01(),0,"level top and bottom edges");
                eq(p.m10(),0,"vertical sides");
                var center=p.transformPosition(111,62,new Vector2f());
                check(right?center.x>width*.68f:center.x<width*.32f,"left/ right corner");
                check(center.y>height*.56f,"lower corner");
            }
        }
        check(turn.settled(false),"exact exit");turn.clear();
        turn.advance(true,first);
        turn.advance(false,first+88_000_000L);
        eq(turn.amount(),.352f,"mid-turn reversal");
        turn.advance(false,first+176_000_001L);
        check(turn.settled(false),"mid-turn returns to portrait");
    }
    public static void main(String[] args){
        int count=0;
        for(boolean right:new boolean[]{true,false})
            for(int[] size:new int[][]{{320,240},{427,240},{640,400},{960,540},{3440,1440},{360,640},{1920,480},{270,270}}){
                run(size[0],size[1],right);count++;
            }
        check(!PhoneGlass.contains(3,3)&&!PhoneGlass.contains(218,3)&&!PhoneGlass.contains(218,120)&&!PhoneGlass.contains(3,120),"clipped corners");
        check(PhoneGlass.contains(17,3)&&PhoneGlass.contains(201,3)&&PhoneGlass.contains(111,62)&&PhoneGlass.contains(218,60),"visible glass");
        var bands=PhoneGlass.bands(3,3,219,121,9);
        int next=3,rowArea=0;
        for(var band:bands){
          check(band.top()==next&&band.right()+band.left()==222&&band.right()>band.left(),"no gaps or overlaps");
          next=band.bottom();rowArea+=(band.right()-band.left())*(band.bottom()-band.top());
        }
        check(next==121&&rowArea<216*118&&rowArea>216*118-400&&bands.size()<=19,"bounded batch, rounded inner area");
        System.out.println("PASS rounded glass clips all corners, retains the middle and gates input using the same bands");
        System.out.println("PASS fixed handset edge lengths, straight landscape in both hands, 220 ms timing and inverse hitboxes: "+count+" geometries");
    }
}
