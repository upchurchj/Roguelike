package com.knightlight.balance;

public final class SustainProbe {

    /** Wire these to Player / DungeonLevel. Nothing here should be a constant in the test. */
    interface Curves {
        int maxHp(int level);
        int def(int level);
        int atk(int level);          // player ATK (damage dealt == raw ATK; no enemy DEF)
        int lifesteal(int level);    // LS stat, clamp 25 in code
        double dodge(int level);     // already clamped at MAX_DODGE_PERCENT
        int enemyAtk(int floor);
        int enemyHp(int floor);
    }

    /** Damage exactly as CombatSystem does it. */
    static double calcDamage(double atk, double def) {
        return Math.round(atk * 11.5 / (11.5 + 0.5 * def)); // == atk*23/(23+def)
    }

    /** EXACT P(death within maxRounds) from full HP, by DP over HP. O(rounds * H). */
    static double pExact(int H, int h, int d, double q, int maxRounds) {
        double[] p = new double[H + 1], nxt = new double[H + 1];
        p[H] = 1.0;
        double dead = 0;
        for (int t = 0; t < maxRounds; t++) {
            java.util.Arrays.fill(nxt, 0);
            for (int hp = 1; hp <= H; hp++) {
                double m = p[hp];
                if (m == 0) continue;
                int after = Math.min(H, hp + h);
                nxt[after] += m * (1 - q);
                if (after - d > 0) nxt[after - d] += m * q; else dead += m * q;
            }
            System.arraycopy(nxt, 0, p, 0, p.length);
            double alive = 0;
            for (int hp = 1; hp <= H; hp++) alive += p[hp];
            if (alive < 1e-12) break;
        }
        return dead;
    }

    public static void main(String[] args) {
        Curves c = new HandoffCurves(); // replace with real wiring
        int[] levels = {1, 10, 20, 30, 34, 50, 75, 99};
        int[] floors = {1, 10, 20, 34, 50, 75, 99};
        System.out.println("level,floor,H,def,eAtk,d,h,q,rho,N,theta,p_diff,p_lund,p_exact");
        for (int L : levels) for (int f : floors) {
            double H = c.maxHp(L);
            double d = Math.max(1, calcDamage(c.enemyAtk(f), c.def(L)));
            double h = Math.max(1, Math.min(0.02 * H, c.atk(L) * Math.min(25, c.lifesteal(L)) / 100.0));
            double q = 1.0 - c.dodge(L);
            double rho = q * d / h;
            double N = H / d;
            int Hi = (int) H, hi = (int) Math.max(1, Math.round(h)), di = (int) Math.max(1, Math.round(d));
            SustainWalk w = new SustainWalk(Hi, h, d, q);
            double pe = pExact(Hi, hi, di, q, 4000);
            System.out.printf("%d,%d,%.0f,%d,%d,%.1f,%.1f,%.2f,%.3f,%.1f,%.5f,%.3e,%.3e,%.3e%n",
                    L, f, H, c.def(L), c.enemyAtk(f), d, h, q, rho, N, w.lundbergTheta(),
                    w.pDiffusion(), w.pLundberg(), pe);
        }
    }

    /** PLACEHOLDER: HP/DEF@99 and eATK/eHP from the handoff; atk/lifesteal/dodge are GUESSES. */
    static final class HandoffCurves implements Curves {
        public int maxHp(int l) { return (int) Math.round(145 * Math.pow(1.034, l - 1)); }
        public int def(int l)   { return (int) Math.round( 24 * Math.pow(1.043, l - 1)); }
        public int atk(int l)   { return 15 + 9 * (l - 1); }                          // GUESS
        public int lifesteal(int l) { return Math.min(25, 5 + l / 4); }               // GUESS
        public double dodge(int l)  { return Math.min(0.60, 0.02 + 0.58 * (l - 1) / 98.0); } // GUESS
        public int enemyAtk(int f)  { return (int) Math.round(5 + 5.5 * f); }
        public int enemyHp(int f)   { return (int) Math.round(20 + 3 * Math.pow(f, 1.8)); }
    }
}
