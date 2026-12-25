package com.knightlight.game;

import org.junit.Test;
import java.lang.reflect.Method;

/**
 * Difficulty probe: plays a level-appropriate player against one regular, one titan
 * and one unicorn per sampled floor, using the real Game.spawnScaledSpecial path.
 * Prints one PROBE line per battle; no assertions on balance (informational).
 */
public class DifficultyProbeTest {

    private static Object invokeDeclared(Object target, String name, Object... args) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name)) continue;
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length != args.length) continue;
                boolean ok = true;
                for (int i = 0; i < pt.length; i++) {
                    Object a = args[i];
                    if (a == null) { if (pt[i].isPrimitive()) ok = false; }
                    else if (pt[i] == int.class && !(a instanceof Integer)) ok = false;
                    else if (pt[i] == float.class && !(a instanceof Float)) ok = false;
                    else if (!pt[i].isPrimitive() && !pt[i].isInstance(a)) ok = false;
                }
                if (!ok) continue;
                m.setAccessible(true);
                return m.invoke(target, args);
            }
            c = c.getSuperclass();
        }
        throw new NoSuchMethodException(name);
    }

    private static Player realisticPlayer(int level) throws Exception {
        Player p = new Player(0, 0);
        p.setLevel(level);
        p.recalculateStatsFromEquipment();
        if (level > 1) invokeDeclared(p, "applyLevelUpStats", level - 1);
        p.setCurrentHealth(p.getMaxHealth());
        return p;
    }

    /** Attack-only battle, no stat overrides. Returns {won(1/0), rounds, hpLost}. */
    private static int[] fightNoBonus(Player p, Enemy e, Dungeon d) {
        int hp0 = p.getCurrentHealth();
        Battle b = new Battle(p, e, d);
        int rounds = 0;
        while (!b.isOver() && rounds < 1000) {
            if (b.getState() == Battle.State.PLAYER_TURN) {
                b.playerAttack();
                rounds++;
            } else if (b.getState() == Battle.State.ENEMY_TURN) {
                b.enemyTurn();
            } else break;
        }
        return new int[]{b.getState() == Battle.State.VICTORY ? 1 : 0, rounds,
                Math.max(0, hp0 - p.getCurrentHealth())};
    }

    @Test
    public void difficultyBands() throws Exception {
        int[] floors = {5, 10, 20, 30, 40, 50, 60, 70, 80, 90, 99};
        System.out.println("PROBE floor lvl pHP pATK | kind enemy eHP eATK | rounds result hpLost");
        for (int floor : floors) {
            DungeonManager dm = DungeonManager.builder().maxFloor(99).build();
            DungeonLevel level = dm.getOrCreateLevel(floor);
            for (int kind = 0; kind < 3; kind++) {
                for (int sample = 0; sample < 2; sample++) {
                    Player p = realisticPlayer(Math.min(100, floor));
                    Game g = new Game();
                    Enemy e;
                    if (kind == 0) {
                        EnemyType t = EnemyType.getRandomRegularMonster(floor);
                        e = new Enemy(0, 0, g.getDungeon(), t, t.name());
                        e.maxHealth = level.getScaledEnemyHP();
                        e.setCurrentHealth(e.maxHealth);
                        e.setAttack(level.getScaledEnemyAttack());
                        e.setArmor(level.getScaledEnemyDefense());
                    } else if (kind == 1) {
                        e = (Enemy) invokeDeclared(g, "spawnScaledSpecial", level,
                                EnemyType.getRandomTitan(), 1f, "PROBE");
                    } else {
                        e = (Enemy) invokeDeclared(g, "spawnScaledSpecial", level,
                                EnemyType.UNICORN, 1f, "PROBE");
                    }
                    String label = kind == 0 ? "regular" : kind == 1 ? "titan" : "unicorn";
                    if (e == null) {
                        System.out.println("PROBE floor=" + floor + " " + label + " spawn=null");
                        continue;
                    }
                    int[] r = fightNoBonus(p, e, g.getDungeon());
                    System.out.println("PROBE " + floor + " lvl" + p.getLevel()
                            + " pHP" + p.getMaxHealth() + " pATK" + p.getAttack()
                            + " | " + label + " " + e.getName()
                            + " eHP" + e.getMaxHealth() + " eATK" + e.getAttack()
                            + " | rounds" + r[1] + " " + (r[0] == 1 ? "W" : "L")
                            + " hpLost" + r[2]);
                }
            }
        }
    }
}
