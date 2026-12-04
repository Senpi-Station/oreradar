package com.senpi.oreradar.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandBuildContext;
import com.senpi.oreradar.OreRadarClient;
import com.senpi.oreradar.config.OreRadarConfig;
import com.senpi.oreradar.scan.OreInfo;
import com.senpi.oreradar.scan.OreType;
import com.senpi.oreradar.scan.SeedParser;
import com.senpi.oreradar.scan.WorldKey;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

import java.util.EnumMap;
import java.util.Map;
import java.util.OptionalLong;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** /oreradar client commands. */
public final class OreRadarCommands {
    private OreRadarCommands() {}

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
                literal("oreradar")
                        .then(literal("toggle").executes(ctx -> {
                            OreRadarConfig c = OreRadarClient.getConfig();
                            c.enabled = !c.enabled;
                            OreRadarClient.saveConfig();
                            return reply(ctx, "Ore Radar " + (c.enabled ? "enabled" : "disabled"));
                        }))
                        .then(literal("distance").then(argument("blocks", IntegerArgumentType.integer(OreRadarConfig.DISTANCE_MIN, OreRadarConfig.DISTANCE_MAX))
                                .executes(ctx -> {
                                    OreRadarClient.getConfig().setDistance(IntegerArgumentType.getInteger(ctx, "blocks"));
                                    OreRadarClient.saveConfig();
                                    return reply(ctx, "Distance: " + OreRadarClient.getConfig().getDistance());
                                })))
                        .then(literal("ore").then(argument("name", StringArgumentType.word())
                                .then(argument("state", StringArgumentType.word()).executes(OreRadarCommands::setOre))))
                        .then(literal("rescan").executes(ctx -> {
                            OreRadarClient.getScanner().forceRescanNow();
                            return reply(ctx, "Rescan scheduled");
                        }))
                        .then(literal("mode").then(argument("mode", StringArgumentType.word()).executes(OreRadarCommands::setMode)))
                        .then(literal("seed")
                                .executes(OreRadarCommands::showSeed)
                                .then(literal("clear").executes(OreRadarCommands::clearSeed))
                                .then(argument("value", StringArgumentType.greedyString()).executes(OreRadarCommands::setSeed)))
                        .then(literal("list").executes(OreRadarCommands::list))));
    }

    private static int setOre(CommandContext<FabricClientCommandSource> ctx) {
        String name = StringArgumentType.getString(ctx, "name");
        String state = StringArgumentType.getString(ctx, "state");
        OreType type = OreType.byId(name);
        if (type == null) return reply(ctx, "Unknown ore '" + name + "'. Valid: " + validOres());
        boolean on;
        if ("on".equalsIgnoreCase(state)) on = true;
        else if ("off".equalsIgnoreCase(state)) on = false;
        else return reply(ctx, "State must be 'on' or 'off'");
        OreRadarClient.getConfig().setOreEnabled(type, on);
        OreRadarClient.saveConfig();
        return reply(ctx, type.id + ": " + (on ? "on" : "off"));
    }

    private static int setMode(CommandContext<FabricClientCommandSource> ctx) {
        String m = StringArgumentType.getString(ctx, "mode");
        boolean seed;
        if ("seed".equalsIgnoreCase(m)) seed = true;
        else if ("loaded".equalsIgnoreCase(m)) seed = false;
        else return reply(ctx, "Mode must be 'seed' or 'loaded'");
        OreRadarClient.getConfig().seedMode = seed;
        OreRadarClient.saveConfig();
        return reply(ctx, "Mode: " + (seed ? "seed" : "loaded"));
    }

    private static int showSeed(CommandContext<FabricClientCommandSource> ctx) {
        String key = WorldKey.current();
        if (key == null) return reply(ctx, "Join a world or server first");
        Long seed = OreRadarClient.getConfig().getSeed(key);
        if (seed == null) return reply(ctx, "No seed saved for " + key);
        boolean multiplayer = Minecraft.getInstance().getSingleplayerServer() == null;
        return reply(ctx, "Seed for " + key + ": " + seed +
                (multiplayer ? " (multiplayer seed mode: best-effort client-side generation; feature ores may be missing)" : ""));
    }

    private static int setSeed(CommandContext<FabricClientCommandSource> ctx) {
        String key = WorldKey.current();
        if (key == null) return reply(ctx, "Join a world or server first");
        OptionalLong seed = SeedParser.parse(StringArgumentType.getString(ctx, "value"));
        if (seed.isEmpty()) return reply(ctx, "Enter a number or text");
        OreRadarClient.getConfig().setSeed(key, seed.getAsLong());
        OreRadarClient.saveConfig();
        OreRadarClient.getScanner().forceRescanNow();
        boolean multiplayer = Minecraft.getInstance().getSingleplayerServer() == null;
        return reply(ctx, "Seed saved for " + key + ": " + seed.getAsLong() +
                (multiplayer ? " — multiplayer seed mode is best-effort client-side generation; feature-placed ores (coal, iron, diamond, etc.) may not appear. Use /oreradar mode loaded for client-visible ores." : ""));
    }

    private static int clearSeed(CommandContext<FabricClientCommandSource> ctx) {
        String key = WorldKey.current();
        if (key == null) return reply(ctx, "Join a world or server first");
        OreRadarClient.getConfig().clearSeed(key);
        OreRadarClient.saveConfig();
        OreRadarClient.getScanner().forceRescanNow();
        return reply(ctx, "Seed cleared for " + key);
    }

    private static int list(CommandContext<FabricClientCommandSource> ctx) {
        if (!OreRadarClient.getScanner().isAllowed()) return reply(ctx, "Disabled on multiplayer servers (see disableOnMultiplayer)");
        Map<OreType, Integer> counts = new EnumMap<>(OreType.class);
        for (OreInfo info : OreRadarClient.getScanner().getNearbyOres()) counts.merge(info.type(), 1, Integer::sum);
        StringBuilder sb = new StringBuilder("Ores in range:");
        for (OreType t : OreType.values()) sb.append(' ').append(t.id).append('=').append(counts.getOrDefault(t, 0));
        return reply(ctx, sb.toString());
    }

    private static String validOres() {
        StringBuilder sb = new StringBuilder();
        for (OreType t : OreType.values()) sb.append(sb.isEmpty() ? "" : ", ").append(t.id);
        return sb.toString();
    }

    private static int reply(CommandContext<FabricClientCommandSource> ctx, String msg) {
        ctx.getSource().sendFeedback(Component.literal("[Ore Radar] " + msg));
        return 1;
    }
}
