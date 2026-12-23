package com.knightlight.game;

import java.security.SecureRandom;

/**
 * Cryptographically secure RNG for gameplay fairness.
 * Single source of randomness — replaces Math.random() everywhere.
 */
public final class SecureRandomUtil {
    private static final SecureRandom RANDOM = new SecureRandom();

    private SecureRandomUtil() {
        throw new AssertionError("Utility class");
    }

    /** Uniform in [0, bound). Throws on non-positive bound. */
    public static int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("Bound must be positive: " + bound);
        }
        return RANDOM.nextInt(bound);
    }

    /** Uniform integer in [min, max], inclusive on both ends. */
    public static int nextIntBetween(int min, int max) {
        if (max < min) {
            throw new IllegalArgumentException("max < min: " + min + ".." + max);
        }
        return min + nextInt(max - min + 1);
    }

    public static double nextDouble() {
        return RANDOM.nextDouble();
    }

    public static boolean nextBoolean() {
        return RANDOM.nextBoolean();
    }

    /** True with the given probability. Clamps inputs outside [0,1]. */
    public static boolean chance(double probability) {
        if (probability >= 1.0) return true;
        if (probability <= 0.0) return false;
        return RANDOM.nextDouble() < probability;
    }
}
