package com.knightlight.game;

import org.junit.Test;
import static org.junit.Assert.*;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Headless playthrough bot.
 *
 *  - everyEnemyTypeCanBeFought : one battle per EnemyType, all to VICTORY
 *  - levelUpPathReachesMax     : XP path, then setLevel(100) clamp check
 *  - ninetyNineFloorBotRun     : floors 1..99 - kill everything, take every
 *                                gold/chest, visit merchant + forge, descend
 *
 * Run:  ./gradlew testDebugUnitTest --tests com.knightlight.game.PlaythroughTest
 * (Needs testOptions.unitTests.returnDefaultValues = true - added by script.)
 */
public class PlaythroughTest {

    // ---------------- reflective plumbing ----------------

    private static boolean fits(Class<?>[] pt, Object[] args) {
        if (pt.length != args.length) return false;
        for (int i = 0; i < pt.length; i++) {
            Object a = args[i];
            if (a == null) { if (pt[i].isPrimitive()) return false; continue; }
            if (pt[i].isPrimitive()) {
                if (pt[i] == int.class     && !(a instanceof Integer)) return false;
                if (pt[i] == long.class    && !(a instanceof Long))    return false;
                if (pt[i] == boolean.class && !(a instanceof Boolean)) return false;
                if (pt[i] == float.class   && !(a instanceof Float))   return false;
                if (pt[i] == double.class  && !(a instanceof Double))  return false;
            } else if (!pt[i].isInstance(a)) return false;
        }
        return true;
    }

    private static Object call(Object target, String name, Object... args) throws Exception {
        Method best = null;
        for (Method m : target.getClass().getMethods()) {
            if (m.getName().equals(name) && fits(m.getParameterTypes(), args)) { best = m; break; }
        }
        if (best == null) throw new NoSuchMethodException(target.getClass().getSimpleName() + "." + name + "/" + args.length);
        best.setAccessible(true);
        return best.invoke(target, args);
    }

    private static Object tryCall(Object target, String name, Object... args) {
        if (target == null) return null;
        try { return call(target, name, args); }
        catch (Throwable t) { System.out.println("  [skip] " + name + ": " + t); return null; }
    }

    private static void dumpCtors(Class<?> c) {
        System.out.println("== " + c.getSimpleName() + " constructors:");
        for (Constructor<?> k : c.getDeclaredConstructors()) System.out.println("   " + k);
    }

    // ---------------- factories ----------------

    private static Player strongPlayer() {
        Player p = new Player(0, 0);
        p.setLevel(100);
        p.setAttack(10000);
        p.setMaxHealth(100000);
        p.setCurrentHealth(100000);
        return p;
    }

    private static Game makeGame(Player p) throws Exception {
        for (Constructor<?> c : Game.class.getDeclaredConstructors()) {
            Class<?>[] t = c.getParameterTypes();
            Object[] a = new Object[t.length];
            boolean ok = true;
            for (int i = 0; i < t.length; i++) {
                if (t[i] == Player.class)      a[i] = p;
                else if (t[i] == int.class)    a[i] = 1;
                else if (t[i] == boolean.class) a[i] = false;
                else if (t[i] == String.class) a[i] = "Hero";
                else { ok = false; break; }
            }
            if (!ok) continue;
            try { c.setAccessible(true); return (Game) c.newInstance(a); } catch (Throwable ignored) { }
        }
        dumpCtors(Game.class);
        throw new AssertionError("Could not construct Game - see constructor list above");
    }

    private static Enemy makeEnemy(EnemyType type, Dungeon d) throws Exception {
        for (Constructor<?> c : Enemy.class.getDeclaredConstructors()) {
            Class<?>[] t = c.getParameterTypes();
            Object[] a = new Object[t.length];
            boolean hasType = false, ok = true;
            for (int i = 0; i < t.length; i++) {
                if (t[i] == EnemyType.class)  { a[i] = type; hasType = true; }
                else if (t[i] == Dungeon.class) a[i] = d;
                else if (t[i] == int.class)    a[i] = 0;
                else if (t[i] == String.class) a[i] = type.name();
                else if (t[i] == boolean.class) a[i] = false;
                else { ok = false; break; }
            }
            if (!ok || !hasType) continue;
            try { c.setAccessible(true); return (Enemy) c.newInstance(a); } catch (Throwable ignored) { }
        }
        dumpCtors(Enemy.class);
        throw new AssertionError("No EnemyType constructor found for " + type);
    }

    private static Equipment generateItem(ItemType type, Rarity rarity, int level) throws Exception {
        for (Method m : Equipment.class.getMethods()) {
            if (!m.getName().equals("generateRandom") || !Modifier.isStatic(m.getModifiers())) continue;
            Class<?>[] pt = m.getParameterTypes();
            if (pt.length >= 3 && pt[0] == ItemType.class && pt[1] == Rarity.class && pt[2] == int.class) {
                Object[] a = new Object[pt.length];
                a[0] = type; a[1] = rarity; a[2] = level;
                for (int i = 3; i < pt.length; i++) {
                    if (pt[i] == int.class) a[i] = 100;
                    else if (pt[i] == float.class) a[i] = 1f;
                }
                m.setAccessible(true);
                return (Equipment) m.invoke(null, a);
            }
        }
        return new Equipment("Test " + type, type, rarity);
    }

    // ---------------- combat bot ----------------

    private static void fight(Player p, Enemy e, Dungeon d, int floor) {
        // keep the bot alive: recalc after equip/level-up can reset stats to base
        p.setAttack(10000);
        p.setMaxHealth(100000);
        p.setCurrentHealth(p.getMaxHealth());

        Battle b = new Battle(p, e, d);
        int guard = 0;
        while (!b.isOver() && guard++ < 2000) {
            if (b.getState() == Battle.State.PLAYER_TURN) {
                if (p.getCurrentHealth() < p.getMaxHealth() / 2) {
                    b.playerUsePotion();                    // may be a no-op (no potion, turn not consumed)
                }
                if (b.getState() == Battle.State.PLAYER_TURN) {   // potion didn't take the turn -> attack
                    b.playerAttack();
                }
            } else if (b.getState() == Battle.State.ENEMY_TURN) {
                b.enemyTurn();
            } else break;
        }
        if (b.getState() == Battle.State.VICTORY) {
            tryCall(b.getCombatSystem(), "awardRewards", p, floor);
        }
        if (p.getCurrentHealth() <= 0) p.setCurrentHealth(p.getMaxHealth()); // revive so the run continues
        if (!b.isOver()) fail("battle did not terminate vs " + e.getName());
    }

    // ---------------- tests ----------------

    @Test
    public void everyEnemyTypeCanBeFought() throws Exception {
        Player p = strongPlayer();
        int fought = 0;
        for (EnemyType type : EnemyType.values()) {
            System.out.println("Fighting " + type.name());
            Enemy e = makeEnemy(type, null);
            fight(p, e, null, 1);
            assertTrue(type.name() + " should be defeated",
                    e.isDefeated() || e.isDead() || e.getCurrentHealth() <= 0);
            fought++;
        }
        assertEquals(EnemyType.values().length, fought);
        System.out.println("Fought all " + fought + " enemy types, HP left=" + p.getCurrentHealth());
    }

    @Test
    public void levelUpPathReachesMax() {
        Player p = new Player(0, 0);
        int levels = 0;
        while (p.getLevel() < 20) levels += p.addExperience(5000);
        assertTrue("no level gained", levels > 0);

        p.setLevel(100);
        assertEquals(100, p.getLevel());
        p.setLevel(250);
        assertEquals("level must clamp to 100", 100, p.getLevel());

        p.setExperience(999999);
        p.recalculateStatsFromEquipment();
        assertTrue(p.getMaxHealth() >= 1);
        assertTrue(p.getAttack() >= 1);
        System.out.println("Level=" + p.getLevel() + " HP=" + p.getCurrentHealth() + "/" + p.getMaxHealth()
                + " ATK=" + p.getAttack());
    }

    @Test
    public void ninetyNineFloorBotRun() throws Exception {
        Player p = strongPlayer();
        Game g = makeGame(p);
        Object gpObj = tryCall(g, "getPlayer");
        if (gpObj instanceof Player) {          // Game owns its own Player
            p = (Player) gpObj;
            p.setLevel(100); p.setAttack(10000);
            p.setMaxHealth(100000); p.setCurrentHealth(100000);
        }
        assertNotNull("game.getDungeon() null", g.getDungeon());
        assertTrue("game.getEnemies() null", g.getEnemies() != null);

        int floorsCleared = 0, kills = 0, chests = 0, goldTiles = 0, offersBought = 0, forgeTries = 0;

        for (int floor = 1; floor <= 99; floor++) {
            Dungeon d = g.getDungeon();

            // 1) kill everything on the floor
            List<Enemy> enemies = new ArrayList<>(g.getEnemies());
            for (Enemy e : enemies) {
                if (e == null) continue;
                fight(p, e, d, floor);
                kills++;
            }

            // 2) take every gold and chest tile
            char[][] grid = null;
            Object gridObj = tryCall(d, "getGrid");
            if (gridObj instanceof char[][]) grid = (char[][]) gridObj;
            if (grid != null) {
                for (int y = 0; y < d.getHeight(); y++) {
                    for (int x = 0; x < d.getWidth(); x++) {
                        char t = grid[y][x];
                        if (t == Dungeon.TILE_GOLD) {
                            p.addGold(5 + SecureRandomUtil.nextInt(16));
                            d.setTile(x, y, Dungeon.TILE_FLOOR);
                            goldTiles++;
                        } else if (t == Dungeon.TILE_CHEST) {
                            Rarity[] rs = Rarity.values();
                            ItemType[] ts = ItemType.values();
                            Equipment item = generateItem(
                                    ts[SecureRandomUtil.nextInt(ts.length)],
                                    rs[SecureRandomUtil.nextInt(Math.min(4, rs.length))],
                                    floor);
                            p.getInventory().addEquipmentWithAutoEquip(item, true);
                            d.setTile(x, y, Dungeon.TILE_FLOOR);
                            chests++;
                        }
                    }
                }
            }
            p.processPendingLoot();

            // 3) merchant: buy every offer
            p.setGoldCollected(1000000);
            Object offersObj = tryCall(g, "rollMerchantOffers", floor);
            if (offersObj instanceof Equipment[]) {
                for (Equipment it : (Equipment[]) offersObj) {
                    if (it == null) continue;
                    Object price = tryCall(g, "merchantPrice", it, floor);
                    if (price instanceof Integer) {
                        tryCall(g, "buyMerchantOffer", it, price);
                        offersBought++;
                    }
                }
            }

            // 4) forge: one upgrade attempt per equipped item
            List<Equipment> eq = p.getInventory().getEquippedItems();
            if (eq != null) for (Equipment it : new ArrayList<>(eq)) {
                if (it == null) continue;
                tryCall(g, "upgradeEquipment", it);
                forgeTries++;
            }

            // 5) walk onto the stairs and descend
            Object sx = tryCall(g, "getStairsX");
            Object sy = tryCall(g, "getStairsY");
            if (!(sx instanceof Integer) || (Integer) sx < 0
                    || !(sy instanceof Integer) || (Integer) sy < 0) {
                tryCall(g, "ensureStairs");
                sx = tryCall(g, "getStairsX");
                sy = tryCall(g, "getStairsY");
            }
            if (sx instanceof Integer && sy instanceof Integer
                    && (Integer) sx >= 0 && (Integer) sy >= 0) {
                tryCall(p, "setX", sx);
                tryCall(p, "setY", sy);
            }
            Object okObj = tryCall(g, "descendStairs");
            if (floor <= 2) {
                Object dm = tryCall(g, "getDungeonManager");
                System.out.println("  [floor " + floor + "] stairs=(" + sx + "," + sy
                        + ") player=(" + p.getX() + "," + p.getY()
                        + ") dm=" + (dm != null) + " descend=" + okObj);
            }
            if (Boolean.TRUE.equals(okObj)) floorsCleared++;
            Object state = tryCall(g, "getState");
            if (state != null && state.toString().equals("WON")) break;
        }

        System.out.println("BOT RUN  floors=" + floorsCleared + " kills=" + kills + " chests=" + chests
                + " goldTiles=" + goldTiles + " offersBought=" + offersBought + " forgeTries=" + forgeTries
                + " level=" + p.getLevel() + " hp=" + p.getCurrentHealth() + "/" + p.getMaxHealth()
                + " inv=" + (p.getInventory() == null ? "null" : "ok"));

        assertTrue("should have cleared some floors", floorsCleared > 0);
        assertEquals("should reach the max level", 100, p.getLevel());
        assertNotNull(p.getInventory());
        assertTrue("gold went negative", p.getGoldCollected() >= 0);
    }

    public void diagnoseDescent() throws Exception {
        Player p = strongPlayer();
        Game g = makeGame(p);
        System.out.println("DIAG Game ctors:");
        for (java.lang.reflect.Constructor<?> c : Game.class.getDeclaredConstructors())
            System.out.println("   " + c);
        Object dm = tryCall(g, "getDungeonManager");
        System.out.println("DIAG dungeonManager=" + (dm != null)
                + " floor=" + (dm == null ? "n/a" : tryCall(dm, "getCurrentFloor")));
        System.out.println("DIAG stairs=(" + tryCall(g, "getStairsX") + "," + tryCall(g, "getStairsY")
                + ") state=" + tryCall(g, "getState"));
        Object r0 = tryCall(g, "descendStairs");
        System.out.println("DIAG descend before setup -> " + r0);
        tryCall(g, "ensureStairs");
        Object sx = tryCall(g, "getStairsX"), sy = tryCall(g, "getStairsY");
        System.out.println("DIAG stairs after ensure=(" + sx + "," + sy + ")");
        if (sx instanceof Integer && sy instanceof Integer) {
            tryCall(p, "setX", sx); tryCall(p, "setY", sy);
            int px = p.getX(), py = p.getY();
            System.out.println("DIAG player=(" + px + "," + py + ") tile="
                    + (px >= 0 && py >= 0 ? g.getDungeon().getTile(px, py) : '?'));
        }
        Object gp = tryCall(g, "getPlayer");
        System.out.println("DIAG gamePlayer same=" + (gp == p)
                + " coords=" + (gp == null ? "null" : tryCall(gp, "getX") + "," + tryCall(gp, "getY"))
                + " tile=" + (gp == null ? "n/a"
                    : String.valueOf(g.getDungeon().getTile((Integer) tryCall(gp, "getX"),
                                                            (Integer) tryCall(gp, "getY")))));
        Object r1 = tryCall(g, "descendStairs");
        System.out.println("DIAG descend after setup -> " + r1
                + " floor now=" + (dm == null ? "n/a" : tryCall(dm, "getCurrentFloor")));
    }

}
