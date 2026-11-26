package org.milkkit;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerListener;
// ---- [Iwahu] Start

public class MappingListener extends PlayerListener {

    private final DuelManager plugin;

    public MappingListener(DuelManager plugin) {
        this.plugin = plugin;
    }

    @Override
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!plugin.isMapping(player.getName())) {
            return;
        }

        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_BLOCK && action != Action.LEFT_CLICK_BLOCK) {
            return;
        }

        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }

        if (player.getItemInHand() == null || player.getItemInHand().getType() != Material.STICK) {
            return;
        }

        event.setCancelled(true);
        plugin.handlePointSelection(player, block.getLocation());
    }
}

// ---- [Iwahu] end