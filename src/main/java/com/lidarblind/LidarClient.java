package com.lidarblind;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Логика лидара: сканирование, цвета, слух, эхо, ощупывание, стирание устаревших точек.
 * Отрисовка в LidarHud.
 */
public final class LidarClient {

    // Типы точек (влияют на размер)
    public static final byte K_BLOCK = 0;
    public static final byte K_ORE = 1;
    public static final byte K_PLAYER = 2;
    public static final byte K_HOSTILE = 3;
    public static final byte K_CREATURE = 4;
    public static final byte K_ITEM = 5;
    public static final byte K_WATER = 6;
    public static final byte K_LAVA = 7;
    public static final byte K_SOUND = 8;
    public static final byte K_SOUND_BIG = 9;
    public static final byte K_SOUND_SOFT = 10;
    public static final float[] SIZE_MUL = {1.0f, 1.8f, 2.4f, 2.4f, 2.2f, 1.6f, 1.0f, 1.2f, 1.4f, 2.0f, 1.0f};

    // Цвета сущностей
    public static final int C_PLAYER = 0xFF3CC8;
    public static final int C_HOSTILE = 0xFF1818;
    public static final int C_CREATURE = 0xA0FF40;
    public static final int C_ITEM = 0xFFF3A0;
    public static final int C_WATER = 0x2060C0;
    public static final int C_LAVA = 0xFF6A00;
    public static final int C_ORE_OTHER = 0xA040FF;

    // Состояние, которое читает LidarHud
    public static PointCloud cloud;
    public static boolean darkness = true;
    public static boolean hudOn = true;
    public static long tick;
    public static int lastDrawn;

    private static ClientLevel lastLevel;
    private static boolean initialized;
    private static int burstLeft;

    private static final class Pulse {
        final double x, y, z;
        final int rgb;
        final float loud;
        long start = -1;

        Pulse(double x, double y, double z, int rgb, float loud) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.rgb = rgb;
            this.loud = loud;
        }
    }

    private static final ConcurrentLinkedQueue<Pulse> incoming = new ConcurrentLinkedQueue<>();
    private static final ArrayList<Pulse> pulses = new ArrayList<>();
    private static int verifyCursor;
    private static int touchEntityId = -1;
    private static long touchEntityUntil;
    private static BlockPos touchBlock;
    private static long touchBlockUntil;

    // Очередь эха: точки появляются с задержкой по расстоянию
    private static final int ECHO_CAP = 40000;
    private static final double[] ex = new double[ECHO_CAP];
    private static final double[] ey = new double[ECHO_CAP];
    private static final double[] ez = new double[ECHO_CAP];
    private static final int[] ergb = new int[ECHO_CAP];
    private static final int[] elife = new int[ECHO_CAP];
    private static final byte[] ekind = new byte[ECHO_CAP];
    private static final long[] edue = new long[ECHO_CAP];
    private static int echoCount;

    private static SoundEvent pingEvent;
    private static boolean wasScanning;
    private static long lastPing;

    // Результат styleBlock / styleEntity
    private static int outRgb;
    private static byte outKind;

    private LidarClient() {
    }

    // ------------------------------------------------------------------
    // Тик
    // ------------------------------------------------------------------

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;
        if (level == null || p == null) {
            lastLevel = null;
            burstLeft = 0;
            return;
        }
        if (!initialized) {
            darkness = LidarConfig.startDark;
            hudOn = LidarConfig.showHud;
            initialized = true;
        }
        if (level != lastLevel) {
            lastLevel = level;
            int want = LidarConfig.maxPoints;
            if (cloud == null || cloud.cap != want) {
                cloud = new PointCloud(want);
            } else {
                cloud.clear();
            }
            burstLeft = 0;
            echoCount = 0;
            pulses.clear();
            incoming.clear();
            touchEntityId = -1;
            touchBlock = null;
        }
        tick++;
        processEchoes();

        while (LidarKeys.TOGGLE.consumeClick()) {
            darkness = !darkness;
        }
        while (LidarKeys.HUD.consumeClick()) {
            hudOn = !hudOn;
        }
        while (LidarKeys.CLEAR.consumeClick()) {
            cloud.clear();
            echoCount = 0;
        }
        while (LidarKeys.BURST.consumeClick()) {
            burstLeft = LidarConfig.burstRays;
            playPing(mc, 0.7f);
        }

        boolean canScan = mc.screen == null;
        boolean scanning = canScan && LidarKeys.SCAN.isDown();
        if (scanning && (!wasScanning || tick - lastPing >= LidarConfig.pingInterval)) {
            playPing(mc, 1.6f);
            lastPing = tick;
        }
        wasScanning = scanning;

        Vec3 eye = p.getEyePosition();
        double range = LidarConfig.range;
        int blockLife = LidarConfig.pointLifetimeSeconds * 20;
        int entLife = LidarConfig.entityLifetimeTicks;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        if (scanning || burstLeft > 0) {
            List<Entity> ents = level.getEntities(p, p.getBoundingBox().inflate(range), LidarClient::scannable);

            // Стираем точки там, где при повторном скане уже ничего нет (сломанные блоки)
            verify(level, p, eye, burstLeft > 0, range);

            if (scanning) {
                Vec3 look = p.getLookAngle();
                Vec3 helper = Math.abs(look.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 right = look.cross(helper).normalize();
                Vec3 up = right.cross(look).normalize();
                double cosMax = Math.cos(Math.toRadians(LidarConfig.coneDegrees));
                int n = LidarConfig.raysPerTick;
                for (int i = 0; i < n; i++) {
                    double cosT = 1.0 - rnd.nextDouble() * (1.0 - cosMax);
                    double sinT = Math.sqrt(Math.max(0.0, 1.0 - cosT * cosT));
                    double phi = rnd.nextDouble() * Math.PI * 2.0;
                    Vec3 dir = look.scale(cosT)
                            .add(right.scale(Math.cos(phi) * sinT))
                            .add(up.scale(Math.sin(phi) * sinT));
                    cast(level, p, eye, dir, range, ents, blockLife, entLife, true);
                }
            }

            if (burstLeft > 0) {
                int n = Math.min(burstLeft, LidarConfig.burstPerTick);
                burstLeft -= n;
                for (int i = 0; i < n; i++) {
                    cast(level, p, eye, randomSphere(rnd), range, ents, blockLife, entLife, true);
                }
            }
        }

        double pr = LidarConfig.passiveRadius;
        int pn = LidarConfig.passiveRays;
        if (pr > 0.0 && pn > 0) {
            List<Entity> near = level.getEntities(p, p.getBoundingBox().inflate(pr), LidarClient::scannable);
            for (int i = 0; i < pn; i++) {
                cast(level, p, eye, randomSphere(rnd), pr, near, blockLife, entLife, false);
            }
        }

        // Слух: звуковые импульсы расходятся точками от источника
        Pulse np;
        double hearBase = LidarConfig.hearingRange;
        while ((np = incoming.poll()) != null) {
            if (pulses.size() >= 96) {
                continue;
            }
            Vec3 src = new Vec3(np.x, np.y + 0.3, np.z);
            double hdist = src.distanceTo(eye);
            // Громкие звуки слышны дальше, тихие ближе
            if (hdist > hearBase * Mth.clamp(np.loud, 0.5f, 1.6f)) {
                continue;
            }
            // Источник виден, только если между вами нет стен
            if (LidarConfig.needLineOfSight) {
                BlockHitResult hh = level.clip(new ClipContext(eye, src, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, p));
                double lim = Math.max(0.0, hdist - 0.9);
                if (hh.getType() == HitResult.Type.BLOCK && hh.getLocation().distanceToSqr(eye) < lim * lim) {
                    continue;
                }
            }
            np.start = tick;
            pulses.add(np);
        }
        int soundLife = LidarConfig.soundLife;
        double sc = LidarConfig.soundScale;
        for (int pi = pulses.size() - 1; pi >= 0; pi--) {
            Pulse pu = pulses.get(pi);
            int age = (int) (tick - pu.start);
            int maxAge = 2 + (int) (2.0f * pu.loud);
            if (age > maxAge) {
                pulses.remove(pi);
                continue;
            }
            double rad = (0.12 + age * (0.06 + 0.06 * pu.loud)) * sc;
            double bright = Math.min(1.0, 0.35 + 0.3 * pu.loud) * (1.0 - 0.5 * age / (double) maxAge);
            int col = dim(pu.rgb, bright);
            byte sk = pu.loud >= 1.3f ? K_SOUND_BIG : (pu.loud < 0.55f ? K_SOUND_SOFT : K_SOUND);
            int cnt = 2 + (int) (3.0f * pu.loud * sc);
            for (int k = 0; k < cnt; k++) {
                Vec3 d = randomSphere(rnd);
                cloud.add(pu.x + d.x * rad, pu.y + d.y * rad, pu.z + d.z * rad, col, soundLife, sk, tick);
            }
        }

        // Ощупывание: удерживаешь удар по цели, она проявляется
        if (mc.screen == null && mc.options.keyAttack.isDown()) {
            registerTouch(mc);
        }
        int touchLife = LidarConfig.touchLife;
        int touchRays = LidarConfig.touchRays;

        if (touchEntityId >= 0 && tick < touchEntityUntil) {
            Entity t = level.getEntity(touchEntityId);
            if (t != null && t.isAlive()) {
                AABB box = t.getBoundingBox();
                List<Entity> only = List.of(t);
                for (int i = 0; i < touchRays; i++) {
                    Vec3 target = new Vec3(
                            Mth.lerp(rnd.nextDouble(), box.minX, box.maxX),
                            Mth.lerp(rnd.nextDouble(), box.minY, box.maxY),
                            Mth.lerp(rnd.nextDouble(), box.minZ, box.maxZ));
                    Vec3 dv = target.subtract(eye);
                    double len = dv.length();
                    if (len < 1.0e-3) {
                        continue;
                    }
                    cast(level, p, eye, dv.scale(1.0 / len), len + 1.5, only, blockLife, touchLife, false);
                }
            }
        } else {
            touchEntityId = -1;
        }

        if (touchBlock != null && tick < touchBlockUntil) {
            if (level.getBlockState(touchBlock).isAir()) {
                touchBlock = null;
            } else {
                for (int i = 0; i < touchRays / 2; i++) {
                    Vec3 target = new Vec3(
                            touchBlock.getX() + rnd.nextDouble(),
                            touchBlock.getY() + rnd.nextDouble(),
                            touchBlock.getZ() + rnd.nextDouble());
                    Vec3 dv = target.subtract(eye);
                    double len = dv.length();
                    if (len < 1.0e-3) {
                        continue;
                    }
                    cast(level, p, eye, dv.scale(1.0 / len), len + 1.5, null, blockLife, entLife, false);
                }
            }
        } else {
            touchBlock = null;
        }
    }

    private static void registerTouch(Minecraft mc) {
        HitResult hr = mc.hitResult;
        if (hr == null) {
            return;
        }
        if (hr.getType() == HitResult.Type.ENTITY && hr instanceof EntityHitResult ehr) {
            touchEntityId = ehr.getEntity().getId();
            touchEntityUntil = tick + 30;
        } else if (hr.getType() == HitResult.Type.BLOCK && hr instanceof BlockHitResult bhr) {
            touchBlock = bhr.getBlockPos();
            touchBlockUntil = tick + 30;
        }
    }

    private static boolean scannable(Entity e) {
        return !e.isSpectator() && (e instanceof LivingEntity || e instanceof ItemEntity);
    }

    private static Vec3 randomSphere(ThreadLocalRandom rnd) {
        double zc = rnd.nextDouble() * 2.0 - 1.0;
        double phi = rnd.nextDouble() * Math.PI * 2.0;
        double sr = Math.sqrt(Math.max(0.0, 1.0 - zc * zc));
        return new Vec3(sr * Math.cos(phi), zc, sr * Math.sin(phi));
    }

    // ------------------------------------------------------------------
    // Лучи
    // ------------------------------------------------------------------

    private static void cast(ClientLevel level, LocalPlayer p, Vec3 from, Vec3 dir, double range,
                             List<Entity> ents, int blockLife, int entLife, boolean echo) {
        Vec3 to = from.add(dir.scale(range));
        BlockHitResult bh = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.ANY, p));
        boolean blockHit = bh.getType() == HitResult.Type.BLOCK;
        double best = blockHit ? bh.getLocation().distanceToSqr(from) : Double.MAX_VALUE;

        Entity hitEntity = null;
        Vec3 hitPos = null;
        if (ents != null) {
            for (Entity en : ents) {
                AABB box = en.getBoundingBox().inflate(0.05);
                Optional<Vec3> o = box.clip(from, to);
                if (o.isPresent()) {
                    double d = o.get().distanceToSqr(from);
                    if (d < best) {
                        best = d;
                        hitEntity = en;
                        hitPos = o.get();
                    }
                }
            }
        }

        if (hitEntity != null) {
            styleEntity(hitEntity);
            double dist = Math.sqrt(best);
            int rgb = dim(outRgb, 1.0 - 0.25 * (dist / range));
            emit(hitPos.x, hitPos.y, hitPos.z, rgb, entLife, outKind, dist, echo);
        } else if (blockHit) {
            Vec3 loc = bh.getLocation();
            double dist = Math.sqrt(best);
            styleBlock(level, bh.getBlockPos(), level.getBlockState(bh.getBlockPos()), bh.getDirection(), dist, range);
            int life = outKind == K_ORE ? blockLife * 2 : blockLife;
            emit(loc.x, loc.y, loc.z, outRgb, life, outKind, dist, echo);
        }
    }

    private static void emit(double x, double y, double z, int rgb, int life, byte kind,
                             double dist, boolean echo) {
        if (echo && LidarConfig.echo && dist > 2.0 && echoCount < ECHO_CAP) {
            int i = echoCount++;
            ex[i] = x;
            ey[i] = y;
            ez[i] = z;
            ergb[i] = rgb;
            elife[i] = life;
            ekind[i] = kind;
            edue[i] = tick + Math.max(1L, (long) Math.ceil(dist / LidarConfig.echoSpeed));
        } else {
            cloud.add(x, y, z, rgb, life, kind, tick);
        }
    }

    private static void processEchoes() {
        if (cloud == null) {
            return;
        }
        for (int i = 0; i < echoCount; i++) {
            if (edue[i] <= tick) {
                cloud.add(ex[i], ey[i], ez[i], ergb[i], elife[i], ekind[i], tick);
                int l = --echoCount;
                ex[i] = ex[l];
                ey[i] = ey[l];
                ez[i] = ez[l];
                ergb[i] = ergb[l];
                elife[i] = elife[l];
                ekind[i] = ekind[l];
                edue[i] = edue[l];
                i--;
            }
        }
    }

    private static void playPing(Minecraft mc, float pitch) {
        if (!LidarConfig.pingSound) {
            return;
        }
        if (pingEvent == null) {
            pingEvent = SoundEvent.createVariableRangeEvent(
                    Identifier.fromNamespaceAndPath("minecraft", "block.note_block.hat"));
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(pingEvent, pitch, 0.6f));
    }

    // ------------------------------------------------------------------
    // Цвета
    // ------------------------------------------------------------------

    private static void styleEntity(Entity e) {
        if (e instanceof Player) {
            outRgb = C_PLAYER;
            outKind = K_PLAYER;
        } else if (e instanceof Enemy) {
            outRgb = C_HOSTILE;
            outKind = K_HOSTILE;
        } else if (e instanceof LivingEntity) {
            outRgb = C_CREATURE;
            outKind = K_CREATURE;
        } else {
            outRgb = C_ITEM;
            outKind = K_ITEM;
        }
    }

    private static void styleBlock(ClientLevel level, BlockPos pos, BlockState st, Direction face,
                                   double dist, double range) {
        FluidState fs = st.getFluidState();
        if (!fs.isEmpty() && st.getBlock() instanceof LiquidBlock) {
            if (fs.is(FluidTags.LAVA)) {
                outRgb = C_LAVA;
                outKind = K_LAVA;
            } else {
                outRgb = C_WATER;
                outKind = K_WATER;
            }
            return;
        }

        Identifier id = BuiltInRegistries.BLOCK.getKey(st.getBlock());
        String path = id == null ? "" : id.getPath();
        if (path.endsWith("_ore") || path.equals("ancient_debris") || path.contains("_ore_")) {
            outRgb = oreColor(path);
            outKind = K_ORE;
            return;
        }

        int col = st.getMapColor(level, pos).col;
        int r = (col >> 16) & 255;
        int g = (col >> 8) & 255;
        int b = col & 255;
        int m = Math.max(r, Math.max(g, b));
        if (m < 8) {
            r = g = b = 150;
        } else if (m < 170) {
            double s = 170.0 / m;
            r = (int) Math.min(255, r * s);
            g = (int) Math.min(255, g * s);
            b = (int) Math.min(255, b * s);
        }
        double shade;
        switch (face) {
            case UP -> shade = 1.0;
            case DOWN -> shade = 0.55;
            case NORTH, SOUTH -> shade = 0.85;
            default -> shade = 0.72;
        }
        shade *= 1.0 - 0.45 * Math.min(1.0, dist / range);
        outRgb = dim((r << 16) | (g << 8) | b, shade);
        outKind = K_BLOCK;
    }

    private static int oreColor(String p) {
        if (p.contains("coal")) return 0xFFFFFF;
        if (p.contains("iron")) return 0xE8B890;
        if (p.contains("copper")) return 0xE07030;
        if (p.contains("gold")) return 0xFFD020;
        if (p.contains("redstone")) return 0xB01030;
        if (p.contains("lapis")) return 0x2850FF;
        if (p.contains("diamond")) return 0x80FFE0;
        if (p.contains("emerald")) return 0x10C050;
        if (p.contains("quartz")) return 0xF0F0F0;
        if (p.contains("debris")) return 0xC040C0;
        return C_ORE_OTHER;
    }

    public static int dim(int rgb, double f) {
        f = Math.max(0.0, Math.min(1.0, f));
        int r = (int) (((rgb >> 16) & 255) * f);
        int g = (int) (((rgb >> 8) & 255) * f);
        int b = (int) ((rgb & 255) * f);
        return (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------
    // Слух: вызывается из миксина, когда сервер прислал звук
    // ------------------------------------------------------------------

    public static void onSound(double x, double y, double z, String path, float volume) {
        if (!LidarConfig.hearing) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            return;
        }
        double dx = x - p.getX();
        double dy = y - p.getEyeY();
        double dz = z - p.getZ();
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d > LidarConfig.hearingRange * 1.6) {
            return;
        }
        if (d < 1.6 && !LidarConfig.ownSounds) {
            return;
        }
        if (path.startsWith("ui.") || path.startsWith("music") || path.startsWith("weather")
                || path.startsWith("ambient")) {
            return;
        }
        float loud = Mth.clamp((float) Math.sqrt(Math.max(0.0f, volume)), 0.3f, 2.0f);
        if (incoming.size() < 64) {
            incoming.add(new Pulse(x, y, z, soundColor(path), loud));
        }
    }

    private static int soundColor(String path) {
        if (path.contains("step") || path.contains("swim") || path.contains("splash")) return 0x60C8FF;
        if (path.contains("explode")) return 0xFFFF60;
        if (path.contains("door") || path.contains("chest") || path.contains("gate")
                || path.contains("barrel") || path.contains("lever") || path.contains("button")) return 0xFFE070;
        if (path.contains("break") || path.contains("place") || path.contains("hit") || path.contains("dig")) {
            return 0xFFA030;
        }
        if (path.contains("hurt") || path.contains("death") || path.contains("attack")
                || path.contains("angry")) return 0xFF4848;
        if (path.startsWith("entity.")) return 0xA0FF70;
        return 0xE0E0FF;
    }

    // ------------------------------------------------------------------
    // Стирание устаревших точек
    // ------------------------------------------------------------------

    private static void verify(ClientLevel level, LocalPlayer p, Vec3 eye, boolean around, double range) {
        PointCloud c = cloud;
        if (c == null || c.size == 0) {
            return;
        }
        Vec3 look = p.getLookAngle();
        double cosMax = Math.cos(Math.toRadians(LidarConfig.coneDegrees));
        int budget = LidarConfig.verifyPerTick;
        double r2 = range * range;
        int checked = 0;
        int limit = Math.min(c.size, 20000);
        for (int n = 0; n < limit && checked < budget; n++) {
            verifyCursor = (verifyCursor + 1) % c.size;
            int i = verifyCursor;
            if (c.life[i] <= 0 || tick - c.born[i] >= c.life[i]) {
                continue;
            }
            byte k = c.kind[i];
            if (k != K_BLOCK && k != K_ORE && k != K_WATER && k != K_LAVA) {
                continue;
            }
            double dx = c.x[i] - eye.x;
            double dy = c.y[i] - eye.y;
            double dz = c.z[i] - eye.z;
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 > r2 || d2 < 0.0004) {
                continue;
            }
            if (!around) {
                double d = Math.sqrt(d2);
                if ((dx * look.x + dy * look.y + dz * look.z) / d < cosMax) {
                    continue;
                }
            }
            checked++;
            if (stillThere(level, c.x[i], c.y[i], c.z[i], k)) {
                continue;
            }
            // Если между тобой и точкой стена, луч до неё не дошёл и ты не можешь знать, что там изменилось
            Vec3 pt = new Vec3(c.x[i], c.y[i], c.z[i]);
            BlockHitResult h = level.clip(new ClipContext(eye, pt, ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, p));
            if (h.getType() == HitResult.Type.BLOCK && h.getLocation().distanceToSqr(eye) < d2 - 0.25) {
                continue;
            }
            c.life[i] = 0;
        }
    }

    private static boolean stillThere(ClientLevel level, double x, double y, double z, byte kind) {
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        double e = 0.03;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    mp.set(Mth.floor(x + sx * e), Mth.floor(y + sy * e), Mth.floor(z + sz * e));
                    if (!level.hasChunkAt(mp)) {
                        return true;
                    }
                    BlockState st = level.getBlockState(mp);
                    if (kind == K_WATER || kind == K_LAVA) {
                        if (!st.getFluidState().isEmpty()) {
                            return true;
                        }
                    } else if (!st.isAir()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
