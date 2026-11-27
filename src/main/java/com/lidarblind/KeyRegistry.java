package com.lidarblind;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = LidarBlind.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class KeyRegistry {
    private static final String CATEGORY = "key.categories.lidarblind";

    public static final KeyMapping SCAN =
            new KeyMapping("key.lidarblind.scan", InputConstants.KEY_V, CATEGORY);
    public static final KeyMapping BURST =
            new KeyMapping("key.lidarblind.burst", InputConstants.KEY_B, CATEGORY);
    public static final KeyMapping TOGGLE =
            new KeyMapping("key.lidarblind.toggle", InputConstants.KEY_Z, CATEGORY);
    public static final KeyMapping CLEAR =
            new KeyMapping("key.lidarblind.clear", InputConstants.KEY_X, CATEGORY);
    public static final KeyMapping HUD =
            new KeyMapping("key.lidarblind.hud", InputConstants.KEY_H, CATEGORY);

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(SCAN);
        event.register(BURST);
        event.register(TOGGLE);
        event.register(CLEAR);
        event.register(HUD);
    }

    private KeyRegistry() {
    }
}
