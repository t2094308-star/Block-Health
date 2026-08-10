package com.blockdustry.lib.mixin;

import com.blockdustry.lib.BlockHealthApi;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 改造方块破坏进度：进度 = 每 tick 挖掘伤害 / 最大血量（删掉 hardness 分母），
// 客户端与服务端共用，裂纹阶段即血量比例喵
@Mixin(BlockBehaviour.class)
public abstract class BlockBehaviourMixin {
    @Inject(method = "getDestroyProgress(Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;"
            + "Lnet/minecraft/core/BlockPos;)F",
            at = @At("HEAD"), cancellable = true)
    private void blockhealth$getDestroyProgress(BlockState state, Player player, BlockGetter level,
            BlockPos pos, CallbackInfoReturnable<Float> cir) {
        if (BlockHealthApi.isImmune(level, pos)) return; // 免疫方块落回原版（花秒破、基岩进度 0）喵
        float maxHp = BlockHealthApi.getMaxHpForState(state, level, pos);
        if (maxHp <= 0f) return;
        float dps = BlockHealthApi.getMiningDamagePerTick(player, state, level, pos);
        if (dps <= 0f) return;
        cir.setReturnValue(dps / maxHp); // 永不等于 1，抑制原版 insta-mine 喵
    }
}
