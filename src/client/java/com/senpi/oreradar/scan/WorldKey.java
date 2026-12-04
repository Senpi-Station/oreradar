package com.senpi.oreradar.scan;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.server.MinecraftServer;

import java.util.Locale;

/** Identifies the current world/server so a seed can be remembered per place. */
public final class WorldKey {
    private WorldKey() {}

    /** "sp:<world name>" in singleplayer/LAN host, "mp:<address>" on a server, null outside a world. */
    public static String current() {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer local = mc.getSingleplayerServer();
        if (local != null) {
            return "sp:" + local.getWorldData().getLevelName(); // VERIFY: WorldData#getLevelName in 26.2
        }
        ServerData remote = mc.getCurrentServer();
        if (remote != null) {
            return "mp:" + remote.ip.toLowerCase(Locale.ROOT); // VERIFY: ServerData#ip field in 26.2
        }
        return null;
    }
}
