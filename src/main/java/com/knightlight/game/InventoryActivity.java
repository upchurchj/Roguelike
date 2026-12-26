package com.knightlight.game;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.List;
import androidx.core.content.IntentCompat;

public class InventoryActivity extends Activity {
    private static final String TAG = "InventoryActivity";

    private Player player;
    private InventorySystem inventory;
    private ListView inventoryListView;
    private TextView emptyMessage;
    private TextView selectedItemInfo;
    private InventoryAdapter adapter;
    private int selectedPosition = -1;

    /** Rows currently shown: equipped item for the target slot (if any), then matching backpack items. */
    private final List<Equipment> shownItems = new ArrayList<>();
    private final List<String> shownLabels = new ArrayList<>();
    private int equippedRowIndex = -1;

    private String targetType = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_inventory);
        applyWindowInsets();

        // Intent extras are parceled, so the "player" extra is a DESERIALIZED COPY.
        // Prefer the live player object from the running game so equip/unequip sticks.
        if (MainActivity.getInstance() != null && MainActivity.getInstance().getGame() != null) {
            player = MainActivity.getInstance().getGame().getPlayer();
        }
        if (player == null) {
            player = IntentCompat.getSerializableExtra(getIntent(), "player", Player.class);
        }
        if (player == null) {
            Log.e(TAG, "Player is null - cannot proceed");
            Toast.makeText(this, "Player data unavailable", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        inventory = player.getInventory();
        if (inventory == null) {
            Log.e(TAG, "InventorySystem null - creating fallback");
            inventory = new InventorySystem();
            player.setInventory(inventory);
        }

        try {
            inventoryListView = findViewById(R.id.inventory_list_view);
            emptyMessage = findViewById(R.id.empty_message);
            selectedItemInfo = findViewById(R.id.selected_item_info);
        } catch (Exception e) {
            Log.e(TAG, "Failed to find views: " + e.getMessage(), e);
            Toast.makeText(this, "UI error", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        if (inventoryListView == null) {
            Log.e(TAG, "inventoryListView is null");
            finish();
            return;
        }

        targetType = getIntent().getStringExtra("target_type");

        adapter = new InventoryAdapter();
        inventoryListView.setAdapter(adapter);
        inventoryListView.setChoiceMode(ListView.CHOICE_MODE_SINGLE);

        refreshList();

        inventoryListView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= shownItems.size()) return;
            selectedPosition = position;
            if (adapter != null) adapter.notifyDataSetChanged();
            Equipment selected = shownItems.get(position);
            if (selectedItemInfo != null) {
                selectedItemInfo.setVisibility(View.VISIBLE);
                String details = formatEquipmentDetails(selected);
                if (position == equippedRowIndex) {
                    details += "\n\n(Equipped — long-press to unequip)";
                }
                selectedItemInfo.setText(details);
            }
        });

        inventoryListView.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= shownItems.size()) return false;
            Equipment selected = shownItems.get(position);
            if (position == equippedRowIndex) {
                showUnequipDialog(selected);
            } else {
                showEquipDialog(position, selected);
            }
            return true;
        });

        View closeButton = findViewById(R.id.close_button);
        if (closeButton != null) {
            closeButton.setOnClickListener(v -> finish());
        }

        Button btnEquip = findViewById(R.id.btn_equip);
        Button btnUnequip = findViewById(R.id.btn_unequip);

        if (btnEquip != null) {
            btnEquip.setOnClickListener(v -> {
                int pos = selectedPosition;
                if (pos < 0 || pos >= shownItems.size()) {
                    Toast.makeText(this, "Select an item from the list first",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if (pos == equippedRowIndex) {
                    Toast.makeText(this, "Already equipped — long-press to unequip",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                equipItem(pos, shownItems.get(pos));
            });
        }

        if (btnUnequip != null) {
            btnUnequip.setOnClickListener(v -> {
                ItemType type = resolveSlotType();
                if (type == null) {
                    Toast.makeText(this, "Select equipment slot first",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if (!inventory.hasEquipped(type)) {
                    Toast.makeText(this, "Nothing equipped in " + type.getDisplayName() + " slot",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                Equipment equipped = inventory.getEquipped(type);
                if (inventory.unequip(type)) {
                    Toast.makeText(this, "Unequipped "
                            + (equipped != null ? equipped.getName() : type.getDisplayName()),
                            Toast.LENGTH_SHORT).show();
                    player.recalculateStatsFromEquipment();
                    refreshList();
                    invalidateMainActivity();
                }
            });
        }

        Log.d(TAG, "InventoryActivity opened. target=" + targetType
                + " shown=" + shownItems.size());
    }

    private void applyWindowInsets() {
        final View root = findViewById(R.id.inventoryRoot);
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

    private ItemType resolveSlotType() {
        if (targetType == null) return null;
        try {
            return ItemType.valueOf(targetType);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Rebuilds shownItems/shownLabels: equipped item for the slot first, then matching backpack items. */
    private void refreshList() {
        shownItems.clear();
        shownLabels.clear();
        equippedRowIndex = -1;
        selectedPosition = -1;

        ItemType filter = resolveSlotType();

        Equipment equipped = null;
        if (filter != null && inventory.hasEquipped(filter)) {
            equipped = inventory.getEquipped(filter);
        }
        if (equipped != null) {
            shownItems.add(equipped);
            shownLabels.add("★ " + formatEquipmentName(equipped) + "  (equipped)");
            equippedRowIndex = 0;
        }

        List<Equipment> backpack = inventory.getInventory();
        if (backpack != null) {
            List<Equipment> pool = new ArrayList<>();
            for (Equipment eq : backpack) {
                if (eq == null) continue;
                if (filter != null && eq.getType() != filter) continue;
                if (equipped != null && eq.getUniqueId() != null
                        && eq.getUniqueId().equals(equipped.getUniqueId())) continue;
                pool.add(eq);
            }
            // Best first: highest rarity tier, then highest effective score.
            java.util.Collections.sort(pool, (a, b) -> {
                int ra = a.getRarity() != null ? a.getRarity().getTier() : 0;
                int rb = b.getRarity() != null ? b.getRarity().getTier() : 0;
                if (ra != rb) return Integer.compare(rb, ra);
                return Double.compare(InventorySystem.itemScore(b), InventorySystem.itemScore(a));
            });
            for (Equipment eq : pool) {
                shownItems.add(eq);
                shownLabels.add(formatEquipmentName(eq));
            }
        }

        if (adapter != null) adapter.notifyDataSetChanged();

        if (emptyMessage != null) {
            if (shownItems.isEmpty()) {
                emptyMessage.setText(filter != null
                        ? "No " + filter.getDisplayName() + " in backpack"
                        : "No items in backpack");
                emptyMessage.setVisibility(View.VISIBLE);
            } else {
                emptyMessage.setVisibility(View.GONE);
            }
        }

        if (selectedItemInfo != null) {
            selectedItemInfo.setText("");
            selectedItemInfo.setVisibility(View.GONE);
        }
    }

    private String formatEquipmentName(Equipment eq) {
        if (eq == null) return "Unknown Item";
        String name = eq.getName();
        String suffix = (eq.getRarity() != null) ? " [" + eq.getRarity() + "]" : "";
        return name + suffix;
    }

    private String formatEquipmentDetails(Equipment eq) {
        if (eq == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(eq.getName()).append("\n");
        sb.append("(").append(eq.getType().getDisplayName()).append(")");
        sb.append("\n").append(eq.getRarity() != null ? eq.getRarity().name() : "Common");
        if (eq.getAttackBonus() > 0) sb.append("\n⚔️ Attack: +").append(eq.getAttackBonus());
        if (eq.getDefenseBonus() > 0) sb.append("\n🛡️ Defense: +").append(eq.getDefenseBonus());
        if (eq.getHpBonus() > 0) sb.append("\n❤️ Health: +").append(eq.getHpBonus());
        if (eq.getDodgeChance() > 0) sb.append("\n💨 Dodge: +").append((int) eq.getDodgeChance()).append("%");
        if (eq.getCritChance() > 0) sb.append("\n⭐ Crit: +").append((int) eq.getCritChance()).append("%");
        if (eq.getLifeStealChance() > 0) sb.append("\n\uD83E\uDE78 Life Steal: +").append((int) eq.getLifeStealChance()).append("%");
        if (eq.getRarityDropBonus() > 0) sb.append("\n\uD83C\uDF1F Rarity Drop: +").append((int) eq.getRarityDropBonus()).append("%");
        if (eq.getAttackBonus() <= 0 && eq.getDefenseBonus() <= 0 && eq.getHpBonus() <= 0
                && eq.getDodgeChance() <= 0 && eq.getCritChance() <= 0
                && eq.getLifeStealChance() <= 0 && eq.getRarityDropBonus() <= 0) {
            sb.append("\n(no stat bonuses)");
        }
        return sb.toString();
    }

    private void showUnequipDialog(Equipment equipped) {
        new android.app.AlertDialog.Builder(this)
                .setTitle("Unequip " + equipped.getName() + "?")
                .setMessage("It will be returned to your backpack.")
                .setPositiveButton("Unequip", (d, w) -> {
                    ItemType type = equipped.getType();
                    if (inventory.unequip(type)) {
                        Toast.makeText(this, "Unequipped " + equipped.getName(),
                                Toast.LENGTH_SHORT).show();
                        player.recalculateStatsFromEquipment();
                        refreshList();
                        invalidateMainActivity();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showEquipDialog(final int position, Equipment equipment) {
        if (equipment == null) return;
        String[] options;
        if (inventory.hasEquipped(equipment.getType())) {
            options = new String[]{"Equip & Swap", "Cancel"};
        } else {
            options = new String[]{"Equip", "Cancel"};
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("What to do with " + equipment.getName() + "?")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) equipItem(position, equipment);
                })
                .show();
    }

    private void equipItem(int position, Equipment equipment) {
        if (inventory == null || player == null) {
            Log.w(TAG, "Cannot equip: inventory or player is null");
            return;
        }
        try {
            boolean equipped = inventory.equipFromBackpack(equipment);
            Equipment slotNow = (equipment != null) ? inventory.getEquipped(equipment.getType()) : null;
            Log.d(TAG, "equip result=" + equipped + " item=" + (equipment != null ? equipment.getName() : "null")
                    + " slotNow=" + (slotNow != null ? slotNow.getName() : "empty")
                    + " samePlayerAsGame=" + (MainActivity.getInstance() != null
                            && MainActivity.getInstance().getGame() != null
                            && MainActivity.getInstance().getGame().getPlayer() == player));
            if (equipped) {
                Log.d(TAG, "Equipped: " + equipment.getName() + " at index " + position);
                player.recalculateStatsFromEquipment();
                Toast.makeText(this, "Equipped: " + equipment.getName(), Toast.LENGTH_SHORT).show();
                invalidateMainActivity();
                if (targetType != null) {
                    finish();
                    return;
                }
                refreshList();
            } else {
                Toast.makeText(this, "Inventory full or already equipped!",
                        Toast.LENGTH_SHORT).show();
                Log.w(TAG, "Failed to equip: " + equipment.getName());
            }
        } catch (Exception e) {
            Log.e(TAG, "equipItem threw exception: " + e.getMessage(), e);
            Toast.makeText(this, "Equip failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void invalidateMainActivity() {
        if (MainActivity.getInstance() != null
                && MainActivity.getInstance().getGameView() != null) {
            MainActivity.getInstance().getGameView().invalidate();
        }
    }

    /** Custom row adapter: emoji icon + label. Colours are set in code so no theme
     *  attribute or OEM force-dark tint can override them. */
    private class InventoryAdapter extends BaseAdapter {
        private static final int C_TEXT = 0xFFFFFFFF;
        private static final int C_EQUIPPED = 0xFFFFD166;

        @Override
        public int getCount() { return shownItems.size(); }

        @Override
        public Object getItem(int position) { return shownItems.get(position); }

        @Override
        public long getItemId(int position) { return position; }

        @Override
        public View getView(final int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = LayoutInflater.from(InventoryActivity.this)
                        .inflate(R.layout.item_row, parent, false);
            }
            TextView icon = row.findViewById(R.id.item_row_icon);
            TextView text = row.findViewById(R.id.item_row_text);

            final Equipment eq = shownItems.get(position);
            final boolean isEquipped = (position == equippedRowIndex);
            final int colour = isEquipped ? C_EQUIPPED : C_TEXT;

            if (isEquipped) row.setBackgroundColor(0xFF1E1608);
            else if (position == selectedPosition) row.setBackgroundColor(0xFF232338);
            else row.setBackgroundColor(0x00000000);

            if (icon != null) {
                icon.setText(eq != null ? iconFor(eq.getType()) : "?");
                icon.setTextColor(colour);
                icon.setOnClickListener(v -> {
                    if (eq == null) return;
                    if (isEquipped) showUnequipDialog(eq);
                    else showEquipDialog(position, eq);
                });
            }
            if (text != null) {
                text.setText(position < shownLabels.size() ? shownLabels.get(position) : "");
                text.setTextColor(colour);
            }

            // Route the row tap through performItemClick so the existing
            // OnItemClickListener still runs and selection stays in sync.
            row.setOnClickListener(v ->
                    inventoryListView.performItemClick(v, position, position));
            row.setOnLongClickListener(v -> {
                if (eq == null) return false;
                if (isEquipped) showUnequipDialog(eq);
                else showEquipDialog(position, eq);
                return true;
            });
            return row;
        }
    }

    /** Glyph per item type — keep in sync with EquipmentActivity.getSlotIcon. */
    private String iconFor(ItemType type) {
        if (type == null) return "?";
        switch (type) {
            case HELMET:     return "🪖";
            case CHESTPLATE: return "🥋";
            case LEGGINGS:   return "👖";
            case BOOTS:      return "🥾";
            case GLOVES:     return "🧤";
            case WEAPON:     return "⚔️";
            case SHIELD:     return "🛡️";
            case AMULET:     return "📿";
            case RING:       return "💍";
            case CLOAK:      return "🧥";
            case ARTIFACT:   return "🔮";
            default:         return "❔";
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null && inventory != null) {
            player.recalculateStatsFromEquipment();
        }
    }
}
