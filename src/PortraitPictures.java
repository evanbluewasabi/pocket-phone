package dev.pocket;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** The center crop the held phone actually shows. Same pixel budget as the
 * legacy 6:5 image, redistributed into vertical resolution. */
final class PortraitPictures {
    static final int WIDTH=432, HEIGHT=624, SMALL_W=288, SMALL_H=416;
    static final float ASPECT=(float)WIDTH/HEIGHT;
    private PortraitPictures(){}
    static boolean isPortrait(int[] pixels){
        return pixels!=null&&(pixels.length==WIDTH*HEIGHT||pixels.length==SMALL_W*SMALL_H);
    }
    static int width(int[] p){
        if(p.length==WIDTH*HEIGHT)return WIDTH;
        if(p.length==SMALL_W*SMALL_H)return SMALL_W;
        return Pictures.width(p);
    }
    static int height(int[] p){
        int w=width(p);
        return isPortrait(p)?w*13/9:w*5/6;
    }

    static int[] sample(ByteBuffer bytes,int w,int h){
        bytes.order(java.nio.ByteOrder.BIG_ENDIAN);
        int[] pixels=new int[WIDTH*HEIGHT];
        int[] left=new int[WIDTH],right=new int[WIDTH],frac=new int[WIDTH];
        double dx=(double)w/WIDTH,dy=(double)h/HEIGHT;
        for(int x=0;x<WIDTH;x++){
            double cx=Math.clamp(dx*(x+.5)-.5,0,w-1);
            left[x]=(int)cx;right[x]=Math.min(w-1,left[x]+1);frac[x]=(int)((cx-left[x])*256);
        }
        for(int y=0;y<HEIGHT;y++){
            double cy=Math.clamp(dy*(y+.5)-.5,0,h-1);
            int a=(int)cy,b=Math.min(h-1,a+1),q=(int)((cy-a)*256);
            int rowA=(h-1-a)*w,rowB=(h-1-b)*w;
            for(int x=0;x<WIDTH;x++){
                int p=mix(bytes.getInt(4*(rowA+left[x]))>>>8,bytes.getInt(4*(rowA+right[x]))>>>8,frac[x]);
                int r=mix(bytes.getInt(4*(rowB+left[x]))>>>8,bytes.getInt(4*(rowB+right[x]))>>>8,frac[x]);
                pixels[y*WIDTH+x]=0xff000000|mix(p,r,q);
            }
        }
        return pixels;
    }
    private static int mix(int a,int b,int q){
        int aa=256-q;
        return (((a&0xff00ff)*aa+(b&0xff00ff)*q)>>>8)&0xff00ff
             | (((a&0x00ff00)*aa+(b&0x00ff00)*q)>>>8)&0x00ff00;
    }

    record Encoded(byte[] data,int firstSize){}
    static Encoded encode(int[] pixels,float quality,int max) throws IOException{
        if(pixels.length!=WIDTH*HEIGHT)throw new IOException("Unsupported capture shape");
        var full=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB);
        full.setRGB(0,0,WIDTH,HEIGHT,pixels,0,WIDTH);
        byte[] data=jpeg(full,quality);
        int n=data.length;
        if(n>max)data=jpeg(full,Math.min(.58f,quality*.76f));
        if(data.length>max){
            var small=new BufferedImage(SMALL_W,SMALL_H,BufferedImage.TYPE_INT_RGB);
            Graphics2D g=small.createGraphics();
            try{
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(full,0,0,SMALL_W,SMALL_H,null);
            }finally{g.dispose();}
            data=jpeg(small,.47f);
        }
        if(data.length>max)throw new IOException("Portrait exceeds transport budget");
        return new Encoded(data,n);
    }
    private static byte[] jpeg(BufferedImage image,float quality)throws IOException{
        var writer=ImageIO.getImageWritersByFormatName("jpeg").next();
        var bytes=new ByteArrayOutputStream(24000);
        try(var out=new MemoryCacheImageOutputStream(bytes)){
            var params=writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(quality);
            writer.setOutput(out);
            writer.write(null,new IIOImage(image,null,null),params);
        }finally{writer.dispose();}
        return bytes.toByteArray();
    }
    static int[] decode(byte[] bytes,int len)throws IOException{
        if(len<4||len>42000)throw new IOException("Unsupported portrait length");
        var reader=ImageIO.getImageReadersByFormatName("jpeg").next();
        try(var in=new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes,0,len))){
            reader.setInput(in,true,true);
            int w=reader.getWidth(0),h=reader.getHeight(0);
            if(!((w==WIDTH&&h==HEIGHT)||(w==SMALL_W&&h==SMALL_H)))
                throw new IOException("Unsupported portrait dimensions");
            return reader.read(0).getRGB(0,0,w,h,null,0,w);
        }finally{reader.dispose();}
    }
}