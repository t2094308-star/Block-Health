package com.blockdustry.lib;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** 方块血量扣到 0 时的击破事件，可取消喵。取消后方块不被破坏喵。 */
public class BlockHealthBreakEvent extends Event implements ICancellableEvent {
    private final ServerLevel level;
    private final BlockPos pos;
    private final BlockState state;
    private final float damage;
    @Nullable
    private final Entity source;

    public BlockHealthBreakEvent(ServerLevel level, BlockPos pos, BlockState state, float damage, @Nullable Entity source) {
        this.level = level;
        this.pos = pos;
        this.state = state;
        this.damage = damage;
        this.source = source;
    }

    public ServerLevel getLevel() { return level; }
    public BlockPos getPos() { return pos; }
    public BlockState getState() { return state; }
    public float getDamage() { return damage; }
    @Nullable
    public Entity getSource() { return source; }
}
