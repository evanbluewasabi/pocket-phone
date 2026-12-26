package dev.pocket.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pocket.CameraFeed;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelExtractor.class)
abstract class FrontExtractMixin {
    @WrapOperation(method="extract",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/SectionUpdateTracker;repositionCamera(Lnet/minecraft/core/SectionPos;)V"))
    private void pocket$stay(SectionUpdateTracker tracker,SectionPos camera,Operation<Void> original){
        if(!CameraFeed.renderingFront())original.call(tracker,camera);
    }
}
