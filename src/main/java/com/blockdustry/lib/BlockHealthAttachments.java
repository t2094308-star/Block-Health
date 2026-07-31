package com.blockdustry.lib;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public class BlockHealthAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, BlockHealth.MODID);

    // NBT 要求 map 键必须是字符串，BlockPos 不行；故用 compoundList 编码成 List<Pair<BlockPos,Float>> 再 xmap 成 Map 喵
    private static final Codec<Map<BlockPos, Float>> BLOCK_HP_CODEC =
            Codec.compoundList(BlockPos.CODEC, Codec.FLOAT)
                    .xmap(
                            pairs -> pairs.stream()
                                    .collect(Collectors.toMap(Pair::getFirst, Pair::getSecond, (a, b) -> b, HashMap::new)),
                            map -> map.entrySet().stream()
                                    .map(e -> Pair.of(e.getKey(), e.getValue()))
                                    .toList());

    // 每个方块位置的当前血量，挂在 ServerLevel 上，随存档自动持久化；空表不落盘喵
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Map<BlockPos, Float>>> BLOCK_HP =
            ATTACHMENT_TYPES.register("block_hp",
                    () -> AttachmentType.<Map<BlockPos, Float>>builder(() -> new HashMap<BlockPos, Float>())
                            .serialize(BLOCK_HP_CODEC, map -> !map.isEmpty())
                            .build());
}
