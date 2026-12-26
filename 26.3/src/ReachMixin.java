package dev.pocket.mixin;
import dev.pocket.Suite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class ReachMixin {
 @Inject(method="setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V",at=@At("TAIL"))
 private void pocket$reach(AvatarRenderState state,CallbackInfo ci){
    boolean call=dev.pocket.CameraFeed.renderingFront(); if(!call&&!Suite.selfie())return;
    var player=Minecraft.getInstance().player;
    if(player==null||state.id!=player.getId())return;
    var model=(PlayerModel)(Object)this;
    boolean left=state.mainArm==HumanoidArm.RIGHT;
    var arm=left?model.leftArm:model.rightArm;
    // The wrist sits ten model units below the shoulder pivot. Reach beyond
    // the lens (about 21 units) so the wrist cap stays out of the shot.
    // PlayerModel resets scales before each pose, including the sleeve.
    if(call){arm.yScale=2.72f; arm.xRot=-1.41f+model.head.xRot*.54f;arm.yRot=model.head.yRot+(left?-.24f:.24f);arm.zRot=0;return;}
    arm.yScale=2.6f;
    arm.xRot=-1.54f+model.head.xRot;
    arm.yRot=model.head.yRot+(left?.15f:-.15f);
    arm.zRot=0;
 }
}