package dev.pocket.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.pocket.CameraFeed;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Schedule two independent world passes. Never enter LevelRenderer from one of
 * its own hooks: Iris, Sodium and other renderers may hold per-pass state. */
@Mixin(GameRenderer.class)
abstract class FrontRenderMixin {
    @WrapOperation(method="method_3188",at=@At(value="INVOKE",
        target="Lnet/minecraft/class_761;method_22710(Lnet/minecraft/class_9922;Lnet/minecraft/class_9779;ZLnet/minecraft/class_4184;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V"),
        remap=false,require=1)
    private void pocket$world(LevelRenderer world, GraphicsResourceAllocator allocator, DeltaTracker time,
                              boolean outline, Camera camera, Matrix4f view, Matrix4f projection,
                              Matrix4f culling, GpuBufferSlice fog, Vector4f color, boolean sky,
                              Operation<Void> original){
        CameraFeed.beforeWorld(allocator,time,camera,fog,color,sky);
        original.call(world,allocator,time,outline,camera,view,projection,culling,fog,color,sky);
    }
}