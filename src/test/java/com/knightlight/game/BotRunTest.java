package com.knightlight.game;

import org.junit.Test;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Bot run v2: full 1..99 runs with real per-floor enemy scaling, Battle combat,
 * potions, chests, merchant shopping, awardRewards loot/XP, level-up point
 * spending (1 HP / 1 ATK / 1 DEF per level) and HP carried between floors.
 * Informational only: no assertions.
 */
public class BotRunTest {

    private static final int RUNS = 100;
    /** Fraction of regular enemies on each floor the bot fights. */
    private static final double FIGHT_FRACTION = 0.5;
    private static final boolean USE_MERCHANT = true;
    private static final boolean USE_CHESTS = true;
    private static final boolean USE_FORGE = true;
    /** Every equipped item is raised to this forge level before any slot goes higher. */
    private static final int FORGE_TARGET = 4;
    private static final int POTION_BELOW_PCT = 35;
    /** Fraction of max HP healed after every victory; 0.0 disables. */
    private static final double KILL_HEAL_PCT = 0.0;
    /** Multiplies XP awarded per kill; 1.0 disables. */
    private static final double EXP_MULTIPLIER = 1.0;
    /** qualityShift percent added to chest/merchant loot; 0 disables. */
    private static final int LOOT_QUALITY_SHIFT = 0;
    /** Enemy-curve sensitivity: multiply enemy HP / ATK at battle entry. 1.0 = inert baseline. */
    private static final double ENEMY_HP_MULT = 1.0;
    private static final double ENEMY_ATK_MULT = 1.0;
    /** Player DEF sensitivity: multiplies baseArmor once per run. 1.0 = inert baseline. */
    private static final double PLAYER_ARMOR_MULT = 1.0;
    /** Arm knobs: ART_MULT 0 = no artifact, 1 = art1, 10 = art10 (x10 artifact bonuses).
     *  STAT_MULT 1.0 = baseline; >1.0 multiplies finished ATK/DEF/maxHP after recalc (p25=1.25, p50=1.5). */
    private static final double ART_MULT = 0.0;
    private static final double STAT_MULT = 1.0;
    private static Player statBoostFor = null;
    private static Player armorScaledFor = null;


    /** Fraction of max HP restored between floors; 0.0 disables. */
    private static final double REST_HEAL_PCT = 0.0;
    /** Per level: 3 points -> 1 HP, 1 ATK, 1 DEF. */
    private static final int SPEND_HP = 1, SPEND_ATK = 1, SPEND_DEF = 1;

    private static class Spawn {
        Enemy enemy; boolean titan;
        Spawn(Enemy e, boolean t) { enemy = e; titan = t; }
    }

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

    private static Object getField(Object target, String name) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }

    /** Total XP across levels, using the 100*1.5^(L-1) threshold curve. */
    private static double totalXp(Player p) {
        double t = p.getExperience();
        for (int k = 1; k < p.getLevel(); k++) t += 100.0 * Math.pow(1.5, k - 1);
        return t;
    }

    private static double scoreOf(InventorySystem inv, Equipment item) throws Exception {
        return (Double) invokeDeclared(inv, "itemScore", item);
    }


    /** Applies ENEMY_HP_MULT / ENEMY_ATK_MULT to a spawned enemy. Inert when both are 1.0. */

    /** Scales the player's baseArmor once per run; recalc propagates it to armor. */
    /** APPLY TOTAL ARMOR v2: recalc, then multiply the whole armor value. Cannot compound. */
    private static void applyPlayerArmorScale(Player p) {
        if (PLAYER_ARMOR_MULT == 1.0) return;
        try {
            p.recalculateStatsFromEquipment();
            int cur = ((Number) getField(p, "armor")).intValue();
            setField(p, "armor", Math.max(0, (int) Math.round(cur * PLAYER_ARMOR_MULT)));
            setField(p, "baseArmor", ((Number) getField(p, "baseArmor")).intValue());
        } catch (Exception ex) {
            System.out.println("ARMOR-SCALE-FAIL: " + ex);
        }
    }

    /** Multiplies one numeric field by name, walking up to Character for attack/maxHealth. */
    private static void scaleNumericField(Object o, String name, double mult) throws Exception {
        Class<?> c = o.getClass();
        java.lang.reflect.Field f = null;
        while (c != null && f == null) {
            try { f = c.getDeclaredField(name); } catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        if (f == null) throw new NoSuchFieldException(name);
        f.setAccessible(true);
        Class<?> t = f.getType();
        if (t == int.class) f.setInt(o, Math.max(1, (int) Math.round(f.getInt(o) * mult)));
        else if (t == float.class) f.setFloat(o, (float) (f.getFloat(o) * mult));
        else if (t == double.class) f.setDouble(o, f.getDouble(o) * mult);
    }

    /** Mirrors the real unicorn-shard path: generateArtifact(1) -> auto-equip -> recalc. */
    private static void grantStartArtifact(Player p) {
        if (ART_MULT <= 0.0) return;
        try {
            Equipment art = Equipment.generateArtifact(1);
            if (ART_MULT != 1.0) {
                scaleNumericField(art, "attackBonus", ART_MULT);
                scaleNumericField(art, "defenseBonus", ART_MULT);
                scaleNumericField(art, "healthBonus", ART_MULT);
                scaleNumericField(art, "critChance", ART_MULT);
                scaleNumericField(art, "dodgeChance", ART_MULT);
            }
            InventorySystem inv = p.getInventory();
            if (!(inv != null && inv.addEquipmentWithAutoEquip(art))) p.addPendingLoot(art);
            p.recalculateStatsFromEquipment();
        } catch (Exception ex) {
            System.out.println("ARTIFACT-GRANT-FAIL: " + ex);
        }
    }

    /** STAT_MULT on the finished build: recalc from base+gear, then multiply ATK / armor / maxHP.
     *  Called before every battle so internal recalcs (level-up spend, merchant, forge, loot)
     *  are re-covered and never compound. HP refilled to the boosted max once per run, then
     *  carried through unchanged (no free heal). */
    private static void applyStatBoost(Player p) {
        if (STAT_MULT == 1.0) return;
        try {
            int hpBefore = p.getCurrentHealth();
            p.recalculateStatsFromEquipment();
            scaleNumericField(p, "attack", STAT_MULT);
            scaleNumericField(p, "armor", STAT_MULT);
            scaleNumericField(p, "maxHealth", STAT_MULT);
            if (statBoostFor != p) {
                statBoostFor = p;
                setField(p, "currentHealth", p.getMaxHealth());
            } else {
                setField(p, "currentHealth", Math.min(hpBefore, p.getMaxHealth()));
            }
        } catch (Exception ex) {
            System.out.println("STAT-BOOST-FAIL: " + ex);
        }
    }

    private static Enemy applyEnemyScale(Enemy e) {
        if (e == null) return null;
        if (ENEMY_HP_MULT != 1.0) {
            int hp = Math.max(1, (int) Math.round(e.getMaxHealth() * ENEMY_HP_MULT));
            e.setMaxHealth(hp);
            e.setCurrentHealth(hp);
        }
        if (ENEMY_ATK_MULT != 1.0) {
            int atk = Math.max(1, (int) Math.round(e.getAttack() * ENEMY_ATK_MULT));
            e.setAttack(atk);
        }
        return e;
    }

    private static Enemy makeRegular(Game g, DungeonLevel level, int floor) {
        EnemyType t = EnemyType.getRandomRegularMonster(floor);
        Enemy e = new Enemy(0, 0, g.getDungeon(), t, t.name());
        e.maxHealth = level.getScaledEnemyHP();
        e.setCurrentHealth(e.maxHealth);
        e.setAttack(level.getScaledEnemyAttack());
        e.setArmor(level.getScaledEnemyDefense());
        return e;
    }

    private static void spendPoints(Player p) {
        while (p.getLevelUpPoints() >= 3) {
            if (!p.spendLevelUpPoints(SPEND_HP, SPEND_ATK, SPEND_DEF, 0, 0)) break;
        }
        int rem = p.getLevelUpPoints();
        if (rem > 0) p.spendLevelUpPoints(rem, 0, 0, 0, 0);
    }

    /** Opens the 1-3 chests the floor generated: loot at difficultyMod 0.5, rarity bonus included. */
    private static void openChests(Player p, int floor) throws Exception {
        if (!USE_CHESTS) return;
        int chestCount = 1 + SecureRandomUtil.nextInt(3);
        LootTable lt = LootTable.getInstance();
        InventorySystem inv = p.getInventory();
        for (int i = 0; i < chestCount; i++) {
            Equipment item = lt.generateLoot(Math.max(1, Math.min(floor, 99)), 0.5, p.getRarityDropBonus(), LOOT_QUALITY_SHIFT);
            if (item == null) continue;
            if (inv != null && inv.addEquipmentWithAutoEquip(item)) {
                p.recalculateStatsFromEquipment();
            } else {
                p.addPendingLoot(item);
                p.processPendingLoot();
            }
        }
    }

    /** Buys merchant offers that beat the currently equipped item in that slot. */
    private static int shop(Player p, Game g, int floor) {
        if (!USE_MERCHANT) return 0;
        InventorySystem inv = p.getInventory();
        if (inv == null) return 0;
        int spent = 0;
        Equipment[] offers = g.rollMerchantOffers(floor);
        if (offers == null) return 0;
        List<Equipment> list = new ArrayList<>();
        for (Equipment e : offers) {
            if (e != null && e.getType() != null) list.add(e);
        }
        Collections.sort(list, (a, b) -> {
            try {
                return Double.compare(scoreOf(inv, b), scoreOf(inv, a));
            } catch (Exception ex) { return 0; }
        });
        for (Equipment offer : list) {
            try {
                Equipment cur = inv.getEquipped(offer.getType());
                double offerScore = scoreOf(inv, offer);
                if (cur != null && scoreOf(inv, cur) >= offerScore) continue;
                int price = g.merchantPrice(offer, floor);
                if (price <= 0 || p.getGoldCollected() < price) continue;
                int before = p.getGoldCollected();
                g.buyMerchantOffer(offer, price);
                spent += before - p.getGoldCollected();
            } catch (Exception ex) { /* keep shopping */ }
        }
        return spent;
    }

    /** Forges every equipped item to FORGE_TARGET, round-robin so all slots
     *  reach +1 before any reaches +2 (cost of upgrade n = 50 + 50*n). */
    private static int forgeUp(Player p, Game g) {
        if (!USE_FORGE) return 0;
        InventorySystem inv = p.getInventory();
        if (inv == null) return 0;
        int spent = 0;
        for (int round = 0; round < FORGE_TARGET; round++) {
            for (Equipment eq : inv.getEquippedItems()) {
                if (eq == null || eq.getUpgradeCount() >= FORGE_TARGET) continue;
                int cost = g.forgeCost(eq);
                if (cost <= 0 || p.getGoldCollected() < cost) continue;
                int before = p.getGoldCollected();
                g.upgradeEquipment(eq);
                spent += before - p.getGoldCollected();
            }
        }
        return spent;
    }

    @Test
    public void botRuns() throws Exception {
        int cleared = 0;
        List<Integer> deathFloors = new ArrayList<>();
        List<Double> deathFightFracs = new ArrayList<>();
        List<Integer> deathLevels = new ArrayList<>();
        int rewardErrors = 0;
        int totalSpent = 0;
        long start = System.currentTimeMillis();
        System.out.println("BOT start armorMult=" + PLAYER_ARMOR_MULT + " hpMult=" + ENEMY_HP_MULT + " atkMult=" + ENEMY_ATK_MULT + " runs=" + RUNS + " fightFraction=" + FIGHT_FRACTION
                + " restHeal=" + REST_HEAL_PCT
                + " expMult=" + EXP_MULTIPLIER
                + " lootQ=" + LOOT_QUALITY_SHIFT
                + " killHeal=" + KILL_HEAL_PCT
                + " merchant=" + USE_MERCHANT + " chests=" + USE_CHESTS + " forge=" + USE_FORGE + "(+" + FORGE_TARGET + "/item)"
                + " spend=" + SPEND_HP + "hp/" + SPEND_ATK + "atk/" + SPEND_DEF + "def"
                + " potionBelow=" + POTION_BELOW_PCT + "pct");
        System.out.println("BOT arm artMult=" + ART_MULT + " statMult=" + STAT_MULT);
        for (int run = 1; run <= RUNS; run++) {
            Game g = new Game();
            Player p = g.getPlayer();
            grantStartArtifact(p);
            DungeonManager dm = g.getDungeonManager();
            boolean alive = true;
            int deathFloor = 0;
            int deathFight = 0;
            int deathFightOf = 0;
            int deathStartHpPct = 0;
            String killer = "-";
            int kills = 0;
            int spentThisRun = 0;

            for (int floor = 1; floor <= 99 && alive; floor++) {
                if (floor > 1 && REST_HEAL_PCT > 0.0) {
                    int restHp = (int) Math.round(p.getMaxHealth() * REST_HEAL_PCT);
                    setField(p, "currentHealth",
                            Math.min(p.getMaxHealth(), p.getCurrentHealth() + restHp));
                }
                DungeonLevel level = dm.getOrCreateLevel(floor);
                int startHpPct = (int) Math.round(100.0 * p.getCurrentHealth() / p.getMaxHealth());
        { DungeonLevel __dl = DungeonLevel.builder(floor).build();
          System.out.println("FLOORSTAT floor=" + floor + " lvl=" + p.getLevel() + " hp=" + p.getCurrentHealth() + " max=" + p.getMaxHealth() + " atk=" + p.getAttack() + " def=" + p.getArmor() + " dodge=" + p.getDodgeChance() + " ls=" + p.getLifeStealChance() + " crit=" + p.getCriticalChance() + " eAtk=" + __dl.getScaledEnemyAttack() + " eHp=" + __dl.getScaledEnemyHP() + " eDef=" + __dl.getScaledEnemyDefense() + " cnt=" + __dl.getScaledEnemyCount()); }

                List<Spawn> spawns = new ArrayList<>();

                int count = level.getScaledEnemyCount();
                int toFight = Math.max(1, (int) Math.round(count * FIGHT_FRACTION));
                List<Enemy> all = new ArrayList<>();
                for (int i = 0; i < count; i++) all.add(makeRegular(g, level, floor));
                Collections.shuffle(all);
                for (int i = 0; i < Math.min(toFight, all.size()); i++) spawns.add(new Spawn(all.get(i), false));

                boolean milestone = Game.isMilestoneFloor(floor);

                if (EnemyType.titanEligible(floor, p.getLevel())) {
                    if (milestone) {
                        float esc = (Float) invokeDeclared(g, "titanEscalation");
                        Enemy e = (Enemy) invokeDeclared(g, "spawnScaledSpecial", level,
                                EnemyType.getRandomTitan(), esc, "MILESTONE TITAN");
                        if (e != null) spawns.add(new Spawn(e, true));
                    } else if (SecureRandomUtil.nextInt(100) < EnemyType.TITAN_SPAWN_CHANCE_PERCENT) {
                        Enemy e = (Enemy) invokeDeclared(g, "spawnScaledSpecial", level,
                                EnemyType.getRandomTitan(), 1f, "TITAN");
                        if (e != null) spawns.add(new Spawn(e, true));
                    }
                }
                if (EnemyType.unicornEligible(floor, p.getLevel())) {
                    if (milestone) {
                        Enemy e = (Enemy) invokeDeclared(g, "spawnScaledSpecial", level,
                                EnemyType.UNICORN, 1f, "MILESTONE UNICORN");
                        if (e != null) spawns.add(new Spawn(e, false));
                    } else if (SecureRandomUtil.nextInt(100) < EnemyType.UNICORN_SPAWN_CHANCE_PERCENT) {
                        Enemy e = (Enemy) invokeDeclared(g, "spawnScaledSpecial", level,
                                EnemyType.UNICORN, 1f, "UNICORN");
                        if (e != null) spawns.add(new Spawn(e, false));
                    }
                }

                int fightIdx = 0;
                for (Spawn s : spawns) {
                    fightIdx++;
                    applyStatBoost(p);
                    applyPlayerArmorScale(p);
                    applyEnemyScale(s.enemy);
                    int __hp0 = p.getCurrentHealth();
                    int __heal = 0, __dmg = 0, __pots = 0;
                    Battle b = new Battle(p, s.enemy, g.getDungeon());
                    int rounds = 0;
                    while (!b.isOver() && rounds < 2000) {
                        if (b.getState() == Battle.State.PLAYER_TURN) {
                            int hp = p.getCurrentHealth();
                            boolean hasPotion = p.getInventory() != null
                                    && p.getInventory().getHealthPotions() > 0;
                            if (hasPotion && hp * 100 < p.getMaxHealth() * POTION_BELOW_PCT) {
                                b.playerUsePotion(); __pots++;
                            } else {
                                b.playerAttack();
                            }
                            rounds++;
                            int dh = p.getCurrentHealth() - hp;
                            if (dh > 0) __heal += dh; else __dmg -= dh;
                        } else if (b.getState() == Battle.State.ENEMY_TURN) {
                            int hp = p.getCurrentHealth();
                            b.enemyTurn();
                            int dh = p.getCurrentHealth() - hp;
                            if (dh > 0) __heal += dh; else __dmg -= dh;
                        } else break;
                    }
                    System.out.println("FIGHTSTAT floor=" + floor + " fight=" + fightIdx + " of=" + spawns.size() + " name=" + s.enemy.getName().replace(" ", "_") + " eAtk=" + s.enemy.getAttack() + " eHp=" + s.enemy.getMaxHealth() + " eDef=" + s.enemy.getArmor() + " rounds=" + rounds + " hp0=" + __hp0 + " hp1=" + p.getCurrentHealth() + " ls=" + p.getLifeStealChance() + " heal=" + __heal + " dmgTaken=" + __dmg + " pots=" + __pots + " win=" + (b.getState() == Battle.State.VICTORY));
                    if (b.getState() == Battle.State.VICTORY) {
                        kills++;
                        double xpBefore = totalXp(p);
                        try {
                            b.getCombatSystem().awardRewards(p, floor);
                        } catch (Exception ex) {
                            rewardErrors++;
                        }
                        if (EXP_MULTIPLIER > 1.0) {
                            double xpGain = totalXp(p) - xpBefore;
                            if (xpGain > 0) p.addExperience((int) Math.round(xpGain * (EXP_MULTIPLIER - 1.0)));
                        }
                        p.processPendingLoot();
                        spendPoints(p);
                        if (s.titan) g.incrementTitanDefeats();
                        if (KILL_HEAL_PCT > 0.0) {
                            int killHeal = (int) Math.round(p.getMaxHealth() * KILL_HEAL_PCT);
                            setField(p, "currentHealth",
                                    Math.min(p.getMaxHealth(), p.getCurrentHealth() + killHeal));
                        }
                    } else {
                        alive = false;
                        deathFloor = floor;
                        deathFight = fightIdx;
                        deathFightOf = spawns.size();
                        deathStartHpPct = startHpPct;
                        killer = s.enemy.getName();
                        break;
                    }
                }

                if (alive) {
                    try {
                        openChests(p, floor);
                    } catch (Exception ex) { /* ignore */ }
                    spentThisRun += shop(p, g, floor);
                    spentThisRun += forgeUp(p, g);
                }
            }

            boolean runCleared = alive;
            if (runCleared) cleared++;
            totalSpent += spentThisRun;
            int lvl = p.getLevel();
            System.out.println("BOT " + run
                    + " floor=" + (runCleared ? 99 : deathFloor)
                    + (runCleared ? " CLEARED" : "")
                    + " lvl=" + lvl
                    + " HP=" + p.getCurrentHealth() + "/" + p.getMaxHealth()
                    + " ATK=" + p.getAttack()
                    + " DEF=" + getField(p, "armor")
                    + " DODGE=" + getField(p, "dodgeChance")
                    + " CRIT=" + getField(p, "criticalChance")
                    + " LS=" + getField(p, "lifeStealChance")
                    + " gold=" + p.getGoldCollected()
                    + " spent=" + spentThisRun
                    + " kills=" + kills
                    + " fight=" + deathFight + "/" + deathFightOf
                    + " startHP=" + deathStartHpPct + "pct" + " killer=" + killer
                    + " died=" + killer);
            if (!runCleared) {
                StringBuilder eqd = new StringBuilder();
                for (Equipment it : p.getInventory().getEquippedItems()) {
                    if (it == null) continue;
                    eqd.append(it.getType()).append("/").append(it.getRarity())
                       .append(":ls").append((int) it.getLifeStealChance())
                       .append(":up").append(it.getUpgradeCount())
                       .append(":sc").append((int) scoreOf(p.getInventory(), it)).append("  ");
                }
                System.out.println("BOT-GEAR " + run + " " + eqd);

                deathFloors.add(deathFloor);
                deathLevels.add(lvl);
                deathFightFracs.add(deathFightOf > 0 ? (double) deathFight / deathFightOf : 0.0);
            }
        }

        System.out.println("BOT-SUMMARY cleared=" + cleared + "/" + RUNS + " deaths=" + deathFloors.size());
        int[] hist = new int[100];
        for (int f : deathFloors) hist[f]++;
        StringBuilder sb = new StringBuilder();
        for (int f = 1; f <= 99; f++) if (hist[f] > 0) sb.append(f).append(":").append(hist[f]).append(" ");
        System.out.println("BOT-SUMMARY deathFloors " + (sb.length() == 0 ? "(none)" : sb.toString().trim()));
        Collections.sort(deathFloors);
        if (!deathFloors.isEmpty()) {
            System.out.println("BOT-SUMMARY deathFloor min=" + deathFloors.get(0)
                    + " median=" + deathFloors.get(deathFloors.size() / 2)
                    + " max=" + deathFloors.get(deathFloors.size() - 1));
        }
        double avgLvl = 0;
        for (int l : deathLevels) avgLvl += l;
        if (!deathLevels.isEmpty()) avgLvl /= deathLevels.size();
        System.out.println("BOT-SUMMARY avgLevelAtDeath=" + String.format("%.1f", avgLvl));
        System.out.println("BOT-SUMMARY goldSpentTotal=" + totalSpent
                + " avgPerRun=" + (totalSpent / Math.max(1, RUNS)));
        System.out.println("BOT-SUMMARY rewardErrors=" + rewardErrors);
        double sumFightFrac = 0;
        int firstThird = 0, lastThird = 0;
        for (double d : deathFightFracs) {
            sumFightFrac += d;
            if (d <= 1.0 / 3) firstThird++; else if (d > 2.0 / 3) lastThird++;
        }
        System.out.println("BOT-SUMMARY deathFightPos avg=" + (deathFightFracs.isEmpty() ? 0.0 : sumFightFrac / deathFightFracs.size())
                + " firstThird=" + firstThird + " lastThird=" + lastThird);
        System.out.println("BOT-SUMMARY elapsedMs=" + (System.currentTimeMillis() - start));
    }
}
