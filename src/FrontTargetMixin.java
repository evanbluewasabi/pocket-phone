package dev.pocket.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.pocket.CameraFeed;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class FrontTargetMixin {
    @Inject(method="method_1522",at=@At("HEAD"),remap=false,cancellable=true)
    private void pocket$surface(CallbackInfoReturnable<RenderTarget> ci){
        var surface=CameraFeed.frontSurface();
        if(surface!=null)ci.setReturnValue(surface);
    }
}