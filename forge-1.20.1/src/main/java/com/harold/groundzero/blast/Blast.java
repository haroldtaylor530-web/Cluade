package com.harold.groundzero.blast;

import com.harold.groundzero.Nbt;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.world.phys.Vec3;

/**
 * One detonation and how far its effects have been worked through. Kept with the world, so a
 * chunk that was not loaded at the time still gets hit, with the same result, whenever it loads.
 */
public final class Blast {
    public final long id;
    public final double x, y, z;
    /** height of the ground under the burst */
    public final double groundY;
    public final double kt;
    /** game time of the detonation */
    public final long t0;
    public final String weapon;
    public final Physics.Radii r;

    /** chunks whose flash, blast and ash have been done */
    public final LongOpenHashSet thermalDone = new LongOpenHashSet(), blastDone = new LongOpenHashSet();
    /** chunk -> how many of the ash falls it has had */
    public final it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap ashDone = new it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap();
    /** ground range the shock has already swept over entities */
    public double waveDone;
    /** The wind the cloud has drifted on so far, summed once a second: east, south, speed, samples. */
    public double windE, windS, windV, windN;
    public boolean flashDone;

    // arrival time (ticks) against ground range, sampled on a log scale
    private final double[] arrivalR = new double[96], arrivalT = new double[96];

    public Blast(long id, double x, double y, double z, double groundY, double kt, long t0, String weapon) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.z = z;
        this.groundY = groundY;
        this.kt = kt;
        this.t0 = t0;
        this.weapon = weapon;
        this.r = Physics.Radii.of(kt, height());
        double max = Math.max(r.reach(), 10) * 1.5;
        for (int i = 0; i < arrivalR.length; i++) {
            double gr = Math.pow(max, i / (double) (arrivalR.length - 1));
            arrivalR[i] = gr;
            arrivalT[i] = Physics.arrivalTime(kt, Math.sqrt(gr * gr + height() * height())) * 20;
        }
    }

    /** Burst height above the ground. */
    public double height() {
        return Math.max(0, y - groundY);
    }

    public Vec3 burst() {
        return new Vec3(x, y, z);
    }

    public double groundRange(double bx, double bz) {
        double dx = bx - x, dz = bz - z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    public double slant(double bx, double by, double bz) {
        double dx = bx - x, dy = by - y, dz = bz - z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Ticks after the detonation that the shock reaches {@code groundRange}. */
    public double arrivalTicks(double groundRange) {
        if (groundRange <= arrivalR[0]) return arrivalT[0];
        for (int i = 1; i < arrivalR.length; i++) {
            if (groundRange <= arrivalR[i]) {
                double f = (groundRange - arrivalR[i - 1]) / (arrivalR[i] - arrivalR[i - 1]);
                return arrivalT[i - 1] + f * (arrivalT[i] - arrivalT[i - 1]);
            }
        }
        return arrivalT[arrivalT.length - 1] + (groundRange - arrivalR[arrivalR.length - 1]) / Physics.C0 * 20;
    }

    /** Ground range the shock front has reached after {@code ticks}. */
    public double waveRange(double ticks) {
        if (ticks <= arrivalT[0]) return arrivalR[0] * ticks / Math.max(arrivalT[0], 1e-6);
        for (int i = 1; i < arrivalT.length; i++) {
            if (ticks <= arrivalT[i]) {
                double f = (ticks - arrivalT[i - 1]) / (arrivalT[i] - arrivalT[i - 1]);
                return arrivalR[i - 1] + f * (arrivalR[i] - arrivalR[i - 1]);
            }
        }
        return arrivalR[arrivalR.length - 1] + (ticks - arrivalT[arrivalT.length - 1]) / 20 * Physics.C0;
    }

    /** Whether the blast has nothing left to do for chunks within its reach that are now loaded. */
    public boolean waveFinished(long now) {
        return waveDone >= r.reach();
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putLong("Id", id);
        t.putDouble("X", x);
        t.putDouble("Y", y);
        t.putDouble("Z", z);
        t.putDouble("Ground", groundY);
        t.putDouble("Kt", kt);
        t.putLong("T0", t0);
        t.putString("Weapon", weapon);
        t.putDouble("WaveDone", waveDone);
        t.putDouble("WindE", windE);
        t.putDouble("WindS", windS);
        t.putDouble("WindV", windV);
        t.putDouble("WindN", windN);
        t.putBoolean("FlashDone", flashDone);
        t.put("Thermal", new LongArrayTag(thermalDone.toLongArray()));
        t.put("Blast", new LongArrayTag(blastDone.toLongArray()));
        long[] ash = new long[ashDone.size() * 2];
        int i = 0;
        for (var e : ashDone.long2ByteEntrySet()) {
            ash[i++] = e.getLongKey();
            ash[i++] = e.getByteValue();
        }
        t.put("Ash", new LongArrayTag(ash));
        return t;
    }

    public static Blast load(CompoundTag t) {
        Blast b = new Blast(Nbt.getLong(t, "Id", 0), Nbt.getDouble(t, "X", 0), Nbt.getDouble(t, "Y", 0), Nbt.getDouble(t, "Z", 0),
                Nbt.getDouble(t, "Ground", 0), Nbt.getDouble(t, "Kt", 1), Nbt.getLong(t, "T0", 0), Nbt.getString(t, "Weapon", ""));
        b.waveDone = Nbt.getDouble(t, "WaveDone", 0);
        b.windE = Nbt.getDouble(t, "WindE", 0);
        b.windS = Nbt.getDouble(t, "WindS", 0);
        b.windV = Nbt.getDouble(t, "WindV", 0);
        b.windN = Nbt.getDouble(t, "WindN", 0);
        b.flashDone = Nbt.getBoolean(t, "FlashDone", true);
        for (long l : t.getLongArray("Thermal")) b.thermalDone.add(l);
        for (long l : t.getLongArray("Blast")) b.blastDone.add(l);
        long[] ash = t.getLongArray("Ash");
        for (int i = 0; i + 1 < ash.length; i += 2) b.ashDone.put(ash[i], (byte) ash[i + 1]);
        return b;
    }
}
