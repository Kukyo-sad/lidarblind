package com.lidarblind;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class LidarKeys {
    public static KeyMapping SCAN;
    public static KeyMapping BURST;
    public static KeyMapping TOGGLE;
    public static KeyMapping CLEAR;
    public static KeyMapping HUD;

    private LidarKeys() {
    }

    public static void register() {
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("lidarblind", "main"));
        SCAN = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.lidarblind.scan", InputConstants.Type.KEYSYM, InputConstants.KEY_V, cat));
        BURST = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.lidarblind.burst", InputConstants.Type.KEYSYM, InputConstants.KEY_B, cat));
        TOGGLE = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.lidarblind.toggle", InputConstants.Type.KEYSYM, InputConstants.KEY_Z, cat));
        CLEAR = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.lidarblind.clear", InputConstants.Type.KEYSYM, InputConstants.KEY_X, cat));
        HUD = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.lidarblind.hud", InputConstants.Type.KEYSYM, InputConstants.KEY_H, cat));
    }
}
