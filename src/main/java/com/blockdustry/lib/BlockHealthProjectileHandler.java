package com.blockdustry.lib;

import com.blockdustry.lib.config.BlockHealthConfig;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

// 远程投射物（箭/三叉戟）命中方块时按物理伤害扣血量；药水效果不参与喵
@EventBusSubscriber(modid = BlockHealth.MODID)
public class BlockHealthProjectileHandler {
    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        HitResult hit = event.getRayTraceResult();
        if (!(hit instanceof BlockHitResult blockHit)) return;
        Projectile projectile = event.getProjectile();
        if (!(projectile instanceof AbstractArrow arrow)) return;
        if (!(projectile.level() instanceof ServerLevel level)) return;
        // 只用物理伤害（含力量/锋利等附魔加成），不含药水效果（瞬间伤害等不得影响方块）喵
        float dmg = (float) arrow.getBaseDamage() * BlockHealthConfig.PROJECTILE_DAMAGE_MULTIPLIER.get().floatValue();
        if (dmg <= 0f) return;
        Entity source = projectile.getOwner() != null ? projectile.getOwner() : projectile;
        BlockHealthApi.damage(level, blockHit.getBlockPos(), dmg, source, BlockHealthApi.DamageType.PROJECTILE);
    }
}
