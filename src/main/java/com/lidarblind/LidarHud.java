package com.lidarblind;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Рисует чёрный экран, точки лидара и подсказки как элемент интерфейса.
 * Точки проецируются на экран вручную, поэтому это не зависит от внутреннего
 * устройства отрисовки мира.
 */
public final class LidarHud {
    private static long frame;
    private static boolean errorLogged;

    private LidarHud() {
    }

    public static void extract(GuiGraphicsExtractor g, DeltaTracker dt) {
        try {
            draw(g, dt);
        } catch (Throwable t) {
            if (!errorLogged) {
                errorLogged = true;
                LidarBlindClient.LOGGER.error("Lidar HUD failed", t);
            }
        }
    }

    private static void draw(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        PointCloud c = LidarClient.cloud;
        if (p == null || mc.level == null || c == null) {
            return;
        }
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        if (LidarClient.darkness) {
            g.fill(0, 0, w, h, 0xFF000000);
        }

        float pt = dt.getGameTimeDeltaPartialTick(false);
        Vec3 eye = p.getEyePosition(pt);
        Vec3 look = p.getViewVector(pt);
        double yaw = Math.toRadians(p.getViewYRot(pt));
        Vec3 right = new Vec3(-Math.cos(yaw), 0.0, -Math.sin(yaw));
        Vec3 up = right.cross(look);

        double fov = Math.toRadians(mc.options.fov().get());
        double tanH = Math.tan(fov / 2.0);
        double aspect = (double) w / (double) h;
        double now = LidarClient.tick + pt;
        int cap = LidarConfig.maxDrawnPoints;

        int drawn = 0;
        int size = c.size;
        frame++;
        int start = size > 0 ? (int) ((frame * 7919L) % size) : 0;
        for (int n = 0; n < size && drawn < cap; n++) {
            int i = start + n;
            if (i >= size) {
                i -= size;
            }
            double age = now - c.born[i];
            int life = c.life[i];
            if (age >= life) {
                continue;
            }
            double dx = c.x[i] - eye.x;
            double dy = c.y[i] - eye.y;
            double dz = c.z[i] - eye.z;
            double f = dx * look.x + dy * look.y + dz * look.z;
            if (f < 0.1) {
                continue;
            }
            double ndcX = (dx * right.x + dy * right.y + dz * right.z) / (f * tanH * aspect);
            double ndcY = (dx * up.x + dy * up.y + dz * up.z) / (f * tanH);
            if (ndcX < -1.05 || ndcX > 1.05 || ndcY < -1.05 || ndcY > 1.05) {
                continue;
            }
            double alpha = Math.min(1.0, (1.0 - age / life) * 2.0);
            int a = (int) (alpha * 255.0);
            if (a < 10) {
                continue;
            }
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            int s = (int) Math.round(LidarClient.SIZE_MUL[c.kind[i]] * (1.6 - Math.min(1.0, dist / 30.0)));
            if (s < 1) {
                s = 1;
            } else if (s > 5) {
                s = 5;
            }
            int sx = (int) ((ndcX * 0.5 + 0.5) * w);
            int sy = (int) ((0.5 - ndcY * 0.5) * h);
            g.fill(sx, sy, sx + s, sy + s, (a << 24) | (c.rgb[i] & 0xFFFFFF));
            drawn++;
        }
        LidarClient.lastDrawn = drawn;

        if (!LidarClient.hudOn) {
            return;
        }
        Font font = mc.font;

        Component dir = Component.translatable("hud.lidarblind.dir." + p.getDirection().getSerializedName());
        Component mode = Component.translatable(
                LidarClient.darkness ? "hud.lidarblind.mode.dark" : "hud.lidarblind.mode.normal");
        g.text(font, Component.translatable("hud.lidarblind.line", dir, drawn, mode), 6, 6, 0xFFFFFFFF, true);

        int x = 6;
        int y = 18;
        x = legend(g, font, x, y, "hud.lidarblind.legend.player", LidarClient.C_PLAYER);
        x = legend(g, font, x, y, "hud.lidarblind.legend.hostile", LidarClient.C_HOSTILE);
        x = legend(g, font, x, y, "hud.lidarblind.legend.creature", LidarClient.C_CREATURE);
        x = legend(g, font, x, y, "hud.lidarblind.legend.ore", 0xFFD020);
        legend(g, font, x, y, "hud.lidarblind.legend.item", LidarClient.C_ITEM);

        // Предмет в руке: ты чувствуешь, что держишь (вместо самой руки)
        ItemStack held = p.getMainHandItem();
        if (!held.isEmpty()) {
            Component line = held.getHoverName().copy().append(Component.literal(" x" + held.getCount()));
            g.text(font, line, w - font.width(line) - 6, h - 14, 0xFFFFFFFF, true);
        }
    }

    private static int legend(GuiGraphicsExtractor g, Font font, int x, int y, String key, int rgb) {
        Component text = Component.literal("■ ").append(Component.translatable(key));
        g.text(font, text, x, y, 0xFF000000 | rgb, true);
        return x + font.width(text) + 8;
    }
}
