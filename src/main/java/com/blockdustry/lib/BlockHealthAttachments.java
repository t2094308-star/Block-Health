package com.blockdustry.lib;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public class BlockHealthAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, BlockHealth.MODID);


    // 每个方块位置的当前血量，挂在 ServerLevel 上，随存档自动持久化；空表不落盘喵
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Map<BlockPos, Float>>> BLOCK_HP =
            ATTACHMENT_TYPES.register("block_hp",
                    () -> AttachmentType.<Map<BlockPos, Float>>builder(() -> new HashMap<BlockPos, Float>())
                            .serialize(getSerializer())
                            .build());

    private static final IAttachmentSerializer<CompoundTag, Map<BlockPos, Float>> BLOCK_HP_SERIALIZER =
            new IAttachmentSerializer<CompoundTag, Map<BlockPos, Float>>() {
                @Override
                public Map<BlockPos, Float> read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                    Map<BlockPos, Float> map = new HashMap<>();
                    for (String key : tag.getAllKeys()) {
                        map.put(parsePos(key), tag.getFloat(key));
                    }
                    return map;
                }

                @Override
                public CompoundTag write(Map<BlockPos, Float> attachment, HolderLookup.Provider provider) {
                    if (attachment.isEmpty()) return null;
                    CompoundTag tag = new CompoundTag();
                    attachment.forEach((pos, hp) -> tag.putFloat(posKey(pos), hp));
                    return tag;
                }
            };

    private static String posKey(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    private static BlockPos parsePos(String key) {
        String[] p = key.split(",");
        return new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
    }

    private static IAttachmentSerializer<CompoundTag, Map<BlockPos, Float>> getSerializer() {
        return BLOCK_HP_SERIALIZER;
    }
}
