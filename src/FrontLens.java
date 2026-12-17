package dev.pocket;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

/** Render-time camera only: no changes to the player, options, mouse or the world's active camera. */
final class FrontLens extends Camera implements AutoCloseable {
    final TextureTarget target = new TextureTarget("Pocket selfie",576,480,true);
    private final PerspectiveProjectionMatrixBuffer projection = new PerspectiveProjectionMatrixBuffer("Pocket selfie");
    private final CameraRenderState state = new CameraRenderState();
    private static final class ShaderPack {
        static final Object api;
        static final java.lang.reflect.Method loaded;
        static {
            Object instance=null;
            java.lang.reflect.Method method=null;
            if (FabricLoader.getInstance().isModLoaded("iris")){
                try{
                    Class<?> c=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    instance=c.getMethod("getInstance").invoke(null);
                    method=c.getMethod("isShaderPackInUse");
                }catch(ReflectiveOperationException | LinkageError ignored){}
            }
            api=instance;loaded=method;
        }
    }

    private float lensAspect=1.2f;
    void sizeFor(Minecraft mc, boolean portrait){
        lensAspect=portrait?PortraitPictures.ASPECT:1.2f;
        boolean shaders=false;
        if(ShaderPack.loaded!=null){
            try {shaders=(Boolean)ShaderPack.loaded.invoke(ShaderPack.api);}
            catch(ReflectiveOperationException | LinkageError ignored){}
        }
        // A shaderpack can allocate screen-space targets using window dimensions.
        // Match those targets without changing either the game window or the lens FOV.
        var game=mc.getMainRenderTarget();
        int w=shaders?game.width:portrait?PortraitPictures.WIDTH:576;
        int h=shaders?game.height:portrait?PortraitPictures.HEIGHT:480;
        if(w!=target.width||h!=target.height)target.resize(w,h);
    }

    @Override public boolean isDetached(){return true;}

    private void place(Minecraft mc, Camera main) {
        float partial=main.getPartialTickTime();
        var player=mc.player;
        super.setup(mc.level,player,false,false,partial);
        // Relative to the avatar's interpolated gaze, not the game window. A wrist
        // just below eye height, off to the holding side, frames the face and torso.
        float yaw=player.getViewYRot(partial);
        float pitch=Math.clamp(player.getViewXRot(partial)*.54f,-38f,42f);
        float scale=player.getScale();
        Vec3 eye=player.getEyePosition(partial);
        Vec3 forward=Vec3.directionFromRotation(pitch,yaw);
        Vec3 side=Vec3.directionFromRotation(0,yaw-90);
        int hand=player.getMainArm()==HumanoidArm.RIGHT?1:-1;
        Vec3 desired=forward.scale(1.40).add(side.scale(hand*.46)).add(0,-.36,0).scale(scale);
        // Keep the lens on the player's side of solid walls.
        var hit=mc.level.clip(new ClipContext(eye,eye.add(desired),ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,player));
        if(hit.getType()!=HitResult.Type.MISS)
            desired=desired.normalize().scale(Math.max(.01,eye.distanceTo(hit.getLocation())-.12*scale));
        setPosition(eye.add(desired));
        Vec3 look=eye.add(0,.013*scale,0).subtract(position());
        setRotation((float)Math.toDegrees(Math.atan2(-look.x,look.z)),
            (float)Math.toDegrees(Math.atan2(-look.y,look.horizontalDistance())));
        state.pos=position();state.blockPos=blockPosition();state.orientation=new Quaternionf(rotation());
        state.initialized=true;state.entityPos=player.getPosition(partial);
    }

    void render(Minecraft mc, GraphicsResourceAllocator pool, DeltaTracker time, Camera main,
                GpuBufferSlice fog,Vector4f color,boolean sky){
        place(mc,main);
        var scene=mc.gameRenderer.getLevelRenderState();
        var camera=scene.cameraRenderState;
        var oldProjection=RenderSystem.getProjectionMatrixBuffer();
        var oldType=RenderSystem.getProjectionType();
        var oldFog=RenderSystem.getShaderFog();
        var oldColorTarget=RenderSystem.outputColorTextureOverride;
        var oldDepthTarget=RenderSystem.outputDepthTextureOverride;
        float aspect=(float)target.width/target.height;
        double vertical=2*Math.atan(Math.tan(Math.toRadians(91)*.5)*Math.max(1,lensAspect/aspect));
        var proj=new Matrix4f().setPerspective((float)vertical,aspect,.05f,mc.gameRenderer.getDepthFar());
        var view=new Matrix4f().rotation(new Quaternionf(rotation()).conjugate());
        try{
            scene.cameraRenderState=state;
            RenderSystem.setProjectionMatrix(projection.getBuffer(proj),ProjectionType.PERSPECTIVE);
            mc.levelRenderer.renderLevel(pool,time,false,this,view,proj,new Matrix4f(proj),fog,new Vector4f(color),sky);
        }finally{
            scene.cameraRenderState=camera;
            RenderSystem.outputColorTextureOverride=oldColorTarget;
            RenderSystem.outputDepthTextureOverride=oldDepthTarget;
            RenderSystem.setShaderFog(oldFog);
            RenderSystem.setProjectionMatrix(oldProjection,oldType);
        }
    }

    public void close(){reset();target.destroyBuffers();projection.close();}
}