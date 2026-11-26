package org.milkkit;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerListener;
import org.bukkit.event.player.PlayerQuitEvent;
// ---- [Iwahu] start
public class DuelQuitListener extends PlayerListener {

    private final DuelManager plugin;

    public DuelQuitListener(DuelManager plugin) {
        this.plugin = plugin;
    }

    @Override
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player quitter = event.getPlayer();
        plugin.handlePlayerQuit(quitter.getName());
    }
}

// ---- [Iwahu] end