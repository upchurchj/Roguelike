package com.knightlight.game;

public enum ItemType {
    HELMET("Helmet", 0), CHESTPLATE("Chestplate", 1), LEGGINGS("Leggings", 2),
    BOOTS("Boots", 3), GLOVES("Gloves", 4), WEAPON("Weapon", 5), SHIELD("Shield", 6),
    AMULET("Amulet", 7), RING("Ring", 8), CLOAK("Cloak", 9), ARTIFACT("Artifact", 10);

    public static final int SLOT_HELM = 0;
    public static final int SLOT_CHEST = 1;
    public static final int SLOT_LEGS = 2;
    public static final int SLOT_BOOTS = 3;
    public static final int SLOT_GLOVES = 4;
    public static final int SLOT_WEAPON = 5;
    public static final int SLOT_SHIELD = 6;
    public static final int SLOT_AMULET = 7;
    public static final int SLOT_RING = 8;
    public static final int SLOT_CLOAK = 9;
    public static final int SLOT_ARTIFACT = 10;

    private final String displayName;
    private final int slotId;

    ItemType(String displayName, int slotId) {
        this.displayName = displayName;
        this.slotId = slotId;
    }

    public String getDisplayName() { return displayName; }
    public int getSlotId() { return slotId; }

    public static ItemType fromSlotId(int slotId) {
        for (ItemType type : values()) {
            if (type.getSlotId() == slotId) return type;
        }
        return null;
    }
}
