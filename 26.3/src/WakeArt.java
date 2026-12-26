package dev.pocket;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import static dev.pocket.PhoneScreen.*;
import static dev.pocket.Suite.*;

/** Game artwork only. The animated glyph is a timer; no sensor input or identity checks. */
final class WakeArt {
    private static final Identifier CLOCK=Identifier.fromNamespaceAndPath("pocket","home/dial");
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("EEEE, MMM d",Locale.ENGLISH);
    private static final DateTimeFormatter H12=DateTimeFormatter.ofPattern("h:mm",Locale.ENGLISH);
    private static final DateTimeFormatter H24=DateTimeFormatter.ofPattern("HH:mm",Locale.ENGLISH);
    static final int[] TINT={0xfff8fbff,0xff93f4fa,0xfffec4d5,0xffffdc88,0xffcbffa3};
    private static DynamicTexture face;
    private static String key;

    static void close(){
        if(face!=null){ mc().getTextureManager().release(CLOCK);face=null;key=null; }
    }
    static void paint(PhoneScreen s,GuiGraphicsExtractor g,LocalDateTime time,HomeLayout model,float opacity){
        var date=DATE.format(time);
        var digits=(model.twelve?H12:H24).format(time);
        String id=date+digits+model.thin+model.color;
        if(!id.equals(key)){
            var canvas=new BufferedImage(432,190,BufferedImage.TYPE_INT_ARGB);
            var pen=canvas.createGraphics();
            try{
                pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                pen.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                pen.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                drawType(pen,date,Font.PLAIN,36,3,34,394,36,TINT[model.color]);
                drawType(pen,digits,model.thin?Font.PLAIN:Font.BOLD,166,48,181,410,128,TINT[model.color]);
            }finally{pen.dispose();}
            if(face==null){
                face=new DynamicTexture(()->"Pocket clock",432,190,false);
                mc().getTextureManager().register(CLOCK,face);
            }
            var pix=face.getPixels();
            for(int y=0;y<190;y++)for(int x=0;x<432;x++)pix.setPixel(x,y,canvas.getRGB(x,y));
            face.upload();key=id;
        }
        g.blit(RenderPipelines.GUI_TEXTURED,CLOCK,8,44,0f,0f,108,48,432,190,432,190,alpha(0xffffff,opacity));
    }
    private static void drawType(Graphics2D pen,String caption,int weight,int pt,int top,int bottom,int width,int height,int tint){
        var font=new Font(Font.SANS_SERIF,weight,pt);
        var shape=font.createGlyphVector(pen.getFontRenderContext(),caption).getOutline();
        var b=shape.getBounds2D();
        double h=Math.min(height,b.getHeight()), w=Math.min(width,b.getWidth());
        var transform=AffineTransform.getTranslateInstance(216-w/2,(top+bottom-h)/2);
        transform.scale(w/b.getWidth(),h/b.getHeight());
        transform.translate(-b.getX(),-b.getY());
        var ink=transform.createTransformedShape(shape);
        pen.translate(0,4);
        pen.setColor(new Color(0x42051222,true));pen.fill(ink);
        pen.translate(0,-4);
        pen.setPaint(new GradientPaint(0,top,new Color(tint,true),0,bottom,new Color((0xe8<<24)|(tint&0xffffff),true)));
        pen.fill(ink);
    }
    private static int fade(int color,float strength){return alpha(color,(color>>>24)/255f*strength);}
    static void wallpaper(PhoneScreen s,GuiGraphicsExtractor g,HomeLayout model,float strength){
        s.landscape(g);if(strength<.01f)return;
        if(model.paper==0){
            round(g,4,4,116,214,5,fade(0x23091431,strength));
        }else{
            round(g,4,4,116,214,5,fade(model.paper==1?0x88230f41:0x95002543,strength));
            for(int band=0;band<3;band++){
                for(int x=5;x<119;x++){
                    int y=122+band*23+(int)(22*Math.sin(x*.032+band*.85+(model.paper==1?0:2)));
                    rect(g,x,y,1,1,fade(0x52ffffff,strength));
                    rect(g,x,y+1,1,214-y,fade(model.paper==1?0x5bfa6499:0x5b00b8c8,strength));
                }
            }
        }
        round(g,7,181,110,25,9,fade(0x1b050b18,strength));
    }
    static int alpha(int color,float t){return ((int)(Math.clamp(t,0f,1f)*255)<<24)|(color&0xffffff);}
    private static void stroke(GuiGraphicsExtractor g,int x,int y,int xx,int yy,int color){
        int n=Math.max(Math.abs(xx-x),Math.abs(yy-y));
        for(int i=0;i<=n;i++)rect(g,x+(xx-x)*i/Math.max(n,1),y+(yy-y)*i/Math.max(n,1),2,2,color);
    }
    static void mark(GuiGraphicsExtractor g,float t,int tint){
        g.pose().pushMatrix().translate(62,30).scale(.5f);
        try{
            round(g,-19,-25,38,44,14,0xff090d17);
            float breathe=(float)Math.sin(Math.PI*Math.min(t,1));
            int a=11+(int)(2*breathe);
            if(t<.54f){
                for(int dx:new int[]{-1,1})for(int dy:new int[]{-1,1}){
                    int x=dx*a-1,y=dy*a-1;
                    stroke(g,x,y,x-dx*5,y,tint);stroke(g,x,y,x,y-dy*5,tint);
                }
                rect(g,-7,-7,2,4,tint);rect(g,5,-7,2,4,tint);
                rect(g,0,-3,2,5,tint);rect(g,-2,0,3,2,tint);
                stroke(g,-6,4,-3,6,tint);stroke(g,-3,6,2,6,tint);stroke(g,2,6,4,4,tint);
                int y=-11+Math.round(22*t/.54f);
                rect(g,-11,y,22,2,0x9b4af5cb);
            }else if(t<.91f){
                float k=Math.min(1,(t-.54f)/.22f);
                float start=Math.min(1,k*3);
                stroke(g,-10,-1,-10+Math.round(start*6),-1+Math.round(start*6),0xff5affc1);
                if(k>.33f)stroke(g,-4,5,-4+Math.round((k-.33f)*19),5-Math.round((k-.33f)*19),0xff5affc1);
            }else{
                round(g,-7,-1,14,10,2,tint);
                rect(g,-7,-8,2,9,tint);rect(g,-6,-10,9,2,tint);rect(g,2,-9,2,5,tint);
                rect(g,-1,2,2,4,0xff181e2a);
            }
        }finally{g.pose().popMatrix();}
    }
}
