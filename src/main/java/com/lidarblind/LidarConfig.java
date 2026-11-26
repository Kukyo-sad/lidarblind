package com.lidarblind;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Настройки. Файл: config/lidarblind-client.toml
 */
public final class LidarConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.DoubleValue RANGE;
    public static final ForgeConfigSpec.DoubleValue CONE_DEGREES;
    public static final ForgeConfigSpec.IntValue RAYS_PER_TICK;
    public static final ForgeConfigSpec.IntValue BURST_RAYS;
    public static final ForgeConfigSpec.IntValue BURST_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue PASSIVE_RADIUS;
    public static final ForgeConfigSpec.IntValue PASSIVE_RAYS;
    public static final ForgeConfigSpec.IntValue POINT_LIFETIME_SEC;
    public static final ForgeConfigSpec.IntValue ENTITY_LIFETIME_TICKS;
    public static final ForgeConfigSpec.IntValue MAX_POINTS;
    public static final ForgeConfigSpec.DoubleValue POINT_SIZE;
    public static final ForgeConfigSpec.BooleanValue SHOW_HUD;
    public static final ForgeConfigSpec.BooleanValue START_DARK;
    public static final ForgeConfigSpec.BooleanValue SHOW_HAND;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.push("scan");
        RANGE = b.comment("Дальность луча в блоках")
                .defineInRange("range", 40.0, 8.0, 96.0);
        CONE_DEGREES = b.comment("Половина угла конуса при удержании кнопки сканирования (градусы)")
                .defineInRange("coneDegrees", 35.0, 5.0, 90.0);
        RAYS_PER_TICK = b.comment("Сколько лучей за тик при удержании сканирования")
                .defineInRange("raysPerTick", 220, 20, 2000);
        BURST_RAYS = b.comment("Сколько лучей в импульсе на 360 градусов")
                .defineInRange("burstRays", 4000, 200, 20000);
        BURST_PER_TICK = b.comment("Сколько лучей импульса обрабатывать за тик (меньше = меньше лагов)")
                .defineInRange("burstPerTick", 800, 50, 5000);
        b.pop();

        b.push("touch");
        PASSIVE_RADIUS = b.comment("Радиус постоянного ближнего «ощупывания» вокруг себя. 0 = выключено")
                .defineInRange("passiveRadius", 3.0, 0.0, 8.0);
        PASSIVE_RAYS = b.comment("Сколько лучей ближнего ощупывания за тик. 0 = выключено")
                .defineInRange("passiveRaysPerTick", 12, 0, 100);
        b.pop();

        b.push("display");
        POINT_LIFETIME_SEC = b.comment("Сколько секунд точки остаются в памяти")
                .defineInRange("pointLifetimeSeconds", 45, 5, 600);
        ENTITY_LIFETIME_TICKS = b.comment("Сколько тиков живут точки на мобах и игроках (они двигаются)")
                .defineInRange("entityLifetimeTicks", 25, 5, 200);
        MAX_POINTS = b.comment("Максимум точек в памяти (применяется при заходе в мир)")
                .defineInRange("maxPoints", 80000, 5000, 300000);
        POINT_SIZE = b.comment("Базовый размер точки")
                .defineInRange("pointSize", 0.03, 0.005, 0.2);
        SHOW_HUD = b.comment("Показывать строку состояния и легенду цветов")
                .define("showHud", true);
        START_DARK = b.comment("Включать темноту при запуске игры")
                .define("startDark", true);
        SHOW_HAND = b.comment("Показывать руки и предмет в руках (ты их чувствуешь). false = скрыть")
                .define("showHand", true);
        b.pop();

        SPEC = b.build();
    }

    private LidarConfig() {
    }
}
