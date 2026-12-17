package dev.pocket;

import java.awt.image.BufferedImage;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Random;
import javax.imageio.ImageIO;

/** Spot detail at the actual visible crop, under the unchanged packet budget. */
public final class PortraitQualityTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    static BufferedImage image(int[] pixels,int w,int h){
        var out=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        out.setRGB(0,0,w,h,pixels,0,w);
        return out;
    }
    static BufferedImage scale(BufferedImage in,int w,int h){
        var out=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=out.createGraphics();
        try{
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(in,0,0,w,h,null);
        }finally{g.dispose();}
        return out;
    }
    static double error(BufferedImage a,BufferedImage b){
        long sum=0;
        for(int y=0;y<a.getHeight();y++)for(int x=0;x<a.getWidth();x++){
           int p=a.getRGB(x,y),q=b.getRGB(x,y);
           for(int c=0;c<24;c+=8){int d=(p>>>c&255)-(q>>>c&255);sum+=d*d;}
        }
        return sum/(3.0*a.getWidth()*a.getHeight());
    }
    static void bad(byte[] wrong){
        try{PortraitPictures.decode(wrong,wrong.length);throw new AssertionError("wrong size accepted");}
        catch(java.io.IOException expected){}
    }
    public static void main(String... args)throws Exception{
        int w=PortraitPictures.WIDTH,h=PortraitPictures.HEIGHT;
        check(w*h<=576*480,"second lens / frame pixel area increased");
        var chart=new BufferedImage(2*w,2*h,BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<2*h;y++)for(int x=0;x<2*w;x++){
           // Low complexity walls with a series of thin pixel-art markings.
           int shade=(x/160+y/144)%2==1?139:120;
           int stripe=(x/96)%3,yLocal=y%180;
           if(yLocal>56&&yLocal<79&&x%96<70){
               if((x/(stripe+3))%2==0)shade-=70;
           }
           if(yLocal>90&&yLocal<115&&(y/(stripe+2))%2==0)shade+=60;
           chart.setRGB(x,y,0xff000000|(shade<<16)|((shade+11)<<8)|(shade+8));
        }
        int crop=(int)(480*PortraitPictures.ASPECT);
        var legacy=new BufferedImage(576,480,BufferedImage.TYPE_INT_RGB);
        var rect=scale(chart,crop,480);
        var g=legacy.createGraphics();
        try{g.drawImage(rect,(576-crop)/2,0,null);}
        finally{g.dispose();}
        int[] old=legacy.getRGB(0,0,576,480,null,0,576);
        var oldBytes=Pictures.encodeFast(old,576,.58f,42000).data();
        var legacyDecoded=image(Pictures.decode(oldBytes,oldBytes.length),576,480);
        var oldVisible=scale(legacyDecoded.getSubimage((576-crop)/2,0,crop,480),w,h);
        var ref=scale(chart,w,h);
        var packet=PortraitPictures.encode(ref.getRGB(0,0,w,h,null,0,w),.58f,42000).data();
        var newVisible=image(PortraitPictures.decode(packet,packet.length),w,h);
        double oldError=error(ref,oldVisible),newError=error(ref,newVisible);
        check(newError<oldError*.75,"no material improvement to recovered center detail");
        System.out.println(String.format(java.util.Locale.ROOT,
          "PASS visible portrait fine-detail fixture: MSE %.1f to %.1f; JPEG %d to %d bytes under same 42KB hard cap",
          oldError,newError,oldBytes.length,packet.length));
        ByteBuffer rgba=ByteBuffer.allocate(w*h*4);
        for(int i=0;i<w*h;i++)rgba.putInt(i*4, i<w*(h/2)?0xff0000ff:0x0040f0ff);
        int[] color=PortraitPictures.sample(rgba,w,h);
        check(color[0]==0xff0040f0&&color[color.length-1]==0xffff0000,"channel order or vertical flip");
        int[] noise=new int[w*h];
        var rng=new Random(11);
        for(int i=0;i<noise.length;i++)noise[i]=rng.nextInt()|0xff000000;
        var bounded=PortraitPictures.encode(noise,.9f,42000).data();
        check(bounded.length<=42000&&PortraitPictures.isPortrait(PortraitPictures.decode(bounded,bounded.length)),"bounded compression");
        var invalid=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w,h+16,BufferedImage.TYPE_INT_RGB),"jpeg",invalid);
        bad(invalid.toByteArray());bad(new byte[42001]);bad(new byte[]{0,1,2,3});
        System.out.println("PASS RGB orientation, noisy-scene fallback within fragment limit and decode dimension gate");
    }
}