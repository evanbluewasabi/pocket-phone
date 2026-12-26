package dev.pocket;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Render-time camera only: no changes to the player, options, mouse or the world's active camera. */
final class FrontLens extends Camera implements AutoCloseable {
    final TextureTarget target = new TextureTarget("Pocket selfie",576,480,GpuFormat.RGBA8_UNORM,GpuFormat.D32_FLOAT);
    private final ProjectionMatrixBuffer matrices = new ProjectionMatrixBuffer("Pocket selfie");
    private final Projection projection = new Projection();
    private final GlobalSettingsUniform settings = new GlobalSettingsUniform();
    private final FogRenderer fog = new FogRenderer();
    private Frustum frustum = new Frustum(new Matrix4f(),new Matrix4f());
    private Camera main;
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
        var game=mc.gameRenderer.mainRenderTarget();
        int w=shaders?game.width:portrait?PortraitPictures.WIDTH:576;
        int h=shaders?game.height:portrait?PortraitPictures.HEIGHT:480;
        if(w!=target.width||h!=target.height)target.resize(w,h);
    }

    @Override public boolean isDetached(){return true;}
    @Override public Frustum getCullFrustum(){return frustum;}
    @Override public Frustum getCapturedFrustum(){return null;}
    // Only the gameplay camera is ticked, so sky, fog and cloud colours come from it.
    @Override public EnvironmentAttributeProbe attributeProbe(){
        return main==null?super.attributeProbe():main.attributeProbe();
    }

    private void place(Minecraft mc, DeltaTracker time) {
        var player=mc.player;
        setLevel(mc.level);setEntity(player);
        super.update(time);
        float partial=getCameraEntityPartialTicks(time);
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
    }

    /** What GameRenderer does for the gameplay camera, for this lens and its own picture size. */
    private void describe(Minecraft mc, DeltaTracker time, float partial) {
        float aspect=(float)target.width/target.height;
        double vertical=2*Math.atan(Math.tan(Math.toRadians(91)*.5)*Math.max(1,lensAspect/aspect));
        float far=Math.max(mc.options.getEffectiveRenderDistance()*64f,mc.options.cloudRange().get()*16f);
        extractRenderState(state,time);
        projection.setupPerspective(.05f,far,(float)Math.toDegrees(vertical),target.width,target.height);
        projection.getMatrix(state.projectionMatrix);
        var culling=new Matrix4f().perspective((float)vertical,aspect,.05f,far,
            RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
        frustum=new Frustum(getViewRotationMatrix(new Matrix4f()),culling);
        frustum.prepare(position().x,position().y,position().z);
        state.cullFrustum.set(frustum);
        state.depthFar=far;
        state.isFirstPerson=false;
        // The section graph belongs to the gameplay camera. A lens an arm's length away
        // reuses it; otherwise it would be rebuilt twice a frame near section borders.
        state.isFrustumCaptured=true;
        state.fogType=getFluidInCamera();
        state.fogData=fog.setupFog(this,mc.options.getEffectiveRenderDistance(),time,
            mc.gameRenderer.bossOverlayWorldDarkening(partial),mc.level);
    }

    /**
     * One complete extra frame of the world: extract, then render, both from the lens.
     * It runs before the game extracts its own frame, which starts by clearing this state,
     * the same way vanilla takes its six panorama pictures. Buffers that hold one value per
     * frame (settings, projection, fog) are the lens's own, so neither picture can use the other's.
     */
    void render(Minecraft mc, DeltaTracker time){
        main=((dev.pocket.mixin.GameRendererAccess)mc.gameRenderer).pocket$camera();
        var game=mc.gameRenderer.gameRenderState();
        var scene=game.levelRenderState;
        var options=game.optionsRenderState;
        var oldCamera=scene.cameraRenderState;
        var oldProjection=RenderSystem.getProjectionMatrixBuffer();
        var oldType=RenderSystem.getProjectionType();
        var oldFog=RenderSystem.getShaderFog();
        var oldSettings=RenderSystem.getGlobalSettingsUniform();
        float partial=time.getGameTimeDeltaPartialTick(false);
        try{
            place(mc,time);
            describe(mc,time,partial);
            scene.cameraRenderState=state;
            mc.levelExtractor.extract(time,this,partial);
            scene.shouldShowEntityOutlines=false;
            scene.blockOutlineRenderState=null;
            settings.update(target.width,target.height,options.glintStrength,scene.gameTime,partial,
                options.menuBackgroundBlurriness,state.pos,options.textureFiltering==TextureFilteringMethod.RGSS);
            RenderSystem.setProjectionMatrix(matrices.getBuffer(projection),ProjectionType.PERSPECTIVE);
            fog.updateBuffer(state.fogData);
            boolean sky=!mc.gui.hud.getBossOverlay().shouldCreateWorldFog();
            try(var ignored=mc.levelRenderer.collectPerFrameRenderThreadGizmos()){
                mc.levelRenderer.render(((dev.pocket.mixin.GameRendererAccess)mc.gameRenderer).pocket$pool(),
                    false,state,fog.getBuffer(FogRenderer.FogMode.WORLD),state.fogData.color,sky,false);
            }
        }finally{
            // Move the shared cloud buffer on, so the game's clouds don't overwrite the ones just drawn.
            fog.endFrame();
            mc.levelRenderer.endFrame();
            scene.cameraRenderState=oldCamera;
            RenderSystem.isRenderingLevel=false;
            if(oldSettings!=null)RenderSystem.setGlobalSettingsUniform(oldSettings);
            if(oldFog!=null)RenderSystem.setShaderFog(oldFog);
            if(oldProjection!=null)RenderSystem.setProjectionMatrix(oldProjection,oldType);
            main=null;
        }
    }

    public void close(){reset();target.destroyBuffers();matrices.close();settings.close();fog.close();}
}
