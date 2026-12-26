package dev.pocket.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.pocket.CameraFeed;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Render queries during the selfie pass refer to the selfie lens and its picture.
 * Everywhere else the user and other mods still see the unmodified gameplay camera. */
@Mixin(GameRenderer.class)
abstract class FrontCameraContextMixin {
    @Inject(method="mainCamera",at=@At("HEAD"),cancellable=true)
    private void pocket$lens(CallbackInfoReturnable<Camera> ci){
        var lens=CameraFeed.renderCamera();
        if(lens!=null)ci.setReturnValue(lens);
    }

    @Inject(method="mainRenderTarget",at=@At("HEAD"),cancellable=true)
    private void pocket$surface(CallbackInfoReturnable<RenderTarget> ci){
        var surface=CameraFeed.frontSurface();
        if(surface!=null)ci.setReturnValue(surface);
    }
}
