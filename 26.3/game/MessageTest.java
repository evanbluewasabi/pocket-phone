package dev.pocket;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

public final class MessageTest implements FabricClientGameTest {
    public void runTest(ClientGameTestContext c) {
        try (var world = c.worldBuilder().create()) {
            world.getConnection().waitForChunksDownload();
            c.getInput().resizeWindow(1280, 800);c.waitTicks(5);
            c.getInput().pressKey(InputConstants.KEY_J);c.waitFor(m -> PocketClient.raised(), 100);c.waitTicks(12);
            c.getInput().pressKey(InputConstants.KEY_LALT);c.waitForScreen(PhoneScreen.class);c.waitTicks(10);
            PhoneTest.unlock(c);PhoneTest.mockFind(c);
            System.out.println("PASS pocket studio game smoke test");
        }
    }
}
