package com.knightlight.balance;

public final class SustainLawTest {

    public static void main(String[] args) {
        // floor-34 bot, 2% cap: H=880, h=17.6, d=35, q=0.4
        check("cap2 (drift +3.6)", new SustainWalk(880, 17.6, 35, 0.4), 20_000, 1, 5_000);
        // same, cap 1%: h=8.8 -> drift -5.2
        check("cap1 (drift -5.2)", new SustainWalk(880, 8.8, 35, 0.4), 20_000, 2, 5_000);
        // a case where MC can actually see the number
        check("validation", new SustainWalk(200, 2.0, 10, 0.19), 50_000, 3, 3_000);
        System.out.println("OK");
    }

    private static void check(String name, SustainWalk w, int runs, long seed, int maxRounds) {
        double mc = w.pMonteCarloUnbounded(runs, seed, maxRounds);
        double df = w.pDiffusion();
        double lu = w.pLundberg();
        System.out.printf("%-18s mu=%7.2f theta=%8.5f P_diff=%.3e P_lund=%.3e P_mc=%.4f%n",
                name, w.mu(), w.lundbergTheta(), df, lu, mc);

        if (w.mu() <= 0) {
            assertTrue(name + ": negative drift must die", mc > 0.999);
            assertTrue(name + ": formula must say 1", df == 1.0);
        } else if (mc == 0) {
            // nobody died in the sample: the law must predict something truly tiny
            assertTrue(name + ": P_lund too big for an all-survive sample (" + lu + ")", lu < 1e-3);
        } else {
            // Lundberg is an upper bound (constant C <= 1), so expect lu/mc in ~[1, 5]
            double ratio = lu / mc;
            System.out.printf("                   lu/mc = %.2f   diff/mc = %.2f%n", ratio, df / mc);
            assertTrue(name + ": P_lund within 5x of MC (lu/mc=" + ratio + ")", ratio > 0.2 && ratio < 5.0);
        }
    }

    private static void assertTrue(String msg, boolean b) {
        if (!b) throw new AssertionError(msg);
    }
}
