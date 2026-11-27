package com.lidarblind;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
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
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

@Mod.EventBusSubscriber(modid = LidarBlind.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LidarClient {

    // Типы точек (влияют на размер)
    private static final byte K_BLOCK = 0;
    private static final byte K_ORE = 1;
    private static final byte K_PLAYER = 2;
    private static final byte K_HOSTILE = 3;
    private static final byte K_CREATURE = 4;
    private static final byte K_ITEM = 5;
    private static final byte K_WATER = 6;
    private static final byte K_LAVA = 7;
    private static final byte K_SOUND = 8;
    private static final byte K_SOUND_BIG = 9;
    private static final byte K_SOUND_SOFT = 10;
    private static final float[] SIZE_MUL = {1.0f, 2.0f, 2.8f, 2.8f, 2.4f, 1.6f, 1.0f, 1.2f, 1.3f, 1.9f, 0.9f};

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

    private static final ConcurrentLinkedQueue<Pulse> incoming = new ConcurrentLinkedQueue<>();
    private static final ArrayList<Pulse> pulses = new ArrayList<>();
    private static int verifyCursor;
    private static int touchEntityId = -1;
    private static long touchEntityUntil;
    private static BlockPos touchBlock;
    private static long touchBlockUntil;

    // Цвета сущностей
    private static final int C_PLAYER = 0xFF3CC8;    // розовый
    private static final int C_HOSTILE = 0xFF1818;   // красный
    private static final int C_CREATURE = 0xA0FF40;  // салатовый
    private static final int C_ITEM = 0xFFF3A0;      // бледно-жёлтый
    private static final int C_WATER = 0x2060C0;
    private static final int C_LAVA = 0xFF6A00;
    private static final int C_ORE_OTHER = 0xA040FF; // фиолетовый (моды)

    private static PointCloud cloud;
    private static ClientLevel lastLevel;
    private static boolean initialized;
    private static boolean darkness = true;
    private static boolean hudOn = true;
    private static int burstLeft;
    private static long tick;
    private static int lastDrawn;
    private static double worldFov = 70.0;

    // Результат styleBlock / styleEntity
    private static int outRgb;
    private static byte outKind;

    private LidarClient() {
    }

    // ------------------------------------------------------------------
    // Тик: сканирование
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;
        if (level == null || p == null) {
            lastLevel = null;
            burstLeft = 0;
            return;
        }
        if (!initialized) {
            darkness = LidarConfig.START_DARK.get();
            hudOn = LidarConfig.SHOW_HUD.get();
            initialized = true;
        }
        if (level != lastLevel) {
            lastLevel = level;
            int want = LidarConfig.MAX_POINTS.get();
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

        while (KeyRegistry.TOGGLE.consumeClick()) {
            darkness = !darkness;
        }
        while (KeyRegistry.HUD.consumeClick()) {
            hudOn = !hudOn;
        }
        while (KeyRegistry.CLEAR.consumeClick()) {
            cloud.clear();
            echoCount = 0;
        }
        while (KeyRegistry.BURST.consumeClick()) {
            burstLeft = LidarConfig.BURST_RAYS.get();
            playPing(mc, 0.7f);
        }

        boolean canScan = mc.screen == null;
        boolean scanning = canScan && KeyRegistry.SCAN.isDown();
        if (scanning && (!wasScanning || tick - lastPing >= LidarConfig.PING_INTERVAL.get())) {
            playPing(mc, 1.6f);
            lastPing = tick;
        }
        wasScanning = scanning;

        Vec3 eye = p.getEyePosition();
        double range = LidarConfig.RANGE.get();
        int blockLife = LidarConfig.POINT_LIFETIME_SEC.get() * 20;
        int entLife = LidarConfig.ENTITY_LIFETIME_TICKS.get();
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
                double cosMax = Math.cos(Math.toRadians(LidarConfig.CONE_DEGREES.get()));
                int n = LidarConfig.RAYS_PER_TICK.get();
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
                int n = Math.min(burstLeft, LidarConfig.BURST_PER_TICK.get());
                burstLeft -= n;
                for (int i = 0; i < n; i++) {
                    cast(level, p, eye, randomSphere(rnd), range, ents, blockLife, entLife, true);
                }
            }
        }

        double pr = LidarConfig.PASSIVE_RADIUS.get();
        int pn = LidarConfig.PASSIVE_RAYS.get();
        if (pr > 0.0 && pn > 0) {
            List<Entity> near = level.getEntities(p, p.getBoundingBox().inflate(pr), LidarClient::scannable);
            for (int i = 0; i < pn; i++) {
                cast(level, p, eye, randomSphere(rnd), pr, near, blockLife, entLife);
            }
        }

        // Слух: звуковые импульсы расходятся точками от источника
        Pulse np;
        double hearBase = LidarConfig.HEARING_RANGE.get();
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
            if (LidarConfig.HEARING_LOS.get()) {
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
        int soundLife = LidarConfig.SOUND_LIFE.get();
        for (int pi = pulses.size() - 1; pi >= 0; pi--) {
            Pulse pu = pulses.get(pi);
            int age = (int) (tick - pu.start);
            int maxAge = 2 + (int) (2.0f * pu.loud);
            if (age > maxAge) {
                pulses.remove(pi);
                continue;
            }
            // Громче звук: чуть больше волна и точек. Всё скромное, масштаб настраивается soundScale
            double sc = LidarConfig.SOUND_SCALE.get();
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
        int touchLife = LidarConfig.TOUCH_LIFE.get();
        int touchRays = LidarConfig.TOUCH_RAYS.get();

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
                    cast(level, p, eye, dv.scale(1.0 / len), len + 1.5, only, blockLife, touchLife);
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
                    cast(level, p, eye, dv.scale(1.0 / len), len + 1.5, null, blockLife, entLife);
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

    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered e) {
        if (e.isAttack()) {
            registerTouch(Minecraft.getInstance());
        }
    }

    // ------------------------------------------------------------------
    // Слух
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onSound(PlaySoundEvent e) {
        if (!LidarConfig.HEARING.get()) {
            return;
        }
        SoundInstance s = e.getSound();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (s == null || p == null || mc.level == null || s.isRelative()) {
            return;
        }
        double dx = s.getX() - p.getX();
        double dy = s.getY() - p.getEyeY();
        double dz = s.getZ() - p.getZ();
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d > LidarConfig.HEARING_RANGE.get() * 1.6) {
            return;
        }
        if (d < 1.6 && !LidarConfig.OWN_SOUNDS.get()) {
            return;
        }
        String path = s.getLocation().getPath();
        if (path.startsWith("ui.") || path.startsWith("music") || path.startsWith("weather")
                || path.startsWith("ambient")) {
            return;
        }
        if (incoming.size() < 64) {
            incoming.add(new Pulse(s.getX(), s.getY(), s.getZ(), soundColor(path), soundLoudness(path)));
        }
    }

    // Громкость по названию звука (getVolume() в момент события ещё не готов и роняет игру)
    private static float soundLoudness(String path) {
        if (path.contains("explode") || path.contains("thunder") || path.contains("lightning")) return 2.0f;
        if (path.contains("step") || path.contains("swim")) return 0.4f;
        if (path.contains("death") || path.contains("hurt") || path.contains("roar")
                || path.contains("scream")) return 1.3f;
        if (path.contains("splash")) return 0.8f;
        if (path.contains("door") || path.contains("chest") || path.contains("gate")) return 0.9f;
        return 1.0f;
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
        double cosMax = Math.cos(Math.toRadians(LidarConfig.CONE_DEGREES.get()));
        int budget = LidarConfig.VERIFY_PER_TICK.get();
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

    private static boolean scannable(Entity e) {
        return !e.isSpectator() && (e instanceof LivingEntity || e instanceof ItemEntity);
    }

    private static Vec3 randomSphere(ThreadLocalRandom rnd) {
        double zc = rnd.nextDouble() * 2.0 - 1.0;
        double phi = rnd.nextDouble() * Math.PI * 2.0;
        double sr = Math.sqrt(Math.max(0.0, 1.0 - zc * zc));
        return new Vec3(sr * Math.cos(phi), zc, sr * Math.sin(phi));
    }

    private static void cast(ClientLevel level, LocalPlayer p, Vec3 from, Vec3 dir, double range,
                             List<Entity> ents, int blockLife, int entLife) {
        cast(level, p, from, dir, range, ents, blockLife, entLife, false);
    }

    private static void emit(double x, double y, double z, int rgb, int life, byte kind,
                             double dist, boolean echo) {
        if (echo && LidarConfig.ECHO.get() && dist > 2.0 && echoCount < ECHO_CAP) {
            int i = echoCount++;
            ex[i] = x;
            ey[i] = y;
            ez[i] = z;
            ergb[i] = rgb;
            elife[i] = life;
            ekind[i] = kind;
            edue[i] = tick + Math.max(1L, (long) Math.ceil(dist / LidarConfig.ECHO_SPEED.get()));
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
        if (!LidarConfig.PING_SOUND.get()) {
            return;
        }
        if (pingEvent == null) {
            pingEvent = SoundEvent.createVariableRangeEvent(new ResourceLocation("minecraft", "block.note_block.hat"));
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(pingEvent, pitch, 0.6f));
    }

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

        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(st.getBlock());
        String path = id == null ? "" : id.getPath();
        if (st.is(Tags.Blocks.ORES) || path.endsWith("_ore") || path.equals("ancient_debris")) {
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

    private static int dim(int rgb, double f) {
        f = Math.max(0.0, Math.min(1.0, f));
        int r = (int) (((rgb >> 16) & 255) * f);
        int g = (int) (((rgb >> 8) & 255) * f);
        int b = (int) ((rgb & 255) * f);
        return (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------
    // Рендер: чёрный экран + точки
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || cloud == null) {
            return;
        }
        if (darkness) {
            mc.getMainRenderTarget().bindWrite(false);
            RenderSystem.clearColor(0.0f, 0.0f, 0.0f, 1.0f);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        }
        drawCloud(e);
    }

    private static void drawCloud(RenderLevelStageEvent e) {
        PointCloud c = cloud;
        lastDrawn = 0;
        if (c.size == 0) {
            return;
        }
        Camera cam = e.getCamera();
        Vec3 cp = cam.getPosition();
        Vector3f look = cam.getLookVector();
        Vector3f left = cam.getLeftVector();
        Vector3f up = cam.getUpVector();
        Minecraft mc = Minecraft.getInstance();

        // Собственные матрицы вида и проекции, не зависят от состояния отрисовки ванилы
        Matrix4f m = new Matrix4f()
                .rotateX((float) Math.toRadians(cam.getXRot()))
                .rotateY((float) Math.toRadians(cam.getYRot() + 180.0f));
        float aspect = (float) mc.getWindow().getWidth() / (float) mc.getWindow().getHeight();
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(worldFov), aspect,
                0.05f, mc.gameRenderer.getDepthFar());
        Matrix4f savedProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting savedSort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(proj, VertexSorting.DISTANCE_TO_ORIGIN);
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        mv.setIdentity();
        RenderSystem.applyModelViewMatrix();

        double now = tick + e.getPartialTick();
        double baseSize = LidarConfig.POINT_SIZE.get();

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);

        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        int drawn = 0;
        for (int i = 0; i < c.size; i++) {
            double age = now - c.born[i];
            int life = c.life[i];
            if (age >= life) {
                continue;
            }
            float rx = (float) (c.x[i] - cp.x);
            float ry = (float) (c.y[i] - cp.y);
            float rz = (float) (c.z[i] - cp.z);
            float fwd = rx * look.x() + ry * look.y() + rz * look.z();
            if (fwd <= 0.05f) {
                continue;
            }
            float dist = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
            float alpha = (float) Math.min(1.0, (1.0 - age / life) * 2.0);
            float s = (float) (baseSize * SIZE_MUL[c.kind[i]] * (0.6 + 0.07 * dist));
            if (s > 0.4f) {
                s = 0.4f;
            }
            float lx = left.x() * s, ly = left.y() * s, lz = left.z() * s;
            float ux = up.x() * s, uy = up.y() * s, uz = up.z() * s;

            int col = c.rgb[i];
            int r = (col >> 16) & 255;
            int g = (col >> 8) & 255;
            int b = col & 255;
            int a = (int) (alpha * 255.0f);

            bb.vertex(m, rx - lx - ux, ry - ly - uy, rz - lz - uz).color(r, g, b, a).endVertex();
            bb.vertex(m, rx + lx - ux, ry + ly - uy, rz + lz - uz).color(r, g, b, a).endVertex();
            bb.vertex(m, rx + lx + ux, ry + ly + uy, rz + lz + uz).color(r, g, b, a).endVertex();
            bb.vertex(m, rx - lx + ux, ry - ly + uy, rz - lz + uz).color(r, g, b, a).endVertex();
            drawn++;
        }
        BufferUploader.drawWithShader(bb.end());
        lastDrawn = drawn;

        mv.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(savedProj, savedSort);

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov e) {
        if (e.usedConfiguredFov()) {
            worldFov = e.getFOV();
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent e) {
        if (darkness && !LidarConfig.SHOW_HAND.get()) {
            e.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------
    // HUD: строка состояния и легенда цветов
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Post e) {
        if (!hudOn) {
            return;
        }
        if (!e.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui) {
            return;
        }
        GuiGraphics g = e.getGuiGraphics();
        Font f = mc.font;

        Component dir = Component.translatable("hud.lidarblind.dir." + p.getDirection().getName());
        Component mode = Component.translatable(darkness ? "hud.lidarblind.mode.dark" : "hud.lidarblind.mode.normal");
        g.drawString(f, Component.translatable("hud.lidarblind.line", dir, lastDrawn, mode), 6, 6, 0xFFFFFFFF);

        int x = 6;
        int y = 18;
        x = legend(g, f, x, y, "hud.lidarblind.legend.player", C_PLAYER);
        x = legend(g, f, x, y, "hud.lidarblind.legend.hostile", C_HOSTILE);
        x = legend(g, f, x, y, "hud.lidarblind.legend.creature", C_CREATURE);
        x = legend(g, f, x, y, "hud.lidarblind.legend.ore", 0xFFD020);
        legend(g, f, x, y, "hud.lidarblind.legend.item", C_ITEM);
    }

    private static int legend(GuiGraphics g, Font f, int x, int y, String key, int rgb) {
        Component text = Component.literal("■ ").append(Component.translatable(key));
        g.drawString(f, text, x, y, 0xFF000000 | rgb);
        return x + f.width(text) + 8;
    }
}
