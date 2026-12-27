package com.knightlight.balance;

import java.util.Random;

/**
 * The sustain loop as a random walk on [0,H].
 * Per round: HP += h (capped at H in the game model), then HP -= d with probability q.
 */
final class SustainWalk {
    final int H;
    final double h, d, q;

    SustainWalk(int H, double h, double d, double q) {
        if (H <= 0 || h < 0 || d <= 0 || q < 0 || q > 1) throw new IllegalArgumentException();
        this.H = H; this.h = h; this.d = d; this.q = q;
    }

    double mu() { return h - q * d; }
    double sigma2() { return q * (1 - q) * d * d; }

    /** Diffusion approximation of the UNBOUNDED ruin probability: P(ever hit 0 from H) ~ exp(-2 mu H / sigma^2). */
    double pDiffusion() {
        if (mu() <= 0) return 1.0;
        return Math.exp(-2.0 * mu() * H / sigma2());
    }

    /** Adjustment coefficient: positive root of E[e^{-theta X}] = 1, X = +h w.p. (1-q), h-d w.p. q. NaN if drift <= 0. */
    double lundbergTheta() {
        if (mu() <= 0) return Double.NaN;
        double lo = 0.0, hi = 1e-9;
        while (g(hi) <= 0) { lo = hi; hi *= 2; if (hi > 1e9) return Double.NaN; }
        for (int i = 0; i < 200; i++) {
            double mid = 0.5 * (lo + hi);
            if (g(mid) < 0) lo = mid; else hi = mid;
        }
        return 0.5 * (lo + hi);
    }

    /** expm1 avoids catastrophic cancellation at t -> 0. */
    private double g(double t) {
        return (1 - q) * Math.expm1(-t * h) + q * Math.expm1(-t * (h - d));
    }

    double pLundberg() {
        double th = lundbergTheta();
        return Double.isNaN(th) ? 1.0 : Math.exp(-th * H);
    }

    /** Monte Carlo of the UNBOUNDED walk (no heal cap), start at H. This is what pDiffusion/pLundberg model. */
    double pMonteCarloUnbounded(int runs, long seed, int maxRounds) {
        Random rnd = new Random(seed);
        int hI = (int) Math.round(h), dI = (int) Math.round(d), dead = 0;
        for (int i = 0; i < runs; i++) {
            int hp = H;
            for (int t = 0; t < maxRounds; t++) {
                hp += hI;
                if (rnd.nextDouble() < q) hp -= dI;
                if (hp <= 0) { dead++; break; }
            }
        }
        return dead / (double) runs;
    }

    /** Monte Carlo of the GAME model: heal capped at H, finite horizon maxRounds. */
    double pMonteCarloCapped(int runs, long seed, int maxRounds) {
        Random rnd = new Random(seed);
        int hI = (int) Math.round(h), dI = (int) Math.round(d), dead = 0;
        for (int i = 0; i < runs; i++) {
            int hp = H;
            for (int t = 0; t < maxRounds; t++) {
                hp = Math.min(H, hp + hI);
                if (rnd.nextDouble() < q) hp -= dI;
                if (hp <= 0) { dead++; break; }
            }
        }
        return dead / (double) runs;
    }
}
