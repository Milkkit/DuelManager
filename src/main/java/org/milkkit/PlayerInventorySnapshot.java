package org.milkkit;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

// ---- [Iwahu] Start
public class PlayerInventorySnapshot {

    private final ItemStack[] contents;
    private final ItemStack[] armorContents;

    public PlayerInventorySnapshot(Player player) {
        PlayerInventory inv = player.getInventory();
        this.contents = cloneArray(inv.getContents());
        this.armorContents = cloneArray(inv.getArmorContents());
    }

    public void restore(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        PlayerInventory inv = player.getInventory();
        inv.clear();
        inv.setArmorContents(new ItemStack[4]);

        inv.setContents(cloneArray(this.contents));
        inv.setArmorContents(cloneArray(this.armorContents));
        player.updateInventory();
    }

    private ItemStack[] cloneArray(ItemStack[] source) {
        if (source == null) {
            return new ItemStack[0];
        }
        ItemStack[] copy = new ItemStack[source.length];
        for (int i = 0; i < source.length; i++) {
            if (source[i] != null && source[i].getTypeId() != 0) {
                copy[i] = source[i].clone();
            }
        }
        return copy;
    }
}

// ---- [Iwahu] End