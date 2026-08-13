package com.blockdustry.lib;

import java.util.ArrayList;
import java.util.List;

import com.blockdustry.lib.config.BlockHealthConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ExplosionEvent;

// 爆炸完全接管：无视原版抗爆，按范围对每个方块扣血量（抗爆=血厚），
// 加视线遮挡（被其他方块挡住则不受影响），原版不再直接破坏喵
@EventBusSubscriber(modid = BlockHealth.MODID)
public class BlockHealthExplosionHandler {
    @SubscribeEvent
    public static void onDetonate(ExplosionEvent.Detonate event) {
        if (!BlockHealthConfig.EXPLOSION_ENABLED.get()) return;
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) return;

        Explosion explosion = event.getExplosion();
        Explosion.BlockInteraction mode = explosion.getBlockInteraction();
        if (mode != Explosion.BlockInteraction.DESTROY
                && mode != Explosion.BlockInteraction.DESTROY_WITH_DECAY) return; // KEEP/TRIGGER_BLOCK 不管喵

        Vec3 center = explosion.center();
        float radius = explosion.radius();
        float range = radius * 2.0f; // 影响范围同原版实体伤害范围喵
        boolean drop = BlockHealthConfig.EXPLOSION_DROP.get();
        float coeff = BlockHealthConfig.EXPLOSION_BASE_COEFF.get().floatValue();

        // 以爆炸中心为球心遍历范围内所有方块，按距离/威力扣血喵
        int r = Mth.ceil(range);
        BlockPos c = BlockPos.containing(center);
        List<BlockPos> broke = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            if (BlockHealthApi.isImmune(serverLevel, pos)) continue; // 空气/免疫方块跳过喵
            // 多格建筑整组共享血量：非锚点格跳过，爆炸伤害统一由锚点格承受一次（避免同组多格各扣一次喵）
            if (BlockHealthApi.isGroupCell(serverLevel, pos)) continue;
            float dist = (float) Math.sqrt(pos.getCenter().distanceToSqr(center));
            if (dist > range) continue;

            // 视线遮挡：从爆炸中心到方块中心，被其他方块挡住则不受影响（修复被基岩包裹问题）喵
            BlockHitResult hit = serverLevel.clip(new ClipContext(
                    center, pos.getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(pos)) continue;

            float d0 = Mth.clamp(dist / range, 0.0f, 1.0f);
            float damage = (1.0f - d0) * radius * coeff + 1.0f;
            // 传入 immutable 避免 MutableBlockPos 作为 HashMap key 导致数据错乱喵
            BlockPos imm = pos.immutable();
            if (BlockHealthApi.damageByExplosion(serverLevel, imm, damage, explosion, drop)) broke.add(imm);
        }

        // 只保留已破（空气）的格子给原版 finalize 的爆炸火焰/音效；其余全部移除，避免原版二次破坏喵
        event.getAffectedBlocks().clear();
        event.getAffectedBlocks().addAll(broke);
    }
}
