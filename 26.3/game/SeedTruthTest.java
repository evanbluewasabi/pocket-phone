package dev.pocket;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/** The seed map must agree with terrain that the running game really generates. */
public final class SeedTruthTest implements FabricClientGameTest {
    public void runTest(ClientGameTestContext c) {
        try (var world = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("1234")).create()) {
            String text = world.getServer().computeOnServer(server -> {
                var out = new StringBuilder();
                for (var dim : java.util.List.of(Level.OVERWORLD, Level.NETHER, Level.END)) {
                    String name = dim.identifier().toString();
                    var level = server.getLevel(dim);
                    var map = new SeedAtlas.Engine(level.getSeed(), name);
                    int n = 0, biome = 0, height = 0, far = 0;
                    var offsets = new java.util.TreeMap<Integer, Integer>();
                    var random = new java.util.Random(5);
                    for (int i = 0; i < 40; i++) {
                        int x = i == 0 ? 222 : random.nextInt(9000) - 4500, z = i == 0 ? 32 : random.nextInt(9000) - 4500;
                        var chunk = level.getChunk(x >> 4, z >> 4, ChunkStatus.TERRAIN);
                        int real = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x & 15, z & 15) + 1, ours = map.height(x, z);
                        int y = name.endsWith("nether") ? 44 : Math.max(63, real);
                        String a = level.getBiome(new BlockPos(x, y, z)).unwrapKey().orElseThrow().identifier().getPath(), b = map.biome(x, y, z);
                        if (map.columnHeight(x, z) != real) out.append("MISMATCH without tags ").append(x).append(' ').append(z).append('\n');
                        n++;
                        if (a.equals(b)) biome++; else out.append("  biome ").append(x).append(' ').append(z).append(' ').append(a).append(" vs ").append(b).append('\n');
                        if (real == ours) height++; else far = Math.max(far, Math.abs(real - ours));
                        if (dim == Level.OVERWORLD) offsets.merge(real - (int) map.density.sampleValue(map.router.chunkSurfaceLevel(), x, 0, z), 1, Integer::sum);
                        if (i == 0) out.append("  first ").append(real).append(' ').append(a).append('\n');
                    }
                    out.append("Seed truth ").append(name).append(": biome ").append(biome).append('/').append(n).append(", height ").append(height)
                        .append('/').append(n).append(", worst ").append(far).append(", real minus fast preview ").append(offsets).append('\n');
                    if (biome != n || height != n) out.append("MISMATCH\n");
                }
                return out.toString();
            });
            System.out.println("PASS-CHECK\n" + text);
            if (text.contains("MISMATCH")) throw new AssertionError("seed map differs from the game");
            System.out.println("PASS seed map equals generated terrain in all three dimensions\nPASS pocket studio game smoke test");
        }
    }
}
