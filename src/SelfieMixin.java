package dev.pocket.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import net.minecraft.client.Camera;
import dev.pocket.Suite;

@Mixin(Camera.class)
abstract class SelfieMixin {
    // Change the requested distance before vanilla tests for obstructing blocks.
    @ModifyVariable(method="method_19318(F)F",at=@At("HEAD"),argsOnly=true,ordinal=0,remap=false)
    private float pocket$portraitDistance(float distance) {
        return Suite.selfie() ? distance*.37f : distance;
    }
}
