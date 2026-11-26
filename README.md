# DuelManager
A Duel Plugin for Minecraft b1.7.3 (CB-1060).

Bugs/Suggestions: [Discord](discord.gg/kt3Ap6gSU3)

Releases: [Github](https://github.com/Milkkit/DuelManager/releases/tag/1.0)

**I will add request system to it**

## Dependencies (`libs/`)

This project builds against **CraftBukkit 1.7.3 (build 1060)** using a local system dependency (`libs/craftbukkit.jar`).

- Prebuilt server/API JAR files inside `libs/` are ignored by `.gitignore` and not tracked in this repository.
- To build the plugin locally, place your own `craftbukkit.jar` file inside the `libs/` directory and run `mvn clean package`.

**WARNING: YOU NEED CB-1060 NOT OTHER VERSIONS**

## Compilation

This project is built and compiled using **Apache Maven 3** (`mvn clean package`).

- The `pom.xml` uses standard Maven 3 conventions (`<modelVersion>4.0.0</modelVersion>`) along with configured compiler source/target versions and build plugins.
- Local compile-time dependencies (such as `libs/craftbukkit.jar`) are resolved during compilation and packaged into the output JAR inside `target/`.

# Usage
`/mapping <mapName>` for putting map name and adding the player spawnpoints
`/duel <player>` for dueling other players.
