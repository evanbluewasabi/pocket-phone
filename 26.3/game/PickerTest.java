package dev.pocket;

import java.nio.file.*;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Real Windows file dialogs, answered by picker.py: choose, cancel, choose from a worker thread. */
public final class PickerTest implements FabricClientGameTest {
    public void runTest(ClientGameTestContext c) {
        for (int round = 0; round < 3; round++) {
            var answer = new CompletableFuture<String>();
            int n = round;
            if (n < 2) c.runOnClient(m -> FilePicker.open("Pocket pick " + n, true, p -> answer.complete(String.valueOf(p)), () -> answer.complete("FAILED")));
            else Thread.startVirtualThread(() -> {
                try {answer.complete(FilePicker.await("Pocket pick " + n, false));} catch (Exception e) {answer.complete("FAILED " + e);}
            });
            if (n == 1) {
                c.waitTicks(100);
                if (answer.isDone()) throw new AssertionError("cancel must not select: " + answer.join());
                continue;
            }
            c.waitFor(m -> answer.isDone(), 400);
            String got = answer.join();
            if (!got.endsWith("pick me \u00e9.png") || !Files.exists(Path.of(got))) throw new AssertionError("picked " + got);
            System.out.println("PASS file dialog round " + n);
        }
        System.out.println("PASS choose, cancel then choose again\nPASS pocket studio game smoke test");
    }
}
