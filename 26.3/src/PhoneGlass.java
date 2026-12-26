package dev.pocket;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** A rounded aperture in handset-local coordinates. Each band has exact UVs
 * from the original rectangle, so the video is clipped and never squashed. */
final class PhoneGlass {
    static final int W=222,H=124,INSET=3,RIM_RADIUS=12,GLASS_RADIUS=9;
    record Band(int left,int top,int right,int bottom){}
    private static final List<Band> CASE=bands(0,0,W,H,RIM_RADIUS);
    private static final List<Band> RIM=bands(1,1,W-1,H-1,RIM_RADIUS-1);
    private static final List<Band> GLASS=bands(INSET,INSET,W-INSET,H-INSET,GLASS_RADIUS);

    static List<Band> bands(int x,int y,int right,int bottom,int radius){
        var parts=new ArrayList<Band>(2*radius+1);
        for(int row=y;row<bottom;row++){
            double dy=Math.max(0,radius-Math.min(row-y+.5,bottom-row-.5));
            int inset=(int)Math.ceil(radius-Math.sqrt(radius*radius-dy*dy)-.5);
            if(!parts.isEmpty()){
                var last=parts.getLast();
                if(last.left==x+inset){parts.set(parts.size()-1,new Band(last.left,last.top,last.right,row+1));continue;}
            }
            parts.add(new Band(x+inset,row,right-inset,row+1));
        }
        return List.copyOf(parts);
    }
    private static void paint(GuiGraphicsExtractor g,List<Band> shape,int color){
        for(var b:shape)g.fill(b.left,b.top,b.right,b.bottom,color);
    }
    static void shell(GuiGraphicsExtractor g){
        paint(g,CASE,0xff4b5163);
        paint(g,RIM,0xff141721);
        paint(g,GLASS,0xff030507);
    }
    static boolean contains(double x,double y){
        for(var b:GLASS)if(y>=b.top&&y<b.bottom)return x>=b.left&&x<b.right;
        return false;
    }
    static void texture(GuiGraphicsExtractor g,Identifier id,int x0,int y0,int x1,int y1){
        float inverseW=1f/(x1-x0),inverseH=1f/(y1-y0);
        for(var b:GLASS){
            int l=Math.max(b.left,x0),r=Math.min(b.right,x1);
            int t=Math.max(b.top,y0),d=Math.min(b.bottom,y1);
            if(l<r&&t<d)g.blit(id,l,t,r,d,(l-x0)*inverseW,(r-x0)*inverseW,(t-y0)*inverseH,(d-y0)*inverseH);
        }
    }
}
