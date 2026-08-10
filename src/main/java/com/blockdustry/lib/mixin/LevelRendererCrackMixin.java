package com.blockdustry.lib.mixin;

import com.blockdustry.lib.client.BlockHealthCrackCache;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 客户端：在渲染层叠加血量裂纹（复用原版 DESTROY 纹理），每帧绘制喵
@Mixin(LevelRenderer.class)
public abstract class LevelRendererCrackMixin {
    @Shadow @Final private ClientLevel level;
    @Shadow @Final private RenderBuffers renderBuffers;
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            ordinal = 2, shift = At.Shift.BEFORE))
    private void blockhealth$renderHealthCracks(CallbackInfo ci, @Local PoseStack posestack) {
        if (!BlockHealthCrackCache.isEnabled()) return; // 开关关闭不渲染喵
        var cracks = BlockHealthCrackCache.getMap();
        if (cracks.isEmpty()) return;
        Vec3 cam = this.minecraft.gameRenderer.getMainCamera().getPosition();
        for (var e : cracks.long2IntEntrySet()) {
            int stage = e.getIntValue();
            if (stage < 0 || stage > 9) continue;
            BlockPos pos = BlockPos.of(e.getLongKey());
            if (cam.distanceToSqr(pos.getCenter()) > 1024.0) continue; // 32 格剔除，同原版喵
            posestack.pushPose();
            posestack.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            VertexConsumer vc = new SheetedDecalTextureGenerator(
                    this.renderBuffers.crumblingBufferSource().getBuffer(ModelBakery.DESTROY_TYPES.get(stage)),
                    posestack.last(), 1.0F);
            this.minecraft.getBlockRenderer().renderBreakingTexture(
                    this.level.getBlockState(pos), pos, this.level, posestack, vc, this.level.getModelData(pos));
            posestack.popPose();
        }
    }
}
