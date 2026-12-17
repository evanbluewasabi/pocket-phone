package dev.pocket;

import java.util.*;
import static dev.pocket.SeedAtlas.*;

// Standalone: same named 1.21.11 Minecraft + dependency classpath as the client.
// No live game, account, saves, or network required.
public final class SeedAtlasTest {
    static void check(boolean b,String reason){if(!b)throw new AssertionError(reason);}
    static Frame await(SeedAtlas map,View view,boolean refine)throws InterruptedException{
        long limit=System.nanoTime()+30_000_000_000L;
        while(System.nanoTime()<limit){
            var frame=map.request(view);
            if(frame!=null){
                check(frame.view().equals(view),"stale frame");
                check(!frame.failed(),"map unavailable");
                if(!refine||frame.refined()){
                    check(frame.colors().length==W*H&&!frame.biome(view.x(),view.z()).isBlank(),"incomplete");
                    return frame;
                }
            }
            Thread.sleep(20);
        }
        throw new AssertionError("terrain timeout");
    }

    public static void main(String[] args)throws Exception {
        check(parse("  0 ")==0&&parse("-9223372036854775808")==Long.MIN_VALUE,"signed seed bounds");
        check(parse("Minecraft")=="Minecraft".hashCode(),"text seed");
        for(String s:List.of("","    ","9223372036854775808")){
            try{parse(s);throw new AssertionError("invalid seed");}
            catch(IllegalArgumentException expected){}
        }
        check(!supported("example:custom")&&!supported("example:overworld"),"custom dimension");
        for(int s=1;s<=32;s*=2)for(int n=-800;n<800;n++){
            var view=View.at(0,OVER,s,n,70,-n);
            check(view.u(n)>=54&&view.u(n)+54<=W&&view.v(-n)>=43&&view.v(-n)+43<=H,"map bounds");
            check(Math.abs(n-view.bx(view.u(n)))<=s/2,"projection");
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var reference=new Engine(1234L,OVER);
        check(reference.height(222,32)==42&&reference.biome(222,63,32).equals("deep_ocean"),"vanilla sample");
        var map=new SeedAtlas();
        long start=System.nanoTime();
        var view=View.at(1234L,OVER,4,222,70,32);
        var first=await(map,view,false);
        System.out.println("Local preview ms: "+(System.nanoTime()-start)/1e6);
        var better=await(map,view,true);
        check(better.biome(222,32).equals("deep_ocean"),"mapped reference");
        check(Arrays.stream(better.colors()).distinct().count()>8,"terrain colors");
        check(map.request(view)==better,"cached frame");
        System.out.println("Refined ms: "+(System.nanoTime()-start)/1e6);
        var other=await(map,View.at(12345L,OVER,4,222,70,32),false);
        check(!Arrays.equals(first.colors(),other.colors()),"different seeds");
        for(int i=1;i<30;i++)map.request(View.at(12345L,END,4,i*4096,70,0));
        var nether=await(map,View.at(12345L,NETHER,4,-913,44,611),true);
        check(nether.view().layer()==44&&Arrays.stream(nether.colors()).distinct().count()>1,"nether slice");
        var end=await(map,View.at(12345L,END,4,0,60,0),true);
        check(end.biome(0,0).equals("the_end")&&end.biome(180,140).equals("void"),"end island");
        map.clear();
        check(map.request(view)==null,"clear old session");
        map.clear();
        System.out.println("SeedAtlas tests passed");
    }
}
