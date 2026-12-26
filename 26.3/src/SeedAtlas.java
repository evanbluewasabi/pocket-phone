package dev.pocket;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * A read-only sampler of a fresh normal vanilla world, not the connected level.
 * The only seed source is the local editor. No chunks, files, or network calls.
 * Worker publishes immutable frames; textures belong to the render thread.
 */
final class SeedAtlas {
    static final int W=128, H=112;
    static final String OVER="minecraft:overworld", NETHER="minecraft:the_nether", END="minecraft:the_end";

    static long parse(String value) {
        String s=value.trim();
        if(s.isEmpty())throw new IllegalArgumentException("Enter a world seed");
        if(s.matches("[+-]?[0-9]+"))return Long.parseLong(s);
        return s.hashCode(); // Vanilla text seed
    }
    static boolean supported(String dim) {
        return OVER.equals(dim)||NETHER.equals(dim)||END.equals(dim);
    }
    private static int snap(int coordinate,int step) {
        int span=16*step;
        return Math.floorDiv(coordinate+span/2,span)*span;
    }
    record View(long seed,String dim,int step,int x,int z,int layer) {
        static View at(long seed,String dim,int step,int x,int y,int z) {
            return new View(seed,dim,step,snap(x,step),snap(z,step),NETHER.equals(dim)?Math.clamp(y,0,127):0);
        }
        int u(int bx){return W/2+Math.round((bx-x)/(float)step);}
        int v(int bz){return H/2+Math.round((bz-z)/(float)step);}
        int bx(int u){return x+(u-W/2)*step;}
        int bz(int v){return z+(v-H/2)*step;}
    }
    record Frame(View view,int[] colors,String[] names,boolean refined) {
        boolean failed(){return colors==null;}
        String biome(int x,int z){return names[view.u(x)+W*view.v(z)];}
    }

    // At most one job and one replacement; moving or zooming discards obsolete work.
    private static final ExecutorService pool=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"Pocket - local terrain");
        t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;
    });
    private volatile View wanted;
    private volatile Frame frame;
    private boolean busy;
    private long session;
    private Engine cache;
    synchronized Frame request(View v) {
        if(!v.equals(wanted)){
            wanted=v;frame=null;
            if(!busy){busy=true;pool.execute(this::work);}
        }
        return frame;
    }
    synchronized void clear(){
        wanted=null;frame=null;cache=null;session++;
    }
    private synchronized void publish(Frame f) {
        if(wanted==f.view)frame=f;
    }
    private void work(){
        while(true){
            View v;Engine engine;long token;
            synchronized(this){
                v=wanted;engine=cache;token=session;
                if(v==null||frame!=null){busy=false;return;}
            }
            try{
                if(!supported(v.dim))throw new IllegalArgumentException("Custom dimension");
                if(engine==null||engine.seed!=v.seed||!engine.dim.equals(v.dim)){
                    engine=new Engine(v.seed,v.dim);
                    synchronized(this){if(session==token)cache=engine;}
                }
                render(v,engine,false);
                if(wanted==v&&!NETHER.equals(v.dim))render(v,engine,true);
            }catch(RuntimeException|LinkageError ex){
                // Incompatible registry/mod: keep the map and pins usable without logging the seed.
                if(frame==null)publish(new Frame(v,null,null,false));
            }
        }
    }

    private static class Vanilla {
        static final net.minecraft.core.HolderLookup.Provider lookup=VanillaRegistries.createWorldLookup();
        static final WorldDimensions dims=WorldPresets.createNormalWorldDimensions(lookup);
    }
    static final class Engine {
        final long seed;
        final String dim;
        final NoiseBasedChunkGenerator gen;
        final RandomState state;
        final NoiseRouter router;
        final DensitySamplerSet density;
        final LevelHeightAccessor range;
        final BiomeManager biomes;
        final Map<Long,Integer> cache=new LinkedHashMap<>(1024,.75f,true){
            protected boolean removeEldestEntry(Map.Entry<Long,Integer> e){return size()>4096;}
        };
        Engine(long seed,String dim) {
            this.seed=seed;this.dim=dim;
            boolean nether=NETHER.equals(dim),end=END.equals(dim);
            gen=(NoiseBasedChunkGenerator)Vanilla.dims.get(nether?LevelStem.NETHER:end?LevelStem.END:LevelStem.OVERWORLD)
                    .orElseThrow().generator();
            state=RandomState.create(Vanilla.lookup.lookupOrThrow(net.minecraft.core.registries.Registries.NOISE),
                    seed,gen.generatorSettings().value());
            router=gen.generatorSettings().value().noiseRouter();
            SamplerContext context=SamplerContext.builder().enableCaches().build();
            density=state.samplersWithContext(context);
            var climate=state.createClimateSampler(context);
            range=LevelHeightAccessor.create(gen.getMinY(),gen.getGenDepth());
            biomes=new BiomeManager(gen.getBiomeSource().createResolver(climate),
                    BiomeManager.obfuscateSeed(seed));
        }
        int height(int x,int z) {
            long key=((long)x<<32)|(z&0xffffffffL);
            Integer h=cache.get(key);
            if(h==null){
                h=tagged()?gen.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,range,state):columnHeight(x,z);
                cache.put(key,h);
            }
            return h;
        }
        // 26.x height maps read block tags, which come from the server. An older or
        // translated server may not send them, and every column would look empty.
        private static boolean tagged(){
            return net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()
                    .is(net.minecraft.tags.BlockTags.BLOCKS_MOTION_IN_HEIGHTMAP_NO_LEAVES);
        }
        int columnHeight(int x,int z){
            var column=gen.getBaseColumn(x,z,range,state);
            for(int y=range.getMaxY();y>=range.getMinY();y--){
                var block=column.getBlock(y);
                if(!block.isAir()&&block.getFluidState().isEmpty())return y+1;
            }
            return range.getMinY();
        }
        String biome(int x,int y,int z) {
            return biomes.getBiome(new BlockPos(x,y,z)).unwrapKey().orElseThrow().identifier().getPath();
        }
    }

    // Slow column samples only on a grid; interpolate height, not biome, between samples.
    private void render(View v,Engine e,boolean refine){
        final int stride=4,cols=W/stride+1;
        boolean nether=NETHER.equals(v.dim),end=END.equals(v.dim);
        int[] grid=new int[cols*(H/stride+1)];
        if(refine)for(int z=0;z<=H;z+=stride)for(int x=0;x<=W;x+=stride){
            if(wanted!=v)return;
            grid[z/stride*cols+x/stride]=e.height(v.bx(x),v.bz(z));
        }
        int[] colors=new int[W*H],up=new int[W];
        String[] names=new String[W*H];
        for(int j=0;j<H;j++){
            if(wanted!=v)return;
            int left=0;
            for(int i=0;i<W;i++){
                int x=v.bx(i),z=v.bz(j),k=j*W+i,h;
                if(refine){
                    int a=i/stride+j/stride*cols,dx=i%stride,dz=j%stride;
                    int top=grid[a]*(stride-dx)+grid[a+1]*dx;
                    int bottom=grid[a+cols]*(stride-dx)+grid[a+cols+1]*dx;
                    h=Math.round((top*(stride-dz)+bottom*dz)/(float)(stride*stride));
                }else if(nether||end){
                    double density=e.density.sampleValue(e.router.finalDensity(),x,nether?v.layer:64,z);
                    h=density>0?64:0;
                }else{
                    // Fast preview only: the preliminary surface is below the final ground.
                    h=(int)e.density.sampleValue(e.router.chunkSurfaceLevel(),x,0,z)+15;
                }
                String biome=e.biome(x,nether?v.layer:Math.max(63,h),z);
                names[k]=end&&h<32?"void":biome;
                int slope=(i==0?0:h-left)+(j==0?0:h-up[i]);
                int tone=Math.clamp(slope*2/v.step,-21,18);
                up[i]=h;left=h;
                if(nether)colors[k]=shade(palette(biome),h==0?-36:13);
                else if(end)colors[k]=h<32?0xff252440:shade(palette(biome),tone);
                else if(h<63||biome.contains("ocean")||biome.endsWith("river")){
                    int base=biome.contains("frozen")?0xffacdeef:biome.contains("warm")?0xff4ac7cb:0xff58aadf;
                    colors[k]=shade(base,Math.clamp(h-62,-42,4));
                }else colors[k]=shade(palette(biome),tone+Math.min(20,(h-63)/4));
            }
        }
        publish(new Frame(v,colors,names,refine||nether));
    }

    static int shade(int color,int offset){
        return 0xff000000|(Math.clamp((color>>16&255)+offset,0,255)<<16)
            |(Math.clamp((color>>8&255)+offset,0,255)<<8)|Math.clamp((color&255)+offset,0,255);
    }
    static int palette(String b){
        if(b.startsWith("end_")||b.equals("the_end")||b.equals("small_end_islands"))
            return b.equals("end_highlands")?0xffefe4a6:0xffd1c28a;
        if(b.contains("snow")||b.contains("frozen")||b.contains("ice")||b.contains("peak"))return 0xffdbe8ec;
        if(b.contains("beach")||b.equals("desert"))return 0xffefd28b;
        if(b.contains("badlands"))return 0xffdc875a;
        if(b.contains("savanna"))return 0xffc7bd65;
        if(b.contains("jungle"))return 0xff37865b;
        if(b.contains("taiga"))return 0xff548679;
        if(b.contains("swamp"))return 0xff689468;
        if(b.contains("forest")&&!b.equals("warped_forest")&&!b.equals("crimson_forest"))
            return b.equals("dark_forest")?0xff427555:0xff67a969;
        return switch(b){
            case "cherry_grove" -> 0xffe8aac6;
            case "mushroom_fields" -> 0xffb692c7;
            case "stony_shore","windswept_hills","windswept_gravelly_hills" -> 0xff9fa493;
            case "meadow" -> 0xffa4d881;
            case "nether_wastes" -> 0xffb06152;
            case "crimson_forest" -> 0xffc54a61;
            case "basalt_deltas" -> 0xff71687d;
            case "soul_sand_valley" -> 0xffae8b68;
            case "warped_forest" -> 0xff46a69b;
            default -> 0xffa3cf80;
        };
    }
}
