package dev.pocket.mixin;

import dev.pocket.CameraFeed;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Loaded sections stay centred on, and sorted for, the player. The lens is an arm's length
 * away, and moving them for it would rebuild the edge of the world twice every frame. */
@Mixin(LevelRenderer.class)
abstract class FrontSectionsMixin {
    @Inject(method="repositionCamera",at=@At("HEAD"),cancellable=true)
    private void pocket$stay(CameraRenderState camera,CallbackInfo ci){
        if(CameraFeed.renderingFront())ci.cancel();
    }

    @Inject(method="scheduleTranslucentSectionResort",at=@At("HEAD"),cancellable=true)
    private void pocket$keepOrder(Vec3 camera,CallbackInfo ci){
        if(CameraFeed.renderingFront())ci.cancel();
    }
}
