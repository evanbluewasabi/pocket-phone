package dev.pocket;

import java.io.IOException;

/** Parse only enough Annex B to enforce fixed bounded portrait geometry before
 * sending untrusted peer data into the OS codec. No frame allocation here. */
final class AvcPacket {
    record Info(boolean key,boolean sps,boolean pps){}
    static Info inspect(byte[] p,int len)throws IOException{
        if(len<6||len>NativeVideo.MAX_AU||len>p.length||start(p,0,len)!=0)throw bad();
        boolean key=false,sps=false,pps=false,frame=false;
        int n=0,at=0;
        while(at<len){
            if(++n>64)throw bad();
            int begin=at+(p[at+2]==1?3:4);
            if(begin>=len||(p[begin]&128)!=0)throw bad();
            int end=start(p,begin+1,len);if(end<0)end=len;
            int kind=p[begin]&31;
            switch(kind){
                case 7 -> {if(end-begin>256)throw bad();checkSps(p,begin+1,end);sps=true;}
                case 8 -> {if(end-begin>128)throw bad();Bit r=new Bit(p,begin+1,end);if(r.ue()>15||r.ue()>3)throw bad();pps=true;}
                case 1,5 -> {
                    Bit r=new Bit(p,begin+1,end);
                    if(r.ue()>=27*39||r.ue()>9||r.ue()>15)throw bad();
                    frame=true;key|=kind==5;
                }
                case 6,9,12 -> { }
                default -> throw bad();
            }
            at=end;
        }
        if(!frame)throw bad();
        return new Info(key,sps,pps);
    }
    private static int start(byte[] p,int i,int n){
        for(;i+2<n;i++)if(p[i]==0&&p[i+1]==0&&
            (p[i+2]==1||p[i+2]==0&&i+3<n&&p[i+3]==1))return i;
        return -1;
    }
    private static void checkSps(byte[] p,int a,int b)throws IOException{
        var r=new Bit(p,a,b);
        int profile=r.bits(8);r.bits(8);int level=r.bits(8);
        if(profile!=66||level>42||r.ue()>3||r.ue()>12)throw bad();
        int poc=r.ue();
        if(poc==0){if(r.ue()>12)throw bad();}
        else if(poc==1){
            r.bits(1);r.ue();r.ue();int count=r.ue();
            if(count>64)throw bad();while(count-->0)r.ue();
        }else if(poc!=2)throw bad();
        if(r.ue()>4)throw bad();
        r.bits(1);
        // Exact coded dimensions, progressive, no geometry-changing crop.
        if(r.ue()!=26||r.ue()!=38||r.bits(1)!=1)throw bad();
        r.bits(1);
        if(r.bits(1)!=0)for(int i=0;i<4;i++)if(r.ue()!=0)throw bad();
    }
    private static IOException bad(){return new IOException("Unsupported call video frame");}
    private static final class Bit{
        final byte[] p;final int end;
        int at,count,value,zeros;
        Bit(byte[] p,int at,int end){this.p=p;this.at=at;this.end=end;}
        int bits(int n)throws IOException{
            int x=0;
            while(n-->0){
                if(count==0){
                    if(at>=end)throw bad();
                    int now=p[at++]&255;
                    if(zeros>=2&&now==3){if(at>=end)throw bad();now=p[at++]&255;zeros=0;}
                    zeros=now==0?zeros+1:0;value=now;count=8;
                }
                x=x<<1|(value>>--count&1);
            }
            return x;
        }
        int ue()throws IOException{
            int n=0;
            while(bits(1)==0)if(++n>20)throw bad();
            return (1<<n)-1+bits(n);
        }
    }
}