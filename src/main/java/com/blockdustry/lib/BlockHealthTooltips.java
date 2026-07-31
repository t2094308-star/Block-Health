package com.blockdustry.lib;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

// 客户端：方块物品悬停提示显示最大血量喵
@EventBusSubscriber(modid = BlockHealth.MODID, value = Dist.CLIENT)
public class BlockHealthTooltips {
    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof BlockItem blockItem)) return;
        Player player = event.getEntity();
        if (player == null) return;

        BlockState state = blockItem.getBlock().defaultBlockState();
        float maxHp = BlockHealthApi.getMaxHpForState(state, player.level(), player.blockPosition());
        if (maxHp <= 0f) return; // 免疫方块不显示喵

        event.getToolTip().add(Component.translatable("blockhealth.tooltip.max_hp", Math.round(maxHp))
                .withStyle(ChatFormatting.GRAY));
    }
}
