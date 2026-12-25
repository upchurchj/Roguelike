package com.knightlight.game;

import org.junit.Test;
import static org.junit.Assert.*;

public class ArtifactStackTest {
    @Test
    public void threePiecesSumToFullBlock() {
        Equipment a = Equipment.generateArtifact(1);
        Equipment b = Equipment.generateArtifact(2);
        Equipment c = Equipment.generateArtifact(3);
        assertEquals(100, a.getAttackBonus() + b.getAttackBonus() + c.getAttackBonus());
        assertEquals(100, a.getDefenseBonus() + b.getDefenseBonus() + c.getDefenseBonus());
        assertEquals(500, a.getHealthBonus() + b.getHealthBonus() + c.getHealthBonus());
        assertEquals(50f, a.getCritChance() + b.getCritChance() + c.getCritChance(), 0.001f);
        assertEquals(30f, a.getDodgeChance() + b.getDodgeChance() + c.getDodgeChance(), 0.001f);
    }

    @Test
    public void allThreeEquipTogetherAndStack() {
        Player p = new Player(0, 0);
        InventorySystem inv = p.getInventory();
        int baseAtk = p.getAttack();
        for (int i = 1; i <= 3; i++) {
            assertTrue(inv.addEquipmentWithAutoEquip(Equipment.generateArtifact(i)));
        }
        assertEquals(3, inv.getEquippedItems().size());
        p.recalculateStatsFromEquipment();
        assertEquals(baseAtk + 100, p.getAttack());
    }
}
