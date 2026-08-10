package com.blockdustry.lib.mixin;

import com.blockdustry.lib.BlockHealthApi;
import com.blockdustry.lib.BlockHealthBreakEvent;
import com.blockdustry.lib.config.BlockHealthConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 玩家挖掘改造：左键攻击扣血、每 tick 挖掘扣血、血量归零才放行原版破坏喵
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
    @Shadow protected ServerLevel level;
    @Shadow protected ServerPlayer player;

    @Shadow public abstract boolean isCreative();
    @Shadow public abstract boolean destroyBlock(BlockPos pos);

    // 左键按下瞬间：保留原反应（如仙人掌刺人）后，按武器攻击伤害扣一次血喵
    @WrapOperation(method = "handleBlockBreakAction",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;attack(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)V"))
    private void blockhealth$onAttack(BlockState state, Level level, BlockPos pos, Player player, Operation<Void> original) {
        original.call(state, level, pos, player);
        this.blockhealth$damage(pos, (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE)
                * BlockHealthConfig.ATTACK_MULTIPLIER.get().floatValue());
    }

    // 每 tick 挖掘扣血（含 hasDelayedDestroy 路径）；incrementDestroyProgress 返回 float，需用 CallbackInfoReturnable 喵
    @Inject(method = "incrementDestroyProgress", at = @At("HEAD"))
    private void blockhealth$onMine(BlockState state, BlockPos pos, int startTick, CallbackInfoReturnable<Float> cir) {
        this.blockhealth$damage(pos, BlockHealthApi.getMiningDamagePerTick(this.player, state, this.level, pos));
    }

    // 血量归零才允许原版破坏（正确工具→掉落），血量未归零则抑制喵
    @Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private void blockhealth$onDestroyBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (this.isCreative()) return; // 创造模式保持原版秒破喵
        BlockState state = this.level.getBlockState(pos);
        if (state.isAir()) { cir.setReturnValue(false); return; }
        if (BlockHealthApi.isImmune(this.level, pos)) return; // 免疫方块走原版喵
        float hp = BlockHealthApi.getHp(this.level, pos);
        if (hp > 0f) {
            this.level.destroyBlockProgress(this.player.getId(), pos, -1); // 血量未归零：清裂纹并抑制破坏喵
            cir.setReturnValue(false);
            return;
        }
        BlockHealthBreakEvent e = new BlockHealthBreakEvent(this.level, pos, state, 0f, this.player);
        if (NeoForge.EVENT_BUS.post(e).isCanceled()) {
            BlockHealthApi.setHp(this.level, pos, 1f); // 拦截则留 1 点血，防止立即再次触发喵
            cir.setReturnValue(false);
            return;
        }
        BlockHealthApi.remove(this.level, pos);
        // fall through → 原版 destroyBlock（正确工具→掉落）喵
    }

    private void blockhealth$damage(BlockPos pos, float amount) {
        if (this.isCreative() || amount <= 0f) return;
        if (BlockHealthApi.isImmune(this.level, pos)) return;
        float hp = BlockHealthApi.getHp(this.level, pos);
        if (hp <= 0f) return; // 已耗尽，等 destroyBlock 收尾喵
        float next = Math.max(0f, hp - amount);
        BlockHealthApi.setHp(this.level, pos, next);
        if (next <= 0f) this.destroyBlock(pos); // 血量耗尽→按玩家破坏流程击碎（门控决定掉落）喵
    }
}
