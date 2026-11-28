package com.lidarblind;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Клиентский лидар для игры за слепого. Серверу ничего ставить не нужно.
 */
public class LidarBlindClient implements ClientModInitializer {
    public static final String MODID = "lidarblind";
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);

    @Override
    public void onInitializeClient() {
        LidarConfig.load();
        LidarKeys.register();
        ClientTickEvents.END_CLIENT_TICK.register(LidarClient::tick);
        // Один элемент рисует и темноту, и точки, и подсказки
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CROSSHAIR,
                Identifier.fromNamespaceAndPath(MODID, "view"),
                LidarHud::extract);
    }
}
