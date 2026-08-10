package com.blockdustry.lib.net;

import com.blockdustry.lib.BlockHealth;
import com.blockdustry.lib.client.BlockHealthCrackCache;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 裂纹包网络注册与客户端处理喵
@EventBusSubscriber(modid = BlockHealth.MODID, bus = EventBusSubscriber.Bus.MOD)
public class BlockHealthNetwork {
    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(BlockHealth.MODID)
                .playToClient(BlockHealthCrackPayload.TYPE, BlockHealthCrackPayload.STREAM_CODEC, BlockHealthNetwork::handle);
    }

    private static void handle(BlockHealthCrackPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (payload.stage() < 0) {
                BlockHealthCrackCache.remove(payload.pos().asLong());
            } else {
                BlockHealthCrackCache.set(payload.pos().asLong(), payload.stage());
            }
        });
    }
}
