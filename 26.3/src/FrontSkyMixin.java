package dev.pocket.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The sky remembers the picture it was created for. Ask again, so the lens gets its own sky
 * and a sky first created during a lens pass still ends up on the game's screen. */
@Mixin(SkyRenderer.class)
abstract class FrontSkyMixin {
    @ModifyExpressionValue(method="render",at=@At(value="FIELD",opcode=Opcodes.GETFIELD,
        target="Lnet/minecraft/client/renderer/SkyRenderer;renderTarget:Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
    private RenderTarget pocket$surface(RenderTarget remembered){
        return Minecraft.getInstance().gameRenderer.mainRenderTarget();
    }
}
