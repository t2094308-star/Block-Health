package com.blockdustry.lib;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

// 方块血量 (Block Health) 库模组主类，modId 与 neoforge.mods.toml 一致喵
@Mod(BlockHealth.MODID)
public class BlockHealth {
    public static final String MODID = "blockhealth";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BlockHealth(IEventBus modEventBus) {
        modEventBus.addListener(this::commonSetup);
        // 注册方块血量附件类型喵
        BlockHealthAttachments.ATTACHMENT_TYPES.register(modEventBus);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("方块血量 (blockhealth) 加载成功");
    }
}
