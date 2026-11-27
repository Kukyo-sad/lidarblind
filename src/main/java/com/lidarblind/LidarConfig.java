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
    public static final ForgeConfigSpec.BooleanValue HEARING;
    public static final ForgeConfigSpec.DoubleValue HEARING_RANGE;
    public static final ForgeConfigSpec.IntValue SOUND_LIFE;
    public static final ForgeConfigSpec.DoubleValue SOUND_SCALE;
    public static final ForgeConfigSpec.BooleanValue HEARING_LOS;
    public static final ForgeConfigSpec.BooleanValue PING_SOUND;
    public static final ForgeConfigSpec.IntValue PING_INTERVAL;
    public static final ForgeConfigSpec.BooleanValue ECHO;
    public static final ForgeConfigSpec.DoubleValue ECHO_SPEED;
    public static final ForgeConfigSpec.BooleanValue OWN_SOUNDS;
    public static final ForgeConfigSpec.IntValue VERIFY_PER_TICK;
    public static final ForgeConfigSpec.IntValue TOUCH_LIFE;
    public static final ForgeConfigSpec.IntValue TOUCH_RAYS;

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

        b.push("hearing");
        HEARING = b.comment("Слух: звуки поблизости обозначаются точками (видно сквозь стены)")
                .define("enabled", true);
        HEARING_RANGE = b.comment("Дальность слуха в блоках")
                .defineInRange("range", 30.0, 5.0, 64.0);
        SOUND_LIFE = b.comment("Сколько тиков живут точки звука (20 тиков = 1 секунда)")
                .defineInRange("soundLifeTicks", 25, 10, 200);
        SOUND_SCALE = b.comment("Размер и густота эффекта звука. 1.0 = по умолчанию, меньше = незаметнее, больше = ярче")
                .defineInRange("soundScale", 1.0, 0.2, 3.0);
        HEARING_LOS = b.comment("Слышать (видеть) источник звука только при прямой видимости, без стен между вами")
                .define("needLineOfSight", true);
        OWN_SOUNDS = b.comment("Показывать звуки вплотную к тебе (свои шаги и т.п.)")
                .define("ownSounds", false);
        b.pop();

        b.push("echo");
        PING_SOUND = b.comment("Короткий звуковой щелчок при сканировании")
                .define("pingSound", true);
        PING_INTERVAL = b.comment("Как часто щёлкать, пока держишь сканирование (в тиках, 20 = 1 секунда)")
                .defineInRange("pingIntervalTicks", 14, 4, 100);
        ECHO = b.comment("Эхо: дальние точки появляются с задержкой, пропорциональной расстоянию")
                .define("enabled", true);
        ECHO_SPEED = b.comment("Скорость эха в блоках за тик. Меньше = заметнее задержка")
                .defineInRange("speedBlocksPerTick", 3.0, 0.5, 30.0);
        b.pop();

        b.push("touch2");
        TOUCH_LIFE =b.comment("Сколько тиков видна цель, в которую ты ударил (20 = 1 секунда)")
                .defineInRange("touchLifeTicks", 40, 10, 200);
        TOUCH_RAYS = b.comment("Сколько лучей за тик уходит на ощупывание цели удара")
                .defineInRange("touchRaysPerTick", 120, 20, 600);
        VERIFY_PER_TICK = b.comment("Сколько старых точек за тик перепроверять при сканировании (стирание того, чего уже нет)")
                .defineInRange("verifyPerTick", 200, 20, 2000);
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
