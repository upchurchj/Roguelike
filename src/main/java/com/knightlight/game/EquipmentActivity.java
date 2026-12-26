package com.knightlight.game;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.util.Log;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import java.util.HashMap;
import java.util.Map;
import androidx.core.content.IntentCompat;

public class EquipmentActivity extends Activity {
    private static final String TAG = "EquipmentActivity";
    private static final int INVENTORY_REQUEST_CODE = 100;

    private Player player;
    private InventorySystem inventorySystem;

    private View helmetSlot, chestplateSlot, leggingsSlot, bootsSlot, glovesSlot;
    private View weaponSlot, shieldSlot, amuletSlot, ringSlot, cloakSlot, artifactSlot;

    private TextView healthStat, attackStat, defenseStat, speedStat, critStat, dodgeStat;
    private TextView setBonusText;
    private TextView autoEquipToggle;

    // NEW: TextView references for item display in each slot
    private TextView helmetIcon, helmetName;
    private TextView chestIcon, chestName;
    private TextView legIcon, legName;
    private TextView bootIcon, bootName;
    private TextView gloveIcon, gloveName;
    private TextView weaponIcon, weaponName;
    private TextView shieldIcon, shieldName;
    private TextView amuletIcon, amuletName;
    private TextView ringIcon, ringName;
    private TextView cloakIcon, cloakName;
    private TextView artifactIcon, artifactName;

    private static Map<Integer, ItemType> SLOT_ID_TO_ITEM_TYPE_MAP;
    private static Map<Integer, String> STAT_ID_TO_TITLE_MAP;

    static {
        SLOT_ID_TO_ITEM_TYPE_MAP = new HashMap<>();
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_helmet, ItemType.HELMET);
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_chestplate, ItemType.CHESTPLATE);
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_leggings, ItemType.LEGGINGS);
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_boots, ItemType.BOOTS);
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_gloves, ItemType.GLOVES);
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_weapon, ItemType.WEAPON);
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_shield, ItemType.SHIELD);
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_amulet, ItemType.AMULET);
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_ring, ItemType.RING);
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_cloak, ItemType.CLOAK);
        SLOT_ID_TO_ITEM_TYPE_MAP.put(R.id.slot_artifact, ItemType.ARTIFACT);

        STAT_ID_TO_TITLE_MAP = new HashMap<>();
        STAT_ID_TO_TITLE_MAP.put(R.id.stat_health, "Health Points");
        STAT_ID_TO_TITLE_MAP.put(R.id.stat_attack, "Attack Power");
        STAT_ID_TO_TITLE_MAP.put(R.id.stat_defense, "Defense");
        STAT_ID_TO_TITLE_MAP.put(R.id.stat_crit, "Critical Chance");
        STAT_ID_TO_TITLE_MAP.put(R.id.stat_dodge, "Dodge Chance");
        STAT_ID_TO_TITLE_MAP.put(R.id.stat_speed, "Speed");
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (MainActivity.getInstance() == null || MainActivity.getInstance().getGame() == null) {
            Log.e(TAG, "MainActivity/Game not available yet");
            Toast.makeText(this, "Game not ready. Please restart game.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            setContentView(R.layout.activity_equipment);
        } catch (Exception e) {
            Log.e(TAG, "Failed to load layout: " + e.getMessage());
            Toast.makeText(this, "UI Error: Cannot load equipment screen", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        applyWindowInsets();

        // FIX: prefer the LIVE player. Intent extras parcel a deserialized COPY,
        // so equip/unequip mutations here would be lost on return to MainActivity.
        try {
            if (MainActivity.getInstance() != null && MainActivity.getInstance().getGame() != null) {
                player = MainActivity.getInstance().getGame().getPlayer();
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to get live player from MainActivity: " + e.getMessage());
        }

        if (player == null) {
            Log.w(TAG, "Live player unavailable - falling back to Intent copy");
            player = IntentCompat.getSerializableExtra(getIntent(), "player", Player.class);
        }

        if (player == null) {
            Log.e(TAG, "CRITICAL: No player data found after all attempts!");
            Toast.makeText(this, "Critical Error: No player data.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            inventorySystem = player.getInventory();
            if (inventorySystem == null) {
                Log.w(TAG, "WARNING: player.getInventory() returned null, creating new instance");
                inventorySystem = new InventorySystem();
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize inventory: " + e.getMessage());
            inventorySystem = new InventorySystem();
        }

        helmetSlot = findViewById(R.id.slot_helmet);
        chestplateSlot = findViewById(R.id.slot_chestplate);
        leggingsSlot = findViewById(R.id.slot_leggings);
        bootsSlot = findViewById(R.id.slot_boots);
        glovesSlot = findViewById(R.id.slot_gloves);
        weaponSlot = findViewById(R.id.slot_weapon);
        shieldSlot = findViewById(R.id.slot_shield);
        amuletSlot = findViewById(R.id.slot_amulet);
        ringSlot = findViewById(R.id.slot_ring);
        cloakSlot = findViewById(R.id.slot_cloak);
        artifactSlot = findViewById(R.id.slot_artifact);

// Initialize slot icon/name TextViews
        helmetIcon = findViewById(R.id.slot_helmet_icon);
        helmetName = findViewById(R.id.slot_helmet_name);
        chestIcon = findViewById(R.id.slot_chestplate_icon);
        chestName = findViewById(R.id.slot_chestplate_name);
        legIcon = findViewById(R.id.slot_leggings_icon);
        legName = findViewById(R.id.slot_leggings_name);
        bootIcon = findViewById(R.id.slot_boots_icon);
        bootName = findViewById(R.id.slot_boots_name);
        gloveIcon = findViewById(R.id.slot_gloves_icon);
        gloveName = findViewById(R.id.slot_gloves_name);
        weaponIcon = findViewById(R.id.slot_weapon_icon);
        weaponName = findViewById(R.id.slot_weapon_name);
        shieldIcon = findViewById(R.id.slot_shield_icon);
        shieldName = findViewById(R.id.slot_shield_name);
        amuletIcon = findViewById(R.id.slot_amulet_icon);
        amuletName = findViewById(R.id.slot_amulet_name);
        ringIcon = findViewById(R.id.slot_ring_icon);
        ringName = findViewById(R.id.slot_ring_name);
        cloakIcon = findViewById(R.id.slot_cloak_icon);
        cloakName = findViewById(R.id.slot_cloak_name);
        artifactIcon = findViewById(R.id.slot_artifact_icon);
        artifactName = findViewById(R.id.slot_artifact_name);

        healthStat = findViewById(R.id.stat_health);
        attackStat = findViewById(R.id.stat_attack);
        defenseStat = findViewById(R.id.stat_defense);
        speedStat = findViewById(R.id.stat_speed);
        critStat = findViewById(R.id.stat_crit);
        dodgeStat = findViewById(R.id.stat_dodge);
        setBonusText = findViewById(R.id.set_bonus_text);

        setupClickListeners();
        updateDisplay();
        setupAutoEquipToggle();
        setupMetaCounter();

        // HUD slot tap: open the inventory filtered to the tapped slot.
        ItemType hudTarget = GameView.consumePendingInventoryTarget();
        if (hudTarget != null) {
            onEquipmentSlotClicked(null, hudTarget);
        }

        View btnBack = findViewById(R.id.btn_back);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
            View btnMetaShop = findViewById(R.id.btn_meta_shop);
            if (btnMetaShop != null) {
                btnMetaShop.setOnClickListener(v -> MetaShopDialog.show(this, 0, null));
            }
        }

        Log.d(TAG, "EquipmentActivity ready - Player Lvl " + player.getLevel() +
              " | Backpack: " + inventorySystem.getItemCount() +
              " | Equipped: " + inventorySystem.getEquippedItems().size());
    }

    // FIX: Add onResume to refresh stats when returning from inventory
    @Override
    protected void onResume() {
        super.onResume();
        if (player != null && inventorySystem != null) {
            player.recalculateStatsFromEquipment();
            updateDisplay();
            Log.d(TAG, "onResume: Stats recalculated, display updated");
        }
    }

    private void setupClickListeners() {
        setupSlotListener(helmetSlot, ItemType.HELMET);
        setupSlotListener(chestplateSlot, ItemType.CHESTPLATE);
        setupSlotListener(leggingsSlot, ItemType.LEGGINGS);
        setupSlotListener(bootsSlot, ItemType.BOOTS);
        setupSlotListener(glovesSlot, ItemType.GLOVES);
        setupSlotListener(weaponSlot, ItemType.WEAPON);
        setupSlotListener(shieldSlot, ItemType.SHIELD);
        setupSlotListener(amuletSlot, ItemType.AMULET);
        setupSlotListener(ringSlot, ItemType.RING);
        setupSlotListener(cloakSlot, ItemType.CLOAK);
        setupSlotListener(artifactSlot, ItemType.ARTIFACT);


        if (healthStat != null) healthStat.setOnClickListener(v -> showStatDetails(v.getId()));
        if (attackStat != null) attackStat.setOnClickListener(v -> showStatDetails(v.getId()));
        if (defenseStat != null) defenseStat.setOnClickListener(v -> showStatDetails(v.getId()));
        if (speedStat != null) speedStat.setOnClickListener(v -> showStatDetails(v.getId()));
        if (critStat != null) critStat.setOnClickListener(v -> showStatDetails(v.getId()));
        if (dodgeStat != null) dodgeStat.setOnClickListener(v -> showStatDetails(v.getId()));
    }

    private void setupSlotListener(View slot, ItemType type) {
        if (slot == null || type == null) return;
        slot.setOnClickListener(v -> onEquipmentSlotClicked(slot, type));
        slot.setOnLongClickListener(v -> {
            showUnequipConfirmation(type);
            return true;
        });
    }

    private void onEquipmentSlotClicked(View slot, ItemType type) {
        if (player == null || inventorySystem == null) return;
        Intent intent = new Intent(this, InventoryActivity.class);
        intent.putExtra("player", player);
        intent.putExtra("target_type", type.name());
        startActivityForResult(intent, INVENTORY_REQUEST_CODE);
    }

    private void showUnequipConfirmation(ItemType type) {
        if (player == null || inventorySystem == null || !inventorySystem.hasEquipped(type)) {
            return;
        }

        Equipment equipped = inventorySystem.getEquipped(type);
        new AlertDialog.Builder(this)
            .setTitle("Unequip " + type.getDisplayName())
            .setMessage("Unequip " + (equipped != null ? equipped.getName() : "") + "?")
            .setPositiveButton("Unequip", (d, w) -> unequipItem(type))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void unequipItem(ItemType type) {
        if (inventorySystem.unequip(type)) {
            Log.d(TAG, "Unequipped " + type.getDisplayName());
            Toast.makeText(this, "Unequipped " + type.getDisplayName(), Toast.LENGTH_SHORT).show();
            player.recalculateStatsFromEquipment();
            updateDisplay();
            invalidateMainActivity();
        }
    }

    private void showStatDetails(int statId) {
        StringBuilder details = new StringBuilder();
        try {
            if (statId == R.id.stat_health) {
                details.append("Base HP: ").append(player.getMaxHealth() - calculateTotalHealthBonus()).append("\n");
                details.append("Gear Bonus: +").append(calculateTotalHealthBonus()).append("\n");
                details.append("Total: ").append(calculateTotalHealth());
            } else if (statId == R.id.stat_attack) {
                details.append("Base ATK: ").append(player.getAttack() - calculateTotalAttackBonus()).append("\n");
                details.append("Gear Bonus: +").append(calculateTotalAttackBonus()).append("\n");
                details.append("Total: ").append(calculateTotalAttack());
            } else if (statId == R.id.stat_defense) {
                details.append("Base DEF: ").append(player.getArmor() - calculateTotalDefenseBonus()).append("\n");
                details.append("Gear Bonus: +").append(calculateTotalDefenseBonus()).append("\n");
                details.append("Total: ").append(calculateTotalDefense());
            } else if (statId == R.id.stat_crit) {
                details.append("Base CRIT: 15%\n");
                details.append("Gear Bonus: +").append(calculateTotalCritBonus()).append("%\n");
                details.append("Total: ").append((int)(calculateTotalCrit() * 100)).append("%");
            } else if (statId == R.id.stat_dodge) {
                details.append("Base DODGE: ").append(player.getDodgeChance() - calculateTotalDodgeBonus()).append("%\n");
                details.append("Gear Bonus: +").append(calculateTotalDodgeBonus()).append("%\n");
                details.append("Total: ").append((int)(calculateTotalDodge() * 100)).append("%");
            } else if (statId == R.id.stat_speed) {
                details.append("SPD: ").append(player.getDodgeChance()).append("\n");
                details.append("Speed is derived from Dodge — same value as Dodge.");
            }
            if (details.length() == 0) {
                details.append("No details available for this stat.");
            }
            new AlertDialog.Builder(this)
                .setTitle(getStatTitle(statId))
                .setMessage(details.toString())
                .setPositiveButton("OK", null)
                .show();
        } catch (Exception e) {
            Log.e(TAG, "Error showing stat details: " + e.getMessage());
            Toast.makeText(this, "Error loading stats", Toast.LENGTH_SHORT).show();
        }
    }

    private String getStatTitle(int statId) {
        String title = STAT_ID_TO_TITLE_MAP.get(statId);
        return title != null ? title : "Stats";
    }

    private void updateDisplay() {
        if (player == null || inventorySystem == null) return;

        updateSlotVisual(helmetSlot, helmetIcon, helmetName, inventorySystem.getEquipped(ItemType.HELMET), ItemType.HELMET);
        updateSlotVisual(chestplateSlot, chestIcon, chestName, inventorySystem.getEquipped(ItemType.CHESTPLATE), ItemType.CHESTPLATE);
        updateSlotVisual(leggingsSlot, legIcon, legName, inventorySystem.getEquipped(ItemType.LEGGINGS), ItemType.LEGGINGS);
        updateSlotVisual(bootsSlot, bootIcon, bootName, inventorySystem.getEquipped(ItemType.BOOTS), ItemType.BOOTS);
        updateSlotVisual(glovesSlot, gloveIcon, gloveName, inventorySystem.getEquipped(ItemType.GLOVES), ItemType.GLOVES);
        updateSlotVisual(weaponSlot, weaponIcon, weaponName, inventorySystem.getEquipped(ItemType.WEAPON), ItemType.WEAPON);
        updateSlotVisual(shieldSlot, shieldIcon, shieldName, inventorySystem.getEquipped(ItemType.SHIELD), ItemType.SHIELD);
        updateSlotVisual(amuletSlot, amuletIcon, amuletName, inventorySystem.getEquipped(ItemType.AMULET), ItemType.AMULET);
        updateSlotVisual(ringSlot, ringIcon, ringName, inventorySystem.getEquipped(ItemType.RING), ItemType.RING);
        updateSlotVisual(cloakSlot, cloakIcon, cloakName, inventorySystem.getEquipped(ItemType.CLOAK), ItemType.CLOAK);
        updateSlotVisual(artifactSlot, artifactIcon, artifactName, inventorySystem.getEquipped(ItemType.ARTIFACT), ItemType.ARTIFACT);

        if (healthStat != null) { healthStat.setText("\u2764\uFE0F " + player.getMaxHealth()); styleStat(healthStat); }
        if (attackStat != null) { attackStat.setText("\u2694\uFE0F " + player.getAttack()); styleStat(attackStat); }
        if (defenseStat != null) { defenseStat.setText("\uD83D\uDEE1\uFE0F " + player.getArmor()); styleStat(defenseStat); }
        if (speedStat != null) { speedStat.setText("\u26A1 " + player.getDodgeChance()); styleStat(speedStat); }
        if (critStat != null) { critStat.setText("\u2B50 " + player.getCriticalChance() + "%"); styleStat(critStat); }
        if (dodgeStat != null) { dodgeStat.setText("\uD83D\uDCA8 " + player.getDodgeChance() + "%"); styleStat(dodgeStat); }

        Equipment.SetBonus[] bonuses = inventorySystem.getActiveSetBonuses();
        if (bonuses.length > 0) {
            StringBuilder sb = new StringBuilder("\uD83D\uDD25 Active Set Bonuses:\n");
            for (Equipment.SetBonus b : bonuses) {
                sb.append(b.getDescription()).append("\n");
            }
            setBonusText.setText(sb.toString());
            setBonusText.setVisibility(View.VISIBLE);
        } else {
            setBonusText.setText("");
            setBonusText.setVisibility(View.GONE);
        }

        refreshMetaCounter();
        Log.d(TAG, "Updated stats: HP=" + player.getMaxHealth() +
              " ATK=" + player.getAttack() + " DEF=" + player.getArmor());
    }

    // Slot visuals: dark rounded panel, rarity as border + name colour.
    private void updateSlotVisual(View slotView, TextView iconView, TextView nameView,
                                  Equipment equipment, ItemType type) {
        if (slotView == null) return;
        try {
            slotView.setAlpha(1.0f);
            if (equipment == null) {
                slotView.setBackground(makeSlotBg(0xFF14141E, 0xFF2E2E4A, 1));
                slotView.setTag(null);
                if (iconView != null) {
                    iconView.setText("");
                    iconView.setTextColor(0xFF8A8AB0);
                }
                if (nameView != null) {
                    nameView.setText(type != null ? type.getDisplayName() : "");
                    nameView.setTextColor(0xFF8A8AB0);
                    nameView.setVisibility(View.VISIBLE);
                }
                return;
            }
            int rarityColor = getRarityColor(equipment.getRarity());
            slotView.setBackground(makeSlotBg(0xFF1A1A28, rarityColor, 2));
            slotView.setTag(equipment.getName());
            if (iconView != null) {
                iconView.setText(getSlotIcon(equipment.getType()));
                iconView.setTextColor(0xFFFFFFFF);
            }
            if (nameView != null) {
                String displayName = equipment.getName();
                if (displayName == null) displayName = "";
                int forgeLv = equipment.getUpgradeCount();
                String prefix = forgeLv > 0 ? "\u2692" + forgeLv + " " : "";
                int room = 14 - prefix.length();
                if (displayName.length() > room) {
                    displayName = displayName.substring(0, Math.max(1, room - 2)) + "..";
                }
                nameView.setText(prefix + displayName);
                nameView.setTextColor(rarityColor);
                nameView.setVisibility(View.VISIBLE);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error updating slot visual: " + e.getMessage());
        }
    }

    // FIX: Helper method to get slot icons
    private String getSlotIcon(ItemType type) {
        switch (type) {
            case WEAPON: return "⚔️";
            case HELMET: return "🪖";
            case CHESTPLATE: return "🥋";
            case LEGGINGS: return "👖";
            case BOOTS: return "👢";
            case SHIELD: return "🛡️";
            case GLOVES: return "🧤";
            case AMULET: return "📿";
            case RING: return "💍";
            case CLOAK: return "🧥";
            case ARTIFACT: return "✨";
            default: return "❓";
        }
    }

    private int getRarityColor(Rarity rarity) {
        if (rarity == null) return 0xFF9A9AB8;
        switch (rarity) {
            case MYTHIC: return 0xFFFFE066;
            case UNOBTAINIUM: return 0xFFE8E8FF;
            case SET: return 0xFFFF5FA2;
            case LEGENDARY: return 0xFFFFB347;
            case EPIC: return 0xFFB57BFF;
            case RARE: return 0xFF4FA3FF;
            case UNCOMMON: return 0xFF7BD88F;
            case COMMON: default: return 0xFF9A9AB8;
        }
    }

    private int calculateTotalHealth() {
        return player != null ? player.getMaxHealth() : 100;
    }
    private int calculateTotalHealthBonus() {
        int bonus = 0;
        if (inventorySystem != null) {
            for (Equipment eq : inventorySystem.getEquippedItems()) {
                if (eq != null) bonus += eq.getHealthBonus();
            }
        }
        return bonus;
    }
    private int calculateTotalAttack() {
        return player != null ? player.getAttack() : 15;
    }
    private int calculateTotalAttackBonus() {
        int bonus = 0;
        if (inventorySystem != null) {
            for (Equipment eq : inventorySystem.getEquippedItems()) {
                if (eq != null) bonus += eq.getAttackBonus();
            }
        }
        return bonus;
    }
    private int calculateTotalDefense() {
        return player != null ? player.getArmor() : 0;
    }
    private int calculateTotalDefenseBonus() {
        int bonus = 0;
        if (inventorySystem != null) {
            for (Equipment eq : inventorySystem.getEquippedItems()) {
                if (eq != null) bonus += eq.getDefenseBonus();
            }
        }
        return bonus;
    }
    private float calculateTotalCrit() {
        float base = 0.15f;
        if (inventorySystem != null) {
            for (Equipment eq : inventorySystem.getEquippedItems()) {
                if (eq != null) base += eq.getCritChance() / 100f;
            }
        }
        return Math.min(1.0f, base);
    }
    private int calculateTotalCritBonus() {
        int bonus = 0;
        if (inventorySystem != null) {
            for (Equipment eq : inventorySystem.getEquippedItems()) {
                if (eq != null) bonus += eq.getCritChance();
            }
        }
        return bonus;
    }
    private float calculateTotalDodge() {
        float base = (player != null) ? player.getDodgeChance() / 100f : 0f;
        if (inventorySystem != null) {
            for (Equipment eq : inventorySystem.getEquippedItems()) {
                if (eq != null) base += eq.getDodgeChance() / 100f;
            }
        }
        return Math.min(1.0f, base);
    }
    private int calculateTotalDodgeBonus() {
        int bonus = 0;
        if (inventorySystem != null) {
            for (Equipment eq : inventorySystem.getEquippedItems()) {
                if (eq != null) bonus += eq.getDodgeChance();
            }
        }
        return bonus;
    }

    /** Adds an "Auto-equip best: ON/OFF" row at the top of the equipment screen.
     *  Built in code so activity_equipment.xml needs no edit. */
    private void setupAutoEquipToggle() {
        View root = findViewById(R.id.equipmentRoot);
        if (!(root instanceof ViewGroup) || ((ViewGroup) root).getChildCount() == 0) return;
        View first = ((ViewGroup) root).getChildAt(0);
        if (!(first instanceof ViewGroup)) return;
        ViewGroup container = (ViewGroup) first;

        autoEquipToggle = new TextView(this);
        autoEquipToggle.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        autoEquipToggle.setGravity(Gravity.CENTER);
        autoEquipToggle.setTextSize(15f);
        autoEquipToggle.setTypeface(null, android.graphics.Typeface.BOLD);
        autoEquipToggle.setTextColor(0xFFE8E8FF);
        autoEquipToggle.setBackground(getResources().getDrawable(R.drawable.panel, getTheme()));
        autoEquipToggle.setClickable(true);
        autoEquipToggle.setOnClickListener(v -> {
            boolean next = Settings.toggleAutoEquipBest(this);
            refreshAutoEquipToggle();
            Toast.makeText(this, next
                    ? "Auto-equip best: ON (drops only swap in if better)"
                    : "Auto-equip best: OFF (new gear goes to the backpack)",
                    Toast.LENGTH_SHORT).show();
            Log.d(TAG, "Auto-equip best -> " + next);
        });
        container.addView(autoEquipToggle, 0);
        refreshAutoEquipToggle();
    }

    private TextView metaCounter;

    private void setupMetaCounter() {
        View root = findViewById(R.id.equipmentRoot);
        if (!(root instanceof ViewGroup) || ((ViewGroup) root).getChildCount() == 0) return;
        View first = ((ViewGroup) root).getChildAt(0);
        if (!(first instanceof ViewGroup)) return;
        ViewGroup container = (ViewGroup) first;
        metaCounter = new TextView(this);
        metaCounter.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
        metaCounter.setGravity(Gravity.CENTER);
        metaCounter.setTextSize(14f);
        metaCounter.setTypeface(null, android.graphics.Typeface.BOLD);
        metaCounter.setTextColor(0xFFFFD166);
        metaCounter.setBackground(getResources().getDrawable(R.drawable.panel, getTheme()));
        container.addView(metaCounter, 0);
        refreshMetaCounter();
    }

    private void refreshMetaCounter() {
        if (metaCounter == null || player == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("\uD83D\uDD11 Prism Keys: ").append(MetaProgression.getPrismKeyCount());
        sb.append("   \uD83D\uDFE3 Shards: ").append(MetaProgression.getPrismShardCount()).append("/3");
        if (inventorySystem != null) {
            StringBuilder eq = new StringBuilder();
            for (Equipment e : inventorySystem.getEquippedItems()) {
                if (e != null && e.isArtifact()) {
                    if (eq.length() > 0) eq.append(", ");
                    eq.append(e.getName());
                }
            }
            if (eq.length() > 0) sb.append("\n\u2728 Equipped: ").append(eq);
        }
        metaCounter.setText(sb.toString());
    }

    private void refreshAutoEquipToggle() {
        if (autoEquipToggle == null) return;
        autoEquipToggle.setText("Auto-equip best: "
                + (Settings.isAutoEquipBest(this) ? "ON" : "OFF"));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable makeSlotBg(int fill, int strokeColor, int strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(6));
        g.setColor(fill);
        g.setStroke(dp(strokeDp), strokeColor);
        return g;
    }

    private void styleStat(TextView tv) {
        if (tv == null) return;
        tv.setTextColor(0xFFE8E8FF);
        tv.setTextSize(16f);
        tv.setGravity(Gravity.CENTER);
    }

    private void applyWindowInsets() {
        final View root = findViewById(R.id.equipmentRoot);
        if (root == null) return;
        final int basePad = Math.round(8 * getResources().getDisplayMetrics().density);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(basePad + bars.left, basePad + bars.top,
                    basePad + bars.right, basePad + bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    private void invalidateMainActivity() {
        if (MainActivity.getInstance() != null && MainActivity.getInstance().getGameView() != null) {
            MainActivity.getInstance().getGameView().invalidate();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == INVENTORY_REQUEST_CODE) {
            if (player != null) {
                // CRITICAL: Process pending loot BEFORE recalculating stats
                player.processPendingLoot();
                player.recalculateStatsFromEquipment();
                inventorySystem = player.getInventory();
                updateDisplay();
                invalidateMainActivity();
                Log.d(TAG, "Inventory changed - pending loot processed, stats recalculated");
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null && inventorySystem != null) {
            player.recalculateStatsFromEquipment();
        }
    }
}
