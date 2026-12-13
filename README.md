# MBedwarsEventHost

An event hosting add-on for **Marcely's Bedwars (MBedwars)** on Minecraft **1.21.11** (Spigot / Paper, Java 21).

## Features
- **Host & Player Creation Modes:** Start an event lobby either as a flying waiting-lobby **Host** (automatically promoted to an official MBedwars spectator when the match starts) or as a normal **Player**.
- **Admin-Controlled Start:** Locks the arena in waiting (`LOBBY`) status by preventing MBedwars' automatic countdown until `/event start` is executed.
- **Private Event Lobby:** Automatically kicks existing random lobby players when `/event create` runs (configurable) and blocks uninvited public players from joining while keeping spectator access open.
- **Instant Add & Clickable Chat Invites:** Force-add players immediately with `/event add <player>` or send clickable `[Click to Join]` chat invites with `/event invite <player>`.

## Requirements
- Spigot or Paper **1.21.11** (Java **21**)
- **Marcely's Bedwars (MBedwars)** (`5.5.9.1` API compatible)

## Commands & Permissions

| Command | Description | Permission | Default |
| :--- | :--- | :--- | :--- |
| `/event create <arena> <host\|player>` | Start an event lobby as Host or Player | `mbedwarsevent.create` | `op` |
| `/event host <player>` | Add a host (lobby spectator or running MBedwars spectator) | `mbedwarsevent.host` | `op` |
| `/event add <player>` | Instantly add a player to the event waiting lobby | `mbedwarsevent.add` | `op` |
| `/event invite <player>` | Send a clickable chat invite to a player | `mbedwarsevent.invite` | `op` |
| `/event accept` | Accept a pending chat invite | `mbedwarsevent.accept` | `true` |
| `/event start` | Start the event match (handled by MBedwars afterwards) | `mbedwarsevent.start` | `op` |
| `/event cancel` | Cancel and reset the active event | `mbedwarsevent.cancel` | `op` |

`mbedwarsevent.admin` (`op`) grants all permissions.

## Installation
1. Download `MBedwarsEventHost-1.0.2.jar` from the **Releases** page.
2. Place it inside your server's `/plugins/` directory alongside `MBedwars`.
3. Restart your server and customize `/plugins/MBedwars/add-ons/EventHost/config.yml` if needed.

## Building from Source
```bash
mvn clean package
```
The compiled JAR will be output to `target/MBedwarsEventHost-1.0.2.jar`.
