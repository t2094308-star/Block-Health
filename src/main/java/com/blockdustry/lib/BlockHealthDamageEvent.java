package com.blockdustry.lib;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

// 方块受伤害前事件：可取消（不扣血）或修改伤害值喵
public class BlockHealthDamageEvent extends Event implements ICancellableEvent {
    private final ServerLevel level;
    private final BlockPos pos;
    private final BlockHealthApi.DamageType type;
    @Nullable
    private final Entity source;
    private float amount;

    public BlockHealthDamageEvent(ServerLevel level, BlockPos pos, float amount, @Nullable Entity source, BlockHealthApi.DamageType type) {
        this.level = level;
        this.pos = pos;
        this.amount = amount;
        this.source = source;
        this.type = type;
    }

    public ServerLevel getLevel() { return level; }
    public BlockPos getPos() { return pos; }
    public BlockHealthApi.DamageType getType() { return type; }
    public float getAmount() { return amount; }
    @Nullable
    public Entity getSource() { return source; }
    public void setAmount(float amount) { this.amount = amount; }
}
