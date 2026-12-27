package com.knightlight.balance;

import java.lang.reflect.*;

public final class BalanceDump {
    static final ClassLoader CL = BalanceDump.class.getClassLoader();

    public static void main(String[] args) throws Exception {
        Class<?> P = Class.forName("com.knightlight.game.Player", true, CL);
        Class<?> D = Class.forName("com.knightlight.game.DungeonLevel", true, CL);
        Class<?> G = Class.forName("com.knightlight.game.GameBalance", true, CL);

        System.out.println("\n== GameBalance numeric constants ==");
        for (Field f : G.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            Object v = f.get(null);
            if (v instanceof Number || v instanceof String)
                System.out.println("  " + f.getName() + " = " + v);
        }

        System.out.println("\n== Player methods ==");
        for (Method m : P.getDeclaredMethods()) System.out.println("  " + m);

        System.out.println("\n== DungeonLevel methods ==");
        for (Method m : D.getDeclaredMethods()) System.out.println("  " + m);

        Method apply = find(P, "applyLevelUpStats", int.class);
        Method recalc = find(P, "recalculateStatsFromEquipment");
        if (apply != null) apply.setAccessible(true);
        if (recalc != null) recalc.setAccessible(true);

        System.out.println("\n== player base table (no gear, no allocated points) ==");
        System.out.println("level,hp,def,atk,ls,dodge,crit");
        for (int L = 1; L <= 99; L++) {
            Object p = instantiate(P);
            if (p == null) { System.out.println("instantiate failed"); break; }
            setInt(p, "level", 1);
            if (apply != null) apply.invoke(p, L - 1);
            setInt(p, "level", L);
            if (recalc != null) recalc.invoke(p);
            System.out.printf("%d,%s,%s,%s,%s,%s,%s%n", L,
                    get(p, "getMaxHealth", "getMaxHp", "getHp"),
                    get(p, "getDefense", "getArmor", "getDef"),
                    get(p, "getAttack", "getAtk", "getPower"),
                    get(p, "getLifeStealChance", "getLifesteal"),
                    get(p, "getDodgeChance", "getDodge"),
                    get(p, "getCriticalChance", "getCrit"));
        }

        System.out.println("\n== dungeon scaling ==");
        System.out.println("floor,enemyAtk,enemyHp,enemyDef,enemyCount");
        for (int f = 1; f <= 99; f += 7) {
            Object dl = makeDungeon(D, f);
            System.out.printf("%d,%s,%s,%s,%s%n", f,
                    get(dl, "getScaledEnemyAttack", "getEnemyAttack", "getScaledEnemyAtk"),
                    get(dl, "getScaledEnemyHealth", "getEnemyHealth", "getScaledEnemyHp"),
                    get(dl, "getScaledEnemyDefense", "getEnemyDefense"),
                    get(dl, "getScaledEnemyCount", "getEnemyCount"));
        }
    }

    static Object makeDungeon(Class<?> D, int floor) {
        try {
            Method b = D.getDeclaredMethod("builder", int.class);
            b.setAccessible(true);
            Object builder = b.invoke(null, floor);
            Method build = builder.getClass().getDeclaredMethod("build");
            build.setAccessible(true);
            return build.invoke(builder);
        } catch (Throwable t) { return null; }
    }

    static Method find(Class<?> c, String name, Class<?>... ps) {
        try { Method m = c.getDeclaredMethod(name, ps); m.setAccessible(true); return m; }
        catch (Throwable t) { return null; }
    }

    static String get(Object o, String... names) {
        if (o == null) return "?";
        for (String n : names) {
            try {
                Method m = o.getClass().getDeclaredMethod(n);
                m.setAccessible(true);
                Object v = m.invoke(o);
                if (v != null) return String.valueOf(v);
            } catch (Throwable ignored) {}
        }
        return "?";
    }

    static Object instantiate(Class<?> c) {
        for (Constructor<?> k : c.getDeclaredConstructors()) {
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
        return null;
    }

    static void setInt(Object o, String field, int v) {
        try {
            Field f = o.getClass().getDeclaredField(field);
            f.setAccessible(true);
            f.setInt(o, v);
        } catch (Throwable ignored) {}
    }
}
