package com.lidarblind.mixin;

import com.lidarblind.LidarClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перехватывает звуки, которые сервер присылает клиенту, для «слуха».
 * Ничего не отправляет на сервер.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    @Inject(method = "handleSoundEvent", at = @At("HEAD"))
    private void lidarblind$onSound(ClientboundSoundPacket packet, CallbackInfo ci) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (!mc.isSameThread()) {
                return;
            }
            String path = packet.getSound().value().location().getPath();
            LidarClient.onSound(packet.getX(), packet.getY(), packet.getZ(), path, packet.getVolume());
        } catch (Throwable ignored) {
            // слух не должен ронять игру
        }
    }

    @Inject(method = "handleSoundEntityEvent", at = @At("HEAD"))
    private void lidarblind$onEntitySound(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (!mc.isSameThread() || mc.level == null) {
                return;
            }
            Entity e = mc.level.getEntity(packet.getId());
            if (e == null) {
                return;
            }
            String path = packet.getSound().value().location().getPath();
            LidarClient.onSound(e.getX(), e.getY(), e.getZ(), path, packet.getVolume());
        } catch (Throwable ignored) {
            // слух не должен ронять игру
        }
    }
}
