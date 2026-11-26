package com.lidarblind;

import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

/**
 * Клиентский лидар для игры за слепого. Серверу ничего ставить не нужно.
 */
@Mod(LidarBlind.MODID)
public class LidarBlind {
    public static final String MODID = "lidarblind";

    public LidarBlind() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, LidarConfig.SPEC);
    }
}
