package dev.pocket;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;

/** Test clients never take focus from the desktop, so tell the game its window is active. */
final class Active {
    static void on(Minecraft m) {
        try {
            var f = Window.class.getDeclaredField("focused");
            f.setAccessible(true);
            f.setBoolean(m.getWindow(), true);
        } catch (ReflectiveOperationException e) {throw new AssertionError(e);}
    }
}
