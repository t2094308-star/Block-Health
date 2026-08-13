package com.blockdustry.lib;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.blockdustry.lib.config.BlockHealthConfig;
import com.blockdustry.lib.net.BlockHealthCrackPayload;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

// 方块血量系统的对外 API，供其他模组调用喵
public final class BlockHealthApi {
    // 显式覆盖默认血量的内存注册表，每次启动由各 mod 重新注册，不落盘喵
    private static final Map<Block, Float> DEFAULT_MAX_HP = new HashMap<>();

    // 组注册表（整组共享血量，T10 Level 3）：ServerLevel → 锚点key → 组内全部格；运行时注册、不落盘喵
    private static final Map<ServerLevel, Map<Long, Set<BlockPos>>> GROUP_CELLS = new ConcurrentHashMap<>();
    // 反查表：ServerLevel → 格key → 锚点key，用于 O(1) 把非锚点格转发到锚点喵
    private static final Map<ServerLevel, Map<Long, Long>> CELL_TO_ANCHOR = new ConcurrentHashMap<>();

    /** 破坏时的掉落模式喵 */
    public enum BreakMode {
        DROPS,
        NO_DROPS
    }

    /** 伤害来源类型喵 */
    public enum DamageType {
        GENERIC,
        EXPLOSION,
        PROJECTILE
    }

    private BlockHealthApi() {}

    /** 该方块是否免疫血量：空气 / 无碰撞盒 / 默认血量≤0（如基岩）喵 */
    public static boolean isImmune(BlockGetter level, BlockPos pos) {
        return getMaxHpForState(level.getBlockState(pos), level, pos) <= 0f;
    }

    /** 方块理论最大血量：显式覆盖值，否则按 config 公式 base + perHardness×hardness；免疫方块为 0 喵 */
    public static float getMaxHp(Level level, BlockPos pos) {
        return getMaxHpForState(level.getBlockState(pos), level, pos);
    }

    // 默认血量按需固化缓存：每个方块首次访问时按公式算一次 hardness 并缓存，之后运行时不再读 hardness 喵
    private static final Map<Block, Float> DEFAULT_MAX_HP_BY_BLOCK = new ConcurrentHashMap<>();

    // 服务端裂纹阶段缓存，去重避免每 tick 发包喵
    private static final Long2IntMap LAST_CRACK = new Long2IntOpenHashMap();

    /** 基于指定方块状态计算最大血量；物品 tooltip 等无位置场景可传默认状态 + 名义坐标喵 */
    public static float getMaxHpForState(BlockState state, BlockGetter level, BlockPos pos) {
        if (state.isAir()) return 0f; // 只判空气免疫；碰撞盒空的方块（红石粉/火把等）仍有血量喵
        Block block = state.getBlock();
        Float override = DEFAULT_MAX_HP.get(block);
        if (override != null) return Math.max(0f, override);
        return DEFAULT_MAX_HP_BY_BLOCK.computeIfAbsent(block, b -> {
            float hardness = b.defaultBlockState().getDestroySpeed(level, pos); // 首次固化，之后命中缓存喵
            if (hardness == 0f) return 1f; // 零硬度方块最小血量，确保脆弱（红石粉/拉杆等）喵
            return hardness < 0f ? 0f
                    : (float) (BlockHealthConfig.MAX_HP_BASE.get() + BlockHealthConfig.MAX_HP_PER_HARDNESS.get() * hardness);
        });
    }

    /** 方块当前血量；满血未被登记过时返回最大血量。多格建筑统一返回锚点血量喵 */
    public static float getHp(Level level, BlockPos pos) {
        BlockPos target = groupAnchor(level, pos);
        Map<BlockPos, Float> map = level.getExistingDataOrNull(BlockHealthAttachments.BLOCK_HP.get());
        return map != null ? map.getOrDefault(target, getMaxHp(level, target)) : getMaxHp(level, target);
    }

    /** 当前血量比例 0~1；免疫方块视为 1 喵 */
    public static float getHpFraction(Level level, BlockPos pos) {
        float max = getMaxHp(level, pos);
        return max <= 0f ? 1.0f : Math.max(0f, getHp(level, pos) / max);
    }

    /** 玩家挖掘每 tick 伤害：挖掘速度 × dpsBase × (正确工具?1:惩罚) 喵 */
    public static float getMiningDamagePerTick(Player player, BlockState state, BlockGetter level, BlockPos pos) {
        float digSpeed = player.getDestroySpeed(state);
        float penalty = player.hasCorrectToolForDrops(state)
                ? 1.0f
                : BlockHealthConfig.MINING_WRONG_TOOL_PENALTY.get().floatValue();
        return digSpeed * BlockHealthConfig.MINING_DPS_BASE.get().floatValue() * penalty;
    }

    /**
     * 单一伤害入口喵。扣到 ≤0 时抛出可取消的 {@link BlockHealthBreakEvent}，
     * 未取消则破坏方块。掉落模式由 config 决定喵。返回是否被击破喵。
     */
    public static boolean damage(ServerLevel level, BlockPos pos, float amount, @Nullable Entity source) {
        return damage(level, pos, amount, source,
                BlockHealthConfig.DROP_ENABLED.get() ? BreakMode.DROPS : BreakMode.NO_DROPS,
                DamageType.GENERIC);
    }

    /** 指定掉落模式的伤害入口喵 */
    public static boolean damage(ServerLevel level, BlockPos pos, float amount, @Nullable Entity source, BreakMode mode) {
        return damage(level, pos, amount, source, mode, DamageType.GENERIC);
    }

    /** 指定掉落模式与伤害类型的伤害入口喵 */
    public static boolean damage(ServerLevel level, BlockPos pos, float amount, @Nullable Entity source, BreakMode mode, DamageType type) {
        if (level.isClientSide || amount <= 0f) return false;
        BlockPos target = groupAnchor(level, pos); // 多格建筑统一扣锚点格喵
        if (isImmune(level, target)) return false;
        BlockHealthDamageEvent event = new BlockHealthDamageEvent(level, target, amount, source, type);
        if (NeoForge.EVENT_BUS.post(event).isCanceled()) return false; // 其他模组拦截则不扣血喵
        if (!tryDamage(level, target, event.getAmount(), source)) return false;
        return breakBlock(level, target, source, mode);
    }

    /** 指定伤害类型的伤害入口（掉落模式由 config 决定）喵 */
    public static boolean damage(ServerLevel level, BlockPos pos, float amount, @Nullable Entity source, DamageType type) {
        return damage(level, pos, amount, source,
                BlockHealthConfig.DROP_ENABLED.get() ? BreakMode.DROPS : BreakMode.NO_DROPS,
                type);
    }

    /** 只扣血并触发事件，不负责破坏；返回是否应破坏喵 */
    private static boolean tryDamage(ServerLevel level, BlockPos pos, float amount, @Nullable Entity source) {
        BlockPos target = groupAnchor(level, pos);
        BlockState state = level.getBlockState(target);
        Map<BlockPos, Float> map = level.getData(BlockHealthAttachments.BLOCK_HP.get());
        float max = getMaxHp(level, target);
        float next = Math.max(0f, map.getOrDefault(target, max) - amount);

        if (next <= 0f) {
            BlockHealthBreakEvent event = new BlockHealthBreakEvent(level, target, state, amount, source);
            if (NeoForge.EVENT_BUS.post(event).isCanceled()) {
                map.put(target, 1f); // 拦截则留 1 点血，防止立即再次触发喵
                return false;
            }
            map.put(target, 0f); // 标记耗尽，交 breakBlock 清理喵
            return true;
        }
        map.put(target, next);
        syncGroupCracks(level, target); // 组内所有格统一裂纹喵
        return false;
    }

    /** 清理记录并按掉落模式破坏方块（用战利品表掉落）喵 */
    public static boolean breakBlock(ServerLevel level, BlockPos pos, @Nullable Entity source, BreakMode mode) {
        remove(level, pos);
        return level.destroyBlock(pos, mode == BreakMode.DROPS, source, 0);
    }

    /** 爆炸伤害：按距离/威力扣血，扣到 0 破坏；掉落由 drop 参数控制喵 */
    public static boolean damageByExplosion(ServerLevel level, BlockPos pos, float amount, Explosion explosion, boolean drop) {
        if (level.isClientSide || amount <= 0f) return false;
        BlockPos target = groupAnchor(level, pos); // 多格建筑统一扣锚点格喵
        if (isImmune(level, target)) return false;
        Entity source = explosion.getDirectSourceEntity();
        BlockHealthDamageEvent event = new BlockHealthDamageEvent(level, target, amount, source, DamageType.EXPLOSION);
        if (NeoForge.EVENT_BUS.post(event).isCanceled()) return false;
        if (!tryDamage(level, target, event.getAmount(), source)) return false;

        BlockState state = level.getBlockState(target);
        remove(level, target);
        List<ItemStack> drops = new ArrayList<>();
        if (drop) {
            state.onExplosionHit(level, target, explosion, (s, p) -> drops.add(s)); // 原版爆炸战利品喵
        }
        state.onBlockExploded(level, target, explosion); // 置为空气 + wasExploded 喵
        drops.forEach(s -> Block.popResource(level, target, s));
        return true;
    }

    /** 治疗方块，不超过最大血量；多格建筑统一治疗锚点格喵 */
    public static void heal(ServerLevel level, BlockPos pos, float amount) {
        if (level.isClientSide || amount <= 0f) return;
        BlockPos target = groupAnchor(level, pos);
        if (isImmune(level, target)) return;
        Map<BlockPos, Float> map = level.getData(BlockHealthAttachments.BLOCK_HP.get());
        float max = getMaxHp(level, target);
        map.put(target, Math.min(max, map.getOrDefault(target, max) + amount));
        syncGroupCracks(level, target);
    }

    /** 直接设置当前血量，钳制在 0~最大血量之间；多格建筑统一设置锚点格喵 */
    public static void setHp(ServerLevel level, BlockPos pos, float hp) {
        if (level.isClientSide) return;
        BlockPos target = groupAnchor(level, pos);
        if (isImmune(level, target)) return;
        float max = getMaxHp(level, target);
        level.getData(BlockHealthAttachments.BLOCK_HP.get()).put(target, Math.max(0f, Math.min(max, hp)));
        syncGroupCracks(level, target);
    }

    /** 移除该方块的记录（回满血时调用，防止表无限膨胀）；多格建筑整体移除组记录喵 */
    public static void remove(ServerLevel level, BlockPos pos) {
        BlockPos target = groupAnchor(level, pos);
        Map<BlockPos, Float> map = level.getExistingDataOrNull(BlockHealthAttachments.BLOCK_HP.get());
        Set<BlockPos> cells = groupCells(level, target);
        if (cells != null && !cells.isEmpty()) {
            for (BlockPos cell : cells) {
                if (map != null) map.remove(cell);
                syncCrackAt(level, cell, 1.0f); // 满血阶段=取消裂纹喵
                LAST_CRACK.remove(cell.asLong());
            }
            unregisterGroup(level, target);
        } else {
            if (map != null) map.remove(target);
            syncCrackAt(level, target, 1.0f);
            LAST_CRACK.remove(target.asLong());
        }
    }

    /** 为某个方块注册默认最大血量（覆盖硬度公式），每次启动由 mod 调用喵 */
    public static void setDefaultMaxHp(Block block, float maxHp) {
        DEFAULT_MAX_HP.put(block, maxHp);
    }

    /** 注册多格建筑「整组共享血量」：锚点格 + 组内全部格（含锚点）喵 */
    public static void registerGroup(ServerLevel level, BlockPos anchorPos, Set<BlockPos> cells) {
        if (level == null || anchorPos == null || cells == null || cells.isEmpty()) return;
        long anchorKey = anchorPos.asLong();
        Map<Long, Set<BlockPos>> anchorMap = GROUP_CELLS.computeIfAbsent(level, k -> new ConcurrentHashMap<>());
        Map<Long, Long> cellMap = CELL_TO_ANCHOR.computeIfAbsent(level, k -> new ConcurrentHashMap<>());
        anchorMap.put(anchorKey, new HashSet<>(cells));
        for (BlockPos cell : cells) {
            cellMap.put(cell.asLong(), anchorKey);
        }
    }

    /** 注销多格建筑组（拆除/级联时调用），幂等喵 */
    public static void unregisterGroup(ServerLevel level, BlockPos anchorPos) {
        if (level == null || anchorPos == null) return;
        Map<Long, Set<BlockPos>> anchorMap = GROUP_CELLS.get(level);
        if (anchorMap == null) return;
        long anchorKey = anchorPos.asLong();
        Set<BlockPos> cells = anchorMap.remove(anchorKey);
        if (cells != null) {
            Map<Long, Long> cellMap = CELL_TO_ANCHOR.get(level);
            if (cellMap != null) {
                for (BlockPos cell : cells) {
                    cellMap.remove(cell.asLong());
                }
            }
        }
    }

    /** 该 pos 是否是多格建筑的非锚点格（组内成员但非锚点）喵 */
    public static boolean isGroupCell(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) return false;
        Map<Long, Long> cellMap = CELL_TO_ANCHOR.get(level);
        if (cellMap == null) return false;
        Long anchorKey = cellMap.get(pos.asLong());
        return anchorKey != null && !anchorKey.equals(pos.asLong());
    }

    /** 返回 pos 所属组的锚点；非组内返回 pos 本身喵 */
    public static BlockPos groupAnchorOf(ServerLevel level, BlockPos pos) {
        BlockPos anchor = groupAnchor(level, pos);
        return anchor == null ? pos : anchor;
    }

    /** 客户端刷整组裂纹：对组内全部格用锚点血量比例刷同一裂纹阶段喵 */
    private static void syncGroupCracks(ServerLevel level, BlockPos anchorPos) {
        Set<BlockPos> cells = groupCells(level, anchorPos);
        if (cells == null || cells.isEmpty()) {
            syncCrack(level, anchorPos);
            return;
        }
        float frac = getHpFraction(level, anchorPos);
        for (BlockPos cell : cells) {
            syncCrackAt(level, cell, frac);
        }
    }

    /** 血量变动后同步裂纹到客户端：血量≥阈值或免疫→取消(-1)，否则按血量比例 1~9 级喵 */
    private static void syncCrack(ServerLevel level, BlockPos pos) {
        syncCrackAt(level, pos, getHpFraction(level, pos));
    }

    /** 对外公开：按指定血量比例刷某个 pos 的裂纹（供主工程给组内各格刷同一阶段）喵 */
    public static void syncCrackAt(ServerLevel level, BlockPos pos, float hpFraction) {
        if (level == null || pos == null) return;
        float maxHp = getMaxHp(level, pos);
        int stage;
        if (maxHp <= 0f) {
            stage = -1;
        } else {
            stage = hpFraction >= BlockHealthConfig.CRACK_THRESHOLD.get().floatValue() ? -1
                    : Math.min(9, Math.max(1, (int) ((1f - hpFraction) * 10f)));
        }
        long key = pos.asLong();
        if (LAST_CRACK.get(key) == stage) return; // 阶段未变不重发喵
        LAST_CRACK.put(key, stage);
        PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(pos),
                new BlockHealthCrackPayload(pos.immutable(), stage));
    }

    /** 玩家进入世界时，把所有已受损方块的裂纹初始推送给该玩家（含组内各格）喵 */
    public static void sendAllCracks(ServerLevel level, ServerPlayer player) {
        Map<BlockPos, Float> map = level.getExistingDataOrNull(BlockHealthAttachments.BLOCK_HP.get());
        if (map == null) return;
        float threshold = BlockHealthConfig.CRACK_THRESHOLD.get().floatValue();
        for (Map.Entry<BlockPos, Float> e : map.entrySet()) {
            BlockPos pos = e.getKey();
            float maxHp = getMaxHp(level, pos);
            if (maxHp <= 0f) continue;
            float frac = e.getValue() / maxHp;
            int stage = frac >= threshold ? -1 : Math.min(9, Math.max(1, (int) ((1f - frac) * 10f)));
            if (stage >= 0) {
                PacketDistributor.sendToPlayer(player, new BlockHealthCrackPayload(pos.immutable(), stage));
                // 组内其余格同阶段，一并推送，避免登录后整组裂纹缺格喵
                Set<BlockPos> cells = groupCells(level, pos);
                if (cells != null) {
                    for (BlockPos cell : cells) {
                        if (!cell.equals(pos)) {
                            PacketDistributor.sendToPlayer(player, new BlockHealthCrackPayload(cell.immutable(), stage));
                        }
                    }
                }
            }
        }
    }

    // —— 组注册表内部工具喵 ——

    private static BlockPos groupAnchor(Level level, BlockPos pos) {
        if (level == null || pos == null) return pos;
        if (!(level instanceof ServerLevel serverLevel)) return pos; // 客户端无组注册喵
        Map<Long, Long> cellMap = CELL_TO_ANCHOR.get(serverLevel);
        if (cellMap == null) return pos;
        Long anchorKey = cellMap.get(pos.asLong());
        return anchorKey == null ? pos : BlockPos.of(anchorKey);
    }

    private static Set<BlockPos> groupCells(ServerLevel level, BlockPos anchorPos) {
        if (level == null || anchorPos == null) return null;
        Map<Long, Set<BlockPos>> anchorMap = GROUP_CELLS.get(level);
        return anchorMap == null ? null : anchorMap.get(anchorPos.asLong());
    }
}
