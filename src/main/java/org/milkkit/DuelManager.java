package org.milkkit;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.config.Configuration;

// ---- [Iwahu] Start
public class DuelManager extends JavaPlugin {

    private final Logger log = Logger.getLogger("Minecraft");
    private final Random random = new Random();
    private Configuration mapsConfig;

    // Stores the selected map name and first clicked location per player
    private final Map<String, String> activeMapName = new HashMap<String, String>();
    private final Map<String, Location> firstPositions = new HashMap<String, Location>();

    // Tracks busy maps, active players, and active duel sessions
    private final Set<String> busyMaps = new HashSet<String>();
    private final Set<String> activeDuelPlayers = new HashSet<String>();
    private final Map<String, DuelSession> activeSessions = new HashMap<String, DuelSession>();

    @Override
    public void onEnable() {
        if (!getDataFolder().exists()) {
            if (!getDataFolder().mkdirs()) {
                log.warning("[DuelManager] Failed to create plugin data folder!");
            }
        }

        File mapsFile = new File(getDataFolder(), "maps.yml");
        mapsConfig = new Configuration(mapsFile);
        mapsConfig.load();

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvent(Event.Type.PLAYER_INTERACT, new MappingListener(this), Event.Priority.Normal, this);
        pm.registerEvent(Event.Type.PLAYER_QUIT, new DuelQuitListener(this), Event.Priority.Normal, this);
        pm.registerEvent(Event.Type.ENTITY_DEATH, new DuelDeathListener(this), Event.Priority.Normal, this);

        log.info("[DuelManager] Enabled!");
    }

    @Override
    public void onDisable() {
        if (mapsConfig != null) {
            mapsConfig.save();
        }
        log.info("[DuelManager] Disabled!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("mapping")) {
            if (!(sender instanceof Player)) {
                sender.sendMessage("This command can only be used in-game.");
                return true;
            }

            Player player = (Player) sender;
            if (!player.isOp()) {
                player.sendMessage(ChatColor.RED + "You must be OP to use this command.");
                return true;
            }

            if (args.length < 1) {
                player.sendMessage(ChatColor.RED + "Usage: /mapping <mapName>");
                return true;
            }

            String mapName = args[0];
            activeMapName.put(player.getName(), mapName);
            firstPositions.remove(player.getName());

            player.getInventory().addItem(new ItemStack(Material.STICK, 1));
            player.sendMessage(ChatColor.GREEN + "Mapping mode enabled for [" + mapName + "].");
            player.sendMessage(ChatColor.YELLOW + "Click where the 1st player should spawn using your stick.");
            return true;
        }

        if (command.getName().equalsIgnoreCase("duel")) {
            if (!(sender instanceof Player)) {
                sender.sendMessage("This command can only be used in-game.");
                return true;
            }

            Player player1 = (Player) sender;
            if (args.length < 1) {
                player1.sendMessage(ChatColor.RED + "Usage: /duel <player>");
                return true;
            }

            Player player2 = getServer().getPlayer(args[0]);
            if (player2 == null || !player2.isOnline()) {
                player1.sendMessage(ChatColor.RED + "Target player was not found or is offline.");
                return true;
            }

            if (player1.getName().equalsIgnoreCase(player2.getName())) {
                player1.sendMessage(ChatColor.RED + "You cannot start a duel with yourself.");
                return true;
            }

            if (activeDuelPlayers.contains(player1.getName()) || activeDuelPlayers.contains(player2.getName())) {
                player1.sendMessage(ChatColor.RED + "One of the players is already in a duel.");
                return true;
            }

            String selectedMap = findRandomAvailableMap();
            if (selectedMap == null) {
                player1.sendMessage(ChatColor.RED + "No free duel map available right now! Create one with /mapping first.");
                return true;
            }

            Location loc1 = getSpawnLocation(selectedMap, false);
            Location loc2 = getSpawnLocation(selectedMap, true);
            if (loc1 == null || loc2 == null) {
                player1.sendMessage(ChatColor.RED + "The map's world is not loaded or coordinates are missing.");
                return true;
            }

            // Save pre-duel locations before teleporting into the arena
            Location prevLoc1 = player1.getLocation().clone();
            Location prevLoc2 = player2.getLocation().clone();

            DuelSession session = new DuelSession(selectedMap, player1.getName(), player2.getName(), prevLoc1, prevLoc2);
            activeSessions.put(player1.getName(), session);
            activeSessions.put(player2.getName(), session);

            busyMaps.add(selectedMap);
            activeDuelPlayers.add(player1.getName());
            activeDuelPlayers.add(player2.getName());

            player1.teleport(loc1);
            player2.teleport(loc2);

            giveDuelKit(player1, 27);
            giveDuelKit(player2, 27);

            player1.sendMessage(ChatColor.GREEN + "Duel started against " + player2.getName() + " on [" + selectedMap + "]!");
            player2.sendMessage(ChatColor.GREEN + "Duel started against " + player1.getName() + " on [" + selectedMap + "]!");
            return true;
        }

        return false;
    }

    public boolean isMapping(String playerName) {
        return activeMapName.containsKey(playerName);
    }

    public void handlePointSelection(Player player, Location blockLoc) {
        String playerName = player.getName();
        String mapName = activeMapName.get(playerName);

        // Offset spawn point to the center and top of the clicked block
        Location spawnLoc = blockLoc.clone().add(0.5, 1.0, 0.5);

        if (!firstPositions.containsKey(playerName)) {
            firstPositions.put(playerName, spawnLoc);
            player.sendMessage(ChatColor.AQUA + "1st spawn point set! Now click where the 2nd player should spawn.");
        } else {
            Location pos1 = firstPositions.get(playerName);
            Location pos2 = spawnLoc;

            mapsConfig.setProperty(mapName + ".world", pos1.getWorld().getName());
            mapsConfig.setProperty(mapName + ".x", pos1.getX());
            mapsConfig.setProperty(mapName + ".y", pos1.getY());
            mapsConfig.setProperty(mapName + ".z", pos1.getZ());

            mapsConfig.setProperty(mapName + ".2x", pos2.getX());
            mapsConfig.setProperty(mapName + ".2y", pos2.getY());
            mapsConfig.setProperty(mapName + ".2z", pos2.getZ());
            mapsConfig.save();

            firstPositions.remove(playerName);
            activeMapName.remove(playerName);

            player.sendMessage(ChatColor.GREEN + "Saved map [" + mapName + "] to maps.yml!");
        }
    }

    public void handlePlayerQuit(String quittingPlayerName) {
        DuelSession session = activeSessions.get(quittingPlayerName);
        if (session == null) {
            return;
        }

        String p1 = session.getPlayer1Name();
        String p2 = session.getPlayer2Name();
        String otherPlayerName = quittingPlayerName.equalsIgnoreCase(p1) ? p2 : p1;

        activeSessions.remove(p1);
        activeSessions.remove(p2);
        releaseDuel(session.getMapName(), p1, p2);

        Player remainingPlayer = getServer().getPlayer(otherPlayerName);
        if (remainingPlayer != null && remainingPlayer.isOnline()) {
            Location returnLoc = session.getPreviousLocation(otherPlayerName);
            if (returnLoc != null && returnLoc.getWorld() != null) {
                remainingPlayer.teleport(returnLoc);
            }
            remainingPlayer.sendMessage(ChatColor.GREEN + quittingPlayerName + " left the duel. You won and were returned to your previous location!");
        }
    }

    public void handlePlayerDeath(String deadPlayerName) {
        DuelSession session = activeSessions.get(deadPlayerName);
        if (session == null) {
            return;
        }

        String p1 = session.getPlayer1Name();
        String p2 = session.getPlayer2Name();
        String winnerName = deadPlayerName.equalsIgnoreCase(p1) ? p2 : p1;

        activeSessions.remove(p1);
        activeSessions.remove(p2);
        releaseDuel(session.getMapName(), p1, p2);

        Player winner = getServer().getPlayer(winnerName);
        if (winner != null && winner.isOnline()) {
            Location returnLoc = session.getPreviousLocation(winnerName);
            if (returnLoc != null && returnLoc.getWorld() != null) {
                winner.teleport(returnLoc);
            }
            winner.sendMessage(ChatColor.GREEN + "You defeated " + deadPlayerName + "! Returned to your previous location.");
        }
    }

    public void releaseDuel(String mapName, String player1Name, String player2Name) {
        if (mapName != null) {
            busyMaps.remove(mapName);
        }
        if (player1Name != null) {
            activeDuelPlayers.remove(player1Name);
        }
        if (player2Name != null) {
            activeDuelPlayers.remove(player2Name);
        }
    }

    private String findRandomAvailableMap() {
        if (mapsConfig == null) {
            return null;
        }

        List<String> keys = mapsConfig.getKeys();
        if (keys == null || keys.isEmpty()) {
            return null;
        }

        List<String> freeMaps = new ArrayList<String>();
        for (String key : keys) {
            if (hasValidMap(key) && !busyMaps.contains(key)) {
                freeMaps.add(key);
            }
        }

        if (freeMaps.isEmpty()) {
            return null;
        }

        return freeMaps.get(random.nextInt(freeMaps.size()));
    }

    private boolean hasValidMap(String mapName) {
        return mapsConfig.getProperty(mapName + ".x") != null
                && mapsConfig.getProperty(mapName + ".y") != null
                && mapsConfig.getProperty(mapName + ".z") != null
                && mapsConfig.getProperty(mapName + ".2x") != null
                && mapsConfig.getProperty(mapName + ".2y") != null
                && mapsConfig.getProperty(mapName + ".2z") != null;
    }

    private Location getSpawnLocation(String mapName, boolean secondPlayer) {
        String worldName = mapsConfig.getString(mapName + ".world", "world");
        World world = getServer().getWorld(worldName);
        if (world == null) {
            return null;
        }

        double x = mapsConfig.getDouble(secondPlayer ? mapName + ".2x" : mapName + ".x", 0.0);
        double y = mapsConfig.getDouble(secondPlayer ? mapName + ".2y" : mapName + ".y", 64.0);
        double z = mapsConfig.getDouble(secondPlayer ? mapName + ".2z" : mapName + ".z", 0.0);

        return new Location(world, x, y, z);
    }

    private void giveDuelKit(Player player, int soupCount) {
        PlayerInventory inv = player.getInventory();
        inv.clear();
        inv.setArmorContents(new ItemStack[4]);

        inv.addItem(new ItemStack(Material.DIAMOND_SWORD, 1));
        inv.setHelmet(new ItemStack(Material.DIAMOND_HELMET, 1));
        inv.setChestplate(new ItemStack(Material.DIAMOND_CHESTPLATE, 1));
        inv.setLeggings(new ItemStack(Material.DIAMOND_LEGGINGS, 1));
        inv.setBoots(new ItemStack(Material.DIAMOND_BOOTS, 1));

        ItemStack soup = new ItemStack(Material.MUSHROOM_SOUP, 1);
        for (int i = 0; i < soupCount; i++) {
            inv.addItem(soup);
        }

        player.updateInventory();
    }
}

// ---- [Iwahu] End