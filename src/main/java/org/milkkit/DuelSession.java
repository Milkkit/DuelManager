package org.milkkit;

import org.bukkit.Location;
// ---- [Iwahu] start
public class DuelSession {

    private final String mapName;
    private final String player1Name;
    private final String player2Name;
    private final Location previousLoc1;
    private final Location previousLoc2;

    public DuelSession(String mapName, String player1Name, String player2Name,
                       Location previousLoc1, Location previousLoc2) {
        this.mapName = mapName;
        this.player1Name = player1Name;
        this.player2Name = player2Name;
        this.previousLoc1 = previousLoc1;
        this.previousLoc2 = previousLoc2;
    }

    public String getMapName() {
        return mapName;
    }

    public String getPlayer1Name() {
        return player1Name;
    }

    public String getPlayer2Name() {
        return player2Name;
    }

    public Location getPreviousLocation(String playerName) {
        if (playerName.equalsIgnoreCase(player1Name)) {
            return previousLoc1;
        }
        if (playerName.equalsIgnoreCase(player2Name)) {
            return previousLoc2;
        }
        return null;
    }
}
// ---- [Iwahu] end