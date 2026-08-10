package com.blockdustry.lib.client;

import com.blockdustry.lib.BlockHealth;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

// 客户端裂纹缓存：pos.asLong → 裂纹阶段(-1=无)，由网络包更新、渲染 Mixin 读取喵
@EventBusSubscriber(modid = BlockHealth.MODID, value = Dist.CLIENT)
public final class BlockHealthCrackCache {
    private static final Long2IntMap CRACKS = new Long2IntOpenHashMap();
    private static boolean enabled = true;

    private BlockHealthCrackCache() {}

    public static void set(long pos, int stage) { CRACKS.put(pos, stage); }
    public static void remove(long pos) { CRACKS.remove(pos); }
    public static Long2IntMap getMap() { return CRACKS; }
    public static void clear() { CRACKS.clear(); }

    public static boolean isEnabled() { return enabled; }
    public static void setEnabled(boolean value) { enabled = value; }

    // 进入/切换世界时清空旧裂纹喵
    @SubscribeEvent
    public static void onPlayerJoin(ClientPlayerNetworkEvent.LoggingIn event) {
        clear();
    }
}
