package org.milkkit;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityListener;

// ---- [Iwahu] start
public class DuelDeathListener extends EntityListener {

    private final DuelManager plugin;

    public DuelDeathListener(DuelManager plugin) {
        this.plugin = plugin;
    }

    @Override
    public void onEntityDeath(EntityDeathEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof Player)) {
            return;
        }

        Player deadPlayer = (Player) entity;
        plugin.handlePlayerDeath(deadPlayer.getName());
    }
}
// ---- [Iwahu] end