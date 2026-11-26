package com.lidarblind;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

/**
 * Кольцевой буфер точек. Повторный скан той же ячейки (1/8 блока)
 * обновляет существующую точку, а не плодит дубликаты.
 */
public final class PointCloud {
    public final int cap;
    public final double[] x;
    public final double[] y;
    public final double[] z;
    public final int[] rgb;
    public final int[] life;
    public final long[] born;
    public final byte[] kind;
    public int size;

    private final long[] keys;
    private final Long2IntOpenHashMap index = new Long2IntOpenHashMap();
    private int head;

    public PointCloud(int cap) {
        this.cap = cap;
        this.x = new double[cap];
        this.y = new double[cap];
        this.z = new double[cap];
        this.rgb = new int[cap];
        this.life = new int[cap];
        this.born = new long[cap];
        this.kind = new byte[cap];
        this.keys = new long[cap];
        this.index.defaultReturnValue(-1);
    }

    private static long key(double px, double py, double pz) {
        long ix = (long) Math.floor(px * 8.0);
        long iy = (long) Math.floor(py * 8.0);
        long iz = (long) Math.floor(pz * 8.0);
        return (ix & 0x1FFFFFL) | ((iy & 0x1FFFFFL) << 21) | ((iz & 0x1FFFFFL) << 42);
    }

    public void add(double px, double py, double pz, int color, int lifeTicks, byte k, long now) {
        long key = key(px, py, pz);
        int i = index.get(key);
        if (i < 0 || keys[i] != key) {
            i = head;
            head = (head + 1) % cap;
            if (size == cap) {
                long old = keys[i];
                if (index.get(old) == i) {
                    index.remove(old);
                }
            } else {
                size++;
            }
            keys[i] = key;
            index.put(key, i);
        }
        x[i] = px;
        y[i] = py;
        z[i] = pz;
        rgb[i] = color;
        life[i] = lifeTicks;
        born[i] = now;
        kind[i] = k;
    }

    public void clear() {
        size = 0;
        head = 0;
        index.clear();
    }
}
