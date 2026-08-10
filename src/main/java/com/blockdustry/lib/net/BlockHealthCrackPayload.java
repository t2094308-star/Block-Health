package com.blockdustry.lib.net;

import io.netty.buffer.ByteBuf;

import com.blockdustry.lib.BlockHealth;

import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// 方块裂纹更新包：pos + 裂纹阶段（-1=取消裂纹，0~9=裂纹深度）喵
public record BlockHealthCrackPayload(BlockPos pos, int stage) implements CustomPacketPayload {
    public static final Type<BlockHealthCrackPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BlockHealth.MODID, "crack"));
    public static final StreamCodec<ByteBuf, BlockHealthCrackPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, BlockHealthCrackPayload::pos,
            ByteBufCodecs.VAR_INT, BlockHealthCrackPayload::stage,
            BlockHealthCrackPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
