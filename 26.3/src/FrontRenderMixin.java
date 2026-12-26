package dev.pocket.mixin;

import dev.pocket.CameraFeed;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Schedule two independent world passes. The lens pass finishes before the game starts to
 * extract its own frame: Iris, Sodium and other renderers may hold per-pass state. */
@Mixin(GameRenderer.class)
abstract class FrontRenderMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method="extract",at=@At("HEAD"))
    private void pocket$world(DeltaTracker time,boolean advanceGameTime,CallbackInfo ci){
        if(advanceGameTime&&this.minecraft.level!=null&&this.minecraft.isGameLoadFinished())CameraFeed.beforeWorld(time);
    }
}
