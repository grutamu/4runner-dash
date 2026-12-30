package dev.fourrunner.dash.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The readings of one drive: lowest, highest and average of each, and a graph of at most MAX points. A longer drive gets
 * coarser points, never more of them. Never holds a location. No Android classes here.
 */
public class DriveLog {
    public static final String[] KEYS = {"speed", "rpm", "trans", "converter", "coolant", "volts", "alt", "mpg"};
    public static final int MAX = 600;
    private static final int K = KEYS.length;

    public final long start;
    /** Seconds covered by one point. */
    public int every = 5;
    public final double[] min = new double[K], max = new double[K], sum = new double[K];
    public final long[] n = new long[K];
    /** For each point: the total of each reading, then how many went into it. */
    private final List<double[]> points = new ArrayList<>();

    public DriveLog(long start) { this.start = start; }

    /** One value per key, NaN for unknown. Call once a second. */
    public void add(long now, double[] v) {
        long i = (now - start) / 1000 / every;
        if (now < start || i > 100_000) return; // the radio's clock jumped
        for (int k = 0; k < K; k++) if (!Double.isNaN(v[k])) {
            min[k] = n[k] == 0 ? v[k] : Math.min(min[k], v[k]); max[k] = n[k] == 0 ? v[k] : Math.max(max[k], v[k]);
            sum[k] += v[k]; n[k]++;
        }
        while (i >= MAX) { halve(); i /= 2; }
        double[] p = point((int) i);
        for (int k = 0; k < K; k++) if (!Double.isNaN(v[k])) { p[k] += v[k]; p[K + k]++; }
    }
    private double[] point(int i) { while (points.size() <= i) points.add(new double[2 * K]); return points.get(i); }
    private void halve() {
        List<double[]> half = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            if (i % 2 == 0) { half.add(points.get(i)); continue; }
            double[] into = half.get(i / 2);
            for (int k = 0; k < 2 * K; k++) into[k] += points.get(i)[k];
        }
        points.clear(); points.addAll(half); every *= 2;
    }

    public int size() { return points.size(); }
    /** The average during one point, or NaN if there was no reading. */
    public double at(int i, int k) { double[] p = points.get(i); return p[K + k] == 0 ? Double.NaN : p[k] / p[K + k]; }
    public double average(int k) { return n[k] == 0 ? Double.NaN : sum[k] / n[k]; }
    /** Puts back a saved point. */
    public void restore(int i, int k, double value) { double[] p = point(i); if (!Double.isNaN(value)) { p[k] = value * every; p[K + k] = every; } }
}
