package dev.pocket.mixin;

import dev.pocket.CameraFeed;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Render queries during the selfie pass refer to the selfie lens. Everywhere
 * else the user and other mods still see the unmodified gameplay camera. */
@Mixin(GameRenderer.class)
abstract class FrontCameraContextMixin {
    @Inject(method="method_19418",at=@At("HEAD"),remap=false,cancellable=true)
    private void pocket$lens(CallbackInfoReturnable<Camera> ci){
        var lens=CameraFeed.renderCamera();
        if(lens!=null)ci.setReturnValue(lens);
    }
}