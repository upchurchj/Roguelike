package com.knightlight.balance;

import org.junit.Test;
import java.lang.reflect.*;
import java.util.*;

/**
 * Runs inside the Gradle unit-test classpath (mockable android.jar present),
 * so android.util.Log stubs do not blow up when Player loads.
 * Prints: GameBalance constants, Player base table, DungeonLevel scaling,
 * and the diagonal (level=floor) derived numbers.
 */
public class BalanceDumpTest {
    static final ClassLoader CL = BalanceDumpTest.class.getClassLoader();

    @Test
    public void dump() throws Exception {
        Class<?> P = Class.forName("com.knightlight.game.Player", true, CL);
        Class<?> D = Class.forName("com.knightlight.game.DungeonLevel", true, CL);
        Class<?> G = Class.forName("com.knightlight.game.GameBalance", true, CL);

        System.out.println("\n== GameBalance constants ==");
        for (Field f : G.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            Object v = f.get(null);
            if (v instanceof Number || v instanceof String)
                System.out.println("  " + f.getName() + " = " + v);
        }

        Method apply = find(P, "applyLevelUpStats", int.class);
        Method recalc = find(P, "recalculateStatsFromEquipment");

        System.out.println("\n== player base table (no gear, no allocated points) ==");
        System.out.println("level,hp,def,atk,ls,dodge,crit");
        for (int L = 1; L <= 99; L++) {
            Object p = player(P, L, apply, recalc);
            if (p == null) { System.out.println(L + ",<construct failed>"); return; }
            System.out.printf("%d,%d,%d,%d,%d,%d,%d%n", L,
                    num(p, "getMaxHealth"), num(p, "getArmor"), num(p, "getAttack"),
                    num(p, "getLifeStealChance"), num(p, "getDodgeChance"),
                    num(p, "getCriticalChance"));
        }

        System.out.println("\n== dungeon scaling ==");
        System.out.println("floor,eAtk,eHp,eDef,count");
        for (int f = 1; f <= 99; f += 7) {
            Object dl = dungeon(D, f);
            System.out.printf("%d,%d,%d,%d,%d%n", f,
                    num(dl, "getScaledEnemyAttack"), num(dl, "getScaledEnemyHP"),
                    num(dl, "getScaledEnemyDefense"), num(dl, "getScaledEnemyCount"));
        }

        System.out.println("\n== diagonal: player(L) vs dungeon(L), no gear, LS assumed 25 ==");
        System.out.println("L,H,def,atk,d_player,d_enemy,h,q,rho,N");
        for (int L = 1; L <= 99; L++) {
            Object p = player(P, L, apply, recalc);
            Object dl = dungeon(D, L);
            if (p == null || dl == null) continue;
            int H   = num(p, "getMaxHealth");
            int def = num(p, "getArmor");
            int atk = num(p, "getAttack");
            int dod = num(p, "getDodgeChance");
            int eAtk = num(dl, "getScaledEnemyAttack");
            int eDef = num(dl, "getScaledEnemyDefense");
            int dP = dmg(eAtk, def);
            int dE = dmg(atk, eDef);
            int h  = Math.max(1, Math.min(H * 2 / 100, dE * 25 / 100));
            double q = 1.0 - dod / 100.0;
            double rho = q * dP / h;
            System.out.printf("%d,%d,%d,%d,%d,%d,%d,%.2f,%.3f,%.1f%n",
                    L, H, def, atk, dP, dE, h, q, rho, H / (double) Math.max(1, dP));
        }
    }

    static int dmg(int atk, int def) {
        return (int) Math.round(atk * 11.5 / (11.5 + 0.5 * def));
    }

    static Object player(Class<?> P, int L, Method apply, Method recalc) {
        Object p = instantiate(P);
        if (p == null) return null;
        try { setInt(p, "level", 1); } catch (Throwable ignored) {}
        if (apply != null) { try { apply.invoke(p, L - 1); } catch (Throwable ignored) {} }
        try { setInt(p, "level", L); } catch (Throwable ignored) {}
        if (recalc != null) { try { recalc.invoke(p); } catch (Throwable ignored) {} }
        return p;
    }

    static Object dungeon(Class<?> D, int floor) {
        try {
            Method b = D.getDeclaredMethod("builder", int.class);
            b.setAccessible(true);
            Object bld = b.invoke(null, floor);
            Method build = bld.getClass().getDeclaredMethod("build");
            build.setAccessible(true);
            return build.invoke(bld);
        } catch (Throwable t) { return null; }
    }

    static Object instantiate(Class<?> c) {
        List<Constructor<?>> ks = new ArrayList<>(Arrays.asList(c.getDeclaredConstructors()));
        ks.sort(Comparator.comparingInt(Constructor::getParameterCount));
        for (Constructor<?> k : ks) {
            try {
                k.setAccessible(true);
                Class<?>[] t = k.getParameterTypes();
                Object[] a = new Object[t.length];
                for (int i = 0; i < t.length; i++) {
                    if (t[i] == int.class) a[i] = 1;
                    else if (t[i] == long.class) a[i] = 1L;
                    else if (t[i] == double.class) a[i] = 1.0;
                    else if (t[i] == boolean.class) a[i] = false;
                    else if (t[i] == String.class) a[i] = "probe";
                    else a[i] = null;
                }
                return k.newInstance(a);
            } catch (Throwable ignored) {}
        }
        try {
            Field uf = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            uf.setAccessible(true);
            Object u = uf.get(null);
            Method alloc = u.getClass().getMethod("allocateInstance", Class.class);
            return alloc.invoke(u, c);
        } catch (Throwable t) { return null; }
    }

    static int num(Object o, String getter) {
        if (o == null) return -1;
        try {
            Method m = o.getClass().getMethod(getter);
            Object v = m.invoke(o);
            return v == null ? -1 : ((Number) v).intValue();
        } catch (Throwable t) { return -1; }
    }

    static Method find(Class<?> c, String name, Class<?>... ps) {
        try { Method m = c.getDeclaredMethod(name, ps); m.setAccessible(true); return m; }
        catch (Throwable t) { return null; }
    }

    static void setInt(Object o, String field, int v) throws Exception {
        Field f = o.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.setInt(o, v);
    }
}
