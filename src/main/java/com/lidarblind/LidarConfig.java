package com.lidarblind;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Настройки. Файл: config/lidarblind.properties (создаётся при первом запуске).
 */
public final class LidarConfig {
    // scan
    public static double range = 40.0;
    public static double coneDegrees = 35.0;
    public static int raysPerTick = 160;
    public static int burstRays = 4000;
    public static int burstPerTick = 500;
    // touch (ближнее ощупывание и ощупывание ударом)
    public static double passiveRadius = 3.0;
    public static int passiveRays = 12;
    public static int touchLife = 40;
    public static int touchRays = 120;
    public static int verifyPerTick = 200;
    // hearing
    public static boolean hearing = true;
    public static double hearingRange = 30.0;
    public static boolean needLineOfSight = true;
    public static boolean ownSounds = false;
    public static int soundLife = 25;
    public static double soundScale = 1.0;
    // echo
    public static boolean pingSound = true;
    public static int pingInterval = 14;
    public static boolean echo = true;
    public static double echoSpeed = 3.0;
    // display
    public static int pointLifetimeSeconds = 45;
    public static int entityLifetimeTicks = 25;
    public static int maxPoints = 80000;
    public static int maxDrawnPoints = 5000;
    public static boolean showHud = true;
    public static boolean startDark = true;

    private LidarConfig() {
    }

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("lidarblind.properties");
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                LidarBlindClient.LOGGER.warn("Cannot read config, using defaults", e);
            }
        }

        range = d(p, "range", range, 8.0, 96.0);
        coneDegrees = d(p, "coneDegrees", coneDegrees, 5.0, 90.0);
        raysPerTick = i(p, "raysPerTick", raysPerTick, 20, 2000);
        burstRays = i(p, "burstRays", burstRays, 200, 20000);
        burstPerTick = i(p, "burstPerTick", burstPerTick, 50, 5000);
        passiveRadius = d(p, "passiveRadius", passiveRadius, 0.0, 8.0);
        passiveRays = i(p, "passiveRaysPerTick", passiveRays, 0, 100);
        touchLife = i(p, "touchLifeTicks", touchLife, 10, 200);
        touchRays = i(p, "touchRaysPerTick", touchRays, 20, 600);
        verifyPerTick = i(p, "verifyPerTick", verifyPerTick, 20, 2000);
        hearing = b(p, "hearing", hearing);
        hearingRange = d(p, "hearingRange", hearingRange, 5.0, 64.0);
        needLineOfSight = b(p, "needLineOfSight", needLineOfSight);
        ownSounds = b(p, "ownSounds", ownSounds);
        soundLife = i(p, "soundLifeTicks", soundLife, 10, 200);
        soundScale = d(p, "soundScale", soundScale, 0.2, 3.0);
        pingSound = b(p, "pingSound", pingSound);
        pingInterval = i(p, "pingIntervalTicks", pingInterval, 4, 100);
        echo = b(p, "echo", echo);
        echoSpeed = d(p, "echoSpeedBlocksPerTick", echoSpeed, 0.5, 30.0);
        pointLifetimeSeconds = i(p, "pointLifetimeSeconds", pointLifetimeSeconds, 5, 600);
        entityLifetimeTicks = i(p, "entityLifetimeTicks", entityLifetimeTicks, 5, 200);
        maxPoints = i(p, "maxPoints", maxPoints, 5000, 300000);
        maxDrawnPoints = i(p, "maxDrawnPoints", maxDrawnPoints, 1000, 40000);
        showHud = b(p, "showHud", showHud);
        startDark = b(p, "startDark", startDark);

        // Записываем обратно, чтобы в файле были все пункты, в том числе новые
        Properties out = new Properties();
        out.setProperty("range", String.valueOf(range));
        out.setProperty("coneDegrees", String.valueOf(coneDegrees));
        out.setProperty("raysPerTick", String.valueOf(raysPerTick));
        out.setProperty("burstRays", String.valueOf(burstRays));
        out.setProperty("burstPerTick", String.valueOf(burstPerTick));
        out.setProperty("passiveRadius", String.valueOf(passiveRadius));
        out.setProperty("passiveRaysPerTick", String.valueOf(passiveRays));
        out.setProperty("touchLifeTicks", String.valueOf(touchLife));
        out.setProperty("touchRaysPerTick", String.valueOf(touchRays));
        out.setProperty("verifyPerTick", String.valueOf(verifyPerTick));
        out.setProperty("hearing", String.valueOf(hearing));
        out.setProperty("hearingRange", String.valueOf(hearingRange));
        out.setProperty("needLineOfSight", String.valueOf(needLineOfSight));
        out.setProperty("ownSounds", String.valueOf(ownSounds));
        out.setProperty("soundLifeTicks", String.valueOf(soundLife));
        out.setProperty("soundScale", String.valueOf(soundScale));
        out.setProperty("pingSound", String.valueOf(pingSound));
        out.setProperty("pingIntervalTicks", String.valueOf(pingInterval));
        out.setProperty("echo", String.valueOf(echo));
        out.setProperty("echoSpeedBlocksPerTick", String.valueOf(echoSpeed));
        out.setProperty("pointLifetimeSeconds", String.valueOf(pointLifetimeSeconds));
        out.setProperty("entityLifetimeTicks", String.valueOf(entityLifetimeTicks));
        out.setProperty("maxPoints", String.valueOf(maxPoints));
        out.setProperty("maxDrawnPoints", String.valueOf(maxDrawnPoints));
        out.setProperty("showHud", String.valueOf(showHud));
        out.setProperty("startDark", String.valueOf(startDark));
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                out.store(w, "Lidar Blind settings. soundScale: size of sound effects, echoSpeedBlocksPerTick: lower = more echo delay, hearing/needLineOfSight: hear only what you can see");
            }
        } catch (IOException e) {
            LidarBlindClient.LOGGER.warn("Cannot write config", e);
        }
    }

    private static double d(Properties p, String key, double def, double lo, double hi) {
        try {
            double v = Double.parseDouble(p.getProperty(key, String.valueOf(def)).trim());
            return Math.max(lo, Math.min(hi, v));
        } catch (Exception e) {
            return def;
        }
    }

    private static int i(Properties p, String key, int def, int lo, int hi) {
        try {
            int v = Integer.parseInt(p.getProperty(key, String.valueOf(def)).trim());
            return Math.max(lo, Math.min(hi, v));
        } catch (Exception e) {
            return def;
        }
    }

    private static boolean b(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }
}
