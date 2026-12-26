package dev.pocket.mixin;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererAccess {
    /** The gameplay camera, even while render queries are answered with the lens. */
    @Accessor("mainCamera") Camera pocket$camera();
    @Accessor("resourcePool") CrossFrameResourcePool pocket$pool();
}
