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

    private static final long REQUEST_TIMEOUT_MS = 30000L; // 30 seconds

    private final Logger log = Logger.getLogger("Minecraft");
    private final Random random = new Random();
    private Configuration mapsConfig;

    // Stores the selected map name and first clicked location per player
    private final Map<String, String> activeMapName = new HashMap<String, String>();
    private final Map<String, Location> firstPositions = new HashMap<String, Location>();

    // Stores pending duel requests: key = target player name, value = sender player name
    private final Map<String, String> pendingDuelRequests = new HashMap<String, String>();
    private final Map<String, Long> duelRequestTimes = new HashMap<String, Long>();

    // Tracks busy maps, active players, active duel sessions, and pre-duel inventories
    private final Set<String> busyMaps = new HashSet<String>();
    private final Set<String> activeDuelPlayers = new HashSet<String>();
    private final Map<String, DuelSession> activeSessions = new HashMap<String, DuelSession>();
    private final Map<String, PlayerInventorySnapshot> savedInventories = new HashMap<String, PlayerInventorySnapshot>();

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
        pendingDuelRequests.clear();
        duelRequestTimes.clear();
        savedInventories.clear();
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

            Player player = (Player) sender;
            if (args.length < 1) {
                player.sendMessage(ChatColor.RED + "Usage: /duel <player|accept|refuse>");
                return true;
            }

            if (args[0].equalsIgnoreCase("accept")) {
                handleDuelAccept(player);
                return true;
            }

            if (args[0].equalsIgnoreCase("refuse") || args[0].equalsIgnoreCase("deny")) {
                handleDuelRefuse(player);
                return true;
            }

            Player target = getServer().getPlayer(args[0]);
            if (target == null || !target.isOnline()) {
                player.sendMessage(ChatColor.RED + "Target player was not found or is offline.");
                return true;
            }

            if (player.getName().equalsIgnoreCase(target.getName())) {
                player.sendMessage(ChatColor.RED + "You cannot send a duel request to yourself.");
                return true;
            }

            if (activeDuelPlayers.contains(player.getName()) || activeDuelPlayers.contains(target.getName())) {
                player.sendMessage(ChatColor.RED + "One of the players is already in a duel.");
                return true;
            }

            String existingSender = getValidPendingSender(target.getName());
            if (existingSender != null) {
                player.sendMessage(ChatColor.RED + target.getName() + " already has a pending duel request.");
                return true;
            }

            if (findRandomAvailableMap() == null) {
                player.sendMessage(ChatColor.RED + "No free duel map available right now! Create one with /mapping first.");
                return true;
            }

            pendingDuelRequests.put(target.getName(), player.getName());
            duelRequestTimes.put(target.getName(), System.currentTimeMillis());

            player.sendMessage(ChatColor.GREEN + "Duel request sent to " + target.getName() + ".");
            target.sendMessage(ChatColor.YELLOW + player.getName() + " sent you a duel request! Use "
                    + ChatColor.GREEN + "/duel accept" + ChatColor.YELLOW + " or "
                    + ChatColor.RED + "/duel refuse" + ChatColor.YELLOW + " within 30 seconds.");
            return true;
        }

        return false;
    }

    private void handleDuelAccept(Player target) {
        String senderName = consumeValidPendingSender(target.getName());
        if (senderName == null) {
            target.sendMessage(ChatColor.RED + "You do not have any pending duel requests.");
            return;
        }

        Player senderPlayer = getServer().getPlayer(senderName);
        if (senderPlayer == null || !senderPlayer.isOnline()) {
            target.sendMessage(ChatColor.RED + senderName + " is no longer online.");
            return;
        }

        if (activeDuelPlayers.contains(senderPlayer.getName()) || activeDuelPlayers.contains(target.getName())) {
            target.sendMessage(ChatColor.RED + "One of the players is already in a duel.");
            senderPlayer.sendMessage(ChatColor.RED + "Duel could not start because one of you is already in a duel.");
            return;
        }

        startDuel(senderPlayer, target);
    }

    private void handleDuelRefuse(Player target) {
        String senderName = consumeValidPendingSender(target.getName());
        if (senderName == null) {
            target.sendMessage(ChatColor.RED + "You do not have any pending duel requests.");
            return;
        }

        target.sendMessage(ChatColor.YELLOW + "You refused the duel request from " + senderName + ".");
        Player senderPlayer = getServer().getPlayer(senderName);
        if (senderPlayer != null && senderPlayer.isOnline()) {
            senderPlayer.sendMessage(ChatColor.RED + target.getName() + " refused your duel request.");
        }
    }

    private void startDuel(Player player1, Player player2) {
        String selectedMap = findRandomAvailableMap();
        if (selectedMap == null) {
            player1.sendMessage(ChatColor.RED + "No free duel map available right now! Create one with /mapping first.");
            player2.sendMessage(ChatColor.RED + "No free duel map available right now!");
            return;
        }

        Location loc1 = getSpawnLocation(selectedMap, false);
        Location loc2 = getSpawnLocation(selectedMap, true);
        if (loc1 == null || loc2 == null) {
            player1.sendMessage(ChatColor.RED + "The map's world is not loaded or coordinates are missing.");
            player2.sendMessage(ChatColor.RED + "The map's world is not loaded or coordinates are missing.");
            return;
        }

        // Save pre-duel locations and inventories before teleporting or giving kits
        Location prevLoc1 = player1.getLocation().clone();
        Location prevLoc2 = player2.getLocation().clone();
        savedInventories.put(player1.getName(), new PlayerInventorySnapshot(player1));
        savedInventories.put(player2.getName(), new PlayerInventorySnapshot(player2));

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
    }

    private String getValidPendingSender(String targetName) {
        String senderName = pendingDuelRequests.get(targetName);
        if (senderName == null) {
            return null;
        }

        Long sentAt = duelRequestTimes.get(targetName);
        if (sentAt != null && (System.currentTimeMillis() - sentAt) > REQUEST_TIMEOUT_MS) {
            pendingDuelRequests.remove(targetName);
            duelRequestTimes.remove(targetName);
            return null;
        }

        return senderName;
    }

    private String consumeValidPendingSender(String targetName) {
        String senderName = getValidPendingSender(targetName);
        if (senderName != null) {
            pendingDuelRequests.remove(targetName);
            duelRequestTimes.remove(targetName);
        }
        return senderName;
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
        clearPendingRequestsFor(quittingPlayerName);

        DuelSession session = activeSessions.get(quittingPlayerName);
        if (session == null) {
            savedInventories.remove(quittingPlayerName);
            return;
        }

        String p1 = session.getPlayer1Name();
        String p2 = session.getPlayer2Name();
        String otherPlayerName = quittingPlayerName.equalsIgnoreCase(p1) ? p2 : p1;

        activeSessions.remove(p1);
        activeSessions.remove(p2);
        releaseDuel(session.getMapName(), p1, p2);
        savedInventories.remove(quittingPlayerName);

        Player remainingPlayer = getServer().getPlayer(otherPlayerName);
        PlayerInventorySnapshot remainingSnapshot = savedInventories.remove(otherPlayerName);
        if (remainingPlayer != null && remainingPlayer.isOnline()) {
            if (remainingSnapshot != null) {
                remainingSnapshot.restore(remainingPlayer);
            }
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
            savedInventories.remove(deadPlayerName);
            return;
        }

        String p1 = session.getPlayer1Name();
        String p2 = session.getPlayer2Name();
        String winnerName = deadPlayerName.equalsIgnoreCase(p1) ? p2 : p1;

        activeSessions.remove(p1);
        activeSessions.remove(p2);
        releaseDuel(session.getMapName(), p1, p2);
        savedInventories.remove(deadPlayerName);

        Player winner = getServer().getPlayer(winnerName);
        PlayerInventorySnapshot winnerSnapshot = savedInventories.remove(winnerName);
        if (winner != null && winner.isOnline()) {
            if (winnerSnapshot != null) {
                winnerSnapshot.restore(winner);
            }
            Location returnLoc = session.getPreviousLocation(winnerName);
            if (returnLoc != null && returnLoc.getWorld() != null) {
                winner.teleport(returnLoc);
            }
            winner.sendMessage(ChatColor.GREEN + "You defeated " + deadPlayerName + "! Returned to your previous location.");
        }
    }

    private void clearPendingRequestsFor(String playerName) {
        pendingDuelRequests.remove(playerName);
        duelRequestTimes.remove(playerName);

        List<String> targetsToRemove = new ArrayList<String>();
        for (Map.Entry<String, String> entry : pendingDuelRequests.entrySet()) {
            if (entry.getValue().equalsIgnoreCase(playerName)) {
                targetsToRemove.add(entry.getKey());
            }
        }
        for (String targetKey : targetsToRemove) {
            pendingDuelRequests.remove(targetKey);
            duelRequestTimes.remove(targetKey);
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