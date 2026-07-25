package com.zpkdxgames.plexondailyrewards.command;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import com.zpkdxgames.plexondailyrewards.placeholder.PlaceholderValueService;
import com.zpkdxgames.plexondailyrewards.service.ClaimService;
import com.zpkdxgames.plexondailyrewards.service.MenuService;
import com.zpkdxgames.plexondailyrewards.service.TierResolver;
import com.zpkdxgames.plexondailyrewards.storage.ClaimDataStore;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class DailyRewardsCommand implements CommandExecutor, TabCompleter {
    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final TextService text;
    private final TierResolver tiers;
    private final ClaimService claims;
    private final MenuService menus;
    private final ClaimDataStore storage;
    private final PlaceholderValueService placeholderValues;

    public DailyRewardsCommand(
            PlexonDailyRewardsPlugin plugin,
            ConfigManager config,
            TextService text,
            TierResolver tiers,
            ClaimService claims,
            MenuService menus,
            ClaimDataStore storage,
            PlaceholderValueService placeholderValues
    ) {
        this.plugin = plugin;
        this.config = config;
        this.text = text;
        this.tiers = tiers;
        this.claims = claims;
        this.menus = menus;
        this.storage = storage;
        this.placeholderValues = placeholderValues;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] arguments
    ) {
        String subcommand = arguments.length == 0
                ? "open"
                : arguments[0].toLowerCase(Locale.ROOT);
        return switch (subcommand) {
            case "open", "gui" -> open(sender);
            case "claim" -> claim(sender, arguments);
            case "claimall", "claim-all" -> claimAll(sender);
            case "status" -> status(sender, arguments);
            case "placeholders", "placeholder" -> placeholders(sender, arguments);
            case "info", "about", "author" -> info(sender);
            case "admin" -> admin(sender);
            case "preview" -> preview(sender, arguments);
            case "forceclaim", "force" -> forceClaim(sender, arguments);
            case "reset" -> reset(sender, arguments);
            case "reload" -> reload(sender);
            case "save", "compact" -> save(sender);
            case "parse", "testmessage" -> parse(sender, arguments);
            case "diagnostics", "debug" -> diagnostics(sender);
            case "help", "?" -> help(sender);
            default -> help(sender);
        };
    }

    private boolean open(CommandSender sender) {
        Player player = player(sender);
        if (player == null) {
            return true;
        }
        menus.openFor(player);
        return true;
    }

    private boolean claim(CommandSender sender, String[] arguments) {
        Player player = player(sender);
        if (player == null) {
            return true;
        }
        TierDefinition tier = arguments.length >= 2
                ? config.tier(arguments[1])
                : tiers.highestTier(player);
        if (tier == null) {
            text.send(player, arguments.length >= 2 ? "invalid-tier" : "no-eligible-tier",
                    "tier", arguments.length >= 2 ? arguments[1] : "");
            return true;
        }
        claims.claim(player, tier);
        return true;
    }

    private boolean claimAll(CommandSender sender) {
        if (!hasPermission(sender, "plexondailyrewards.claim-all")) {
            return true;
        }
        Player player = player(sender);
        if (player != null) {
            claims.claimAll(player);
        }
        return true;
    }

    private boolean status(CommandSender sender, String[] arguments) {
        if (!hasPermission(sender, "plexondailyrewards.status")) {
            return true;
        }
        Player player = player(sender);
        if (player == null) {
            return true;
        }
        TierDefinition tier = arguments.length >= 2
                ? config.tier(arguments[1])
                : tiers.highestTier(player);
        if (tier == null) {
            text.send(player, "no-eligible-tier");
            return true;
        }
        text.send(
                player,
                "status",
                placeholderValues.values(player, tier),
                parsedPlaceholders(tier)
        );
        return true;
    }

    private boolean placeholders(CommandSender sender, String[] arguments) {
        if (!hasPermission(sender, "plexondailyrewards.placeholders")) {
            return true;
        }
        Player player = player(sender);
        if (player == null) {
            return true;
        }
        TierDefinition tier = arguments.length >= 2
                ? config.tier(arguments[1])
                : tiers.highestTier(player);
        if (tier == null) {
            text.send(
                    sender,
                    arguments.length >= 2 ? "invalid-tier" : "no-eligible-tier",
                    "tier",
                    arguments.length >= 2 ? arguments[1] : ""
            );
            return true;
        }
        Map<String, String> values = placeholderValues.values(player, tier);
        Map<String, String> parsed = parsedPlaceholders(tier);
        text.sendList(
                sender,
                "placeholder-preview",
                List.of(
                        "<gradient:#46d3ff:#8b5cf6><bold>Plexon Placeholder Preview</bold></gradient>",
                        "<gray>Tier: <white><tier_display></white> <dark_gray>(<tier>)",
                        "<gray>Group / world: <white><group></white> <dark_gray>/</dark_gray> <white><world>",
                        "<gray>Next day: <white><next_day>/<cycle_days></white> | Streak: <white><streak>",
                        "<gray>Claimed today: <white><claimed_today></white> | Available: <white><available>",
                        "<gray>Next reset: <white><reset_time></white> <dark_gray>(<time_until_reset>)",
                        "<gray>PlaceholderAPI: <white><placeholderapi></white>"
                ),
                with(
                        values,
                        "placeholderapi",
                        text.externalPlaceholdersActive() ? "connected" : "not connected"
                ),
                parsed
        );
        return true;
    }

    private boolean info(CommandSender sender) {
        if (!hasPermission(sender, "plexondailyrewards.info")) {
            return true;
        }
        Player player = player(sender);
        if (player == null) {
            return true;
        }
        menus.openAuthor(player, null, 0, false, null);
        return true;
    }

    private boolean admin(CommandSender sender) {
        if (!hasPermission(sender, "plexondailyrewards.admin-gui")) {
            return true;
        }
        Player player = player(sender);
        if (player == null) {
            return true;
        }
        menus.openAdmin(player, 0);
        return true;
    }

    private boolean preview(CommandSender sender, String[] arguments) {
        if (!hasPermission(sender, "plexondailyrewards.preview")) {
            return true;
        }
        Player player = player(sender);
        if (player == null) {
            return true;
        }
        if (arguments.length < 2) {
            text.sendList(sender, "help");
            return true;
        }
        TierDefinition tier = config.tier(arguments[1]);
        if (tier == null) {
            text.send(sender, "invalid-tier", "tier", arguments[1]);
            return true;
        }
        menus.openRewards(player, tier, 0, true);
        return true;
    }

    private boolean forceClaim(CommandSender sender, String[] arguments) {
        if (!hasPermission(sender, "plexondailyrewards.forceclaim")) {
            return true;
        }
        if (arguments.length < 2) {
            text.sendList(sender, "help");
            return true;
        }
        Player target = Bukkit.getPlayerExact(arguments[1]);
        if (target == null) {
            text.send(sender, "player-not-found", "player", arguments[1]);
            return true;
        }
        TierDefinition tier = arguments.length >= 3
                ? config.tier(arguments[2])
                : tiers.highestTier(target);
        if (tier == null) {
            text.send(sender, arguments.length >= 3 ? "invalid-tier" : "no-eligible-tier",
                    "tier", arguments.length >= 3 ? arguments[2] : "");
            return true;
        }
        Integer day = null;
        if (arguments.length >= 4) {
            try {
                day = Integer.parseInt(arguments[3]);
            } catch (NumberFormatException exception) {
                day = -1;
            }
            if (day < 1 || day > tier.cycleLength()) {
                text.send(
                        sender,
                        "invalid-day",
                        "day", arguments[3],
                        "days", Integer.toString(tier.cycleLength())
                );
                return true;
            }
        }
        claims.forceClaim(target, tier, day, sender);
        return true;
    }

    private boolean reset(CommandSender sender, String[] arguments) {
        if (!hasPermission(sender, "plexondailyrewards.reset")) {
            return true;
        }
        if (arguments.length < 2) {
            text.sendList(sender, "help");
            return true;
        }
        UUID playerId = Bukkit.getPlayerExact(arguments[1]) != null
                ? Bukkit.getPlayerExact(arguments[1]).getUniqueId()
                : storage.findPlayerId(arguments[1]).orElse(null);
        if (playerId == null) {
            text.send(sender, "player-not-found", "player", arguments[1]);
            return true;
        }
        String requestedTier = arguments.length >= 3 ? arguments[2] : "all";
        String tierId = requestedTier.equalsIgnoreCase("all") ? null : requestedTier.toLowerCase(Locale.ROOT);
        if (tierId != null && config.tier(tierId) == null) {
            text.send(sender, "invalid-tier", "tier", requestedTier);
            return true;
        }
        storage.reset(playerId, tierId).whenComplete((count, failure) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (failure != null) {
                        text.send(sender, "save-failed");
                        plugin.getLogger().severe("Could not reset reward progress: " + failure.getMessage());
                        return;
                    }
                    text.send(
                            sender,
                            "reset-success",
                            "player", arguments[1],
                            "tier", tierId == null ? "all tiers" : tierId,
                            "records", Integer.toString(count)
                    );
                    placeholderValues.invalidate(playerId);
                })
        );
        return true;
    }

    private boolean parse(CommandSender sender, String[] arguments) {
        if (!hasPermission(sender, "plexondailyrewards.parse")) {
            return true;
        }
        if (arguments.length < 2) {
            text.sendList(sender, "help");
            return true;
        }
        String raw = String.join(" ", Arrays.copyOfRange(arguments, 1, arguments.length));
        text.sendRaw(sender, raw);
        return true;
    }

    private boolean diagnostics(CommandSender sender) {
        if (!hasPermission(sender, "plexondailyrewards.diagnostics")) {
            return true;
        }
        Map<String, String> values = text.placeholders(
                "server_version", Bukkit.getVersion(),
                "java_version", System.getProperty("java.version"),
                "tiers", Integer.toString(config.tiersById().size()),
                "records", Integer.toString(storage.size()),
                "pending", Integer.toString(claims.pendingCount()),
                "tier_mode", config.string("tier-selection.mode", "GROUP"),
                "access_mode", config.string("tier-selection.access-mode", "HIGHEST_ONLY"),
                "placeholderapi", text.externalPlaceholdersActive() ? "connected" : "not connected",
                "custom_placeholders", Integer.toString(text.customPlaceholderCount())
        );
        text.sendList(
                sender,
                "diagnostics",
                List.of(
                        "<gradient:#46d3ff:#8b5cf6><bold>Plexon DailyRewards Diagnostics</bold></gradient>",
                        "<gray>Plugin: <white><version></white> | Java: <white><java_version>",
                        "<gray>Server: <white><server_version>",
                        "<gray>Tiers: <white><tiers></white> | Records: <white><records></white> | Pending: <white><pending>",
                        "<gray>Selection: <white><tier_mode></white> / <white><access_mode>",
                        "<gray>PlaceholderAPI: <white><placeholderapi></white> | Custom tags: <white><custom_placeholders>",
                        "<green>No repeating tasks or synchronous database writes are used."
                ),
                values,
                Map.of()
        );
        return true;
    }

    private boolean reload(CommandSender sender) {
        if (!hasPermission(sender, "plexondailyrewards.reload")) {
            return true;
        }
        if (plugin.reloadPluginConfiguration()) {
            text.send(sender, "reloaded", "tiers", Integer.toString(config.tiersById().size()));
        } else {
            text.send(sender, "reload-failed");
        }
        return true;
    }

    private boolean save(CommandSender sender) {
        if (!hasPermission(sender, "plexondailyrewards.save")) {
            return true;
        }
        storage.compactAsync().whenComplete((ignored, failure) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (failure == null) {
                        text.send(sender, "saved");
                    } else {
                        text.send(sender, "save-failed");
                        plugin.getLogger().severe("Could not compact reward data: " + failure.getMessage());
                    }
                })
        );
        return true;
    }

    private boolean help(CommandSender sender) {
        text.sendList(sender, "help");
        return true;
    }

    private Player player(CommandSender sender) {
        if (sender instanceof Player player) {
            return player;
        }
        text.send(sender, "players-only");
        return null;
    }

    private boolean hasPermission(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        text.send(sender, "no-permission");
        return false;
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String alias,
            String[] arguments
    ) {
        if (arguments.length == 1) {
            List<String> commands = new ArrayList<>(List.of(
                    "open",
                    "claim",
                    "claimall",
                    "status",
                    "placeholders",
                    "info",
                    "help"
            ));
            if (sender.hasPermission("plexondailyrewards.admin-gui")) {
                commands.add("admin");
            }
            if (sender.hasPermission("plexondailyrewards.preview")) {
                commands.add("preview");
            }
            if (sender.hasPermission("plexondailyrewards.forceclaim")) {
                commands.add("forceclaim");
            }
            if (sender.hasPermission("plexondailyrewards.reset")) {
                commands.add("reset");
            }
            if (sender.hasPermission("plexondailyrewards.reload")) {
                commands.add("reload");
            }
            if (sender.hasPermission("plexondailyrewards.save")) {
                commands.add("save");
            }
            if (sender.hasPermission("plexondailyrewards.parse")) {
                commands.add("parse");
            }
            if (sender.hasPermission("plexondailyrewards.diagnostics")) {
                commands.add("diagnostics");
            }
            return filter(commands, arguments[0]);
        }
        String subcommand = arguments[0].toLowerCase(Locale.ROOT);
        if (arguments.length == 2
                && List.of("claim", "status", "preview", "placeholders").contains(subcommand)) {
            return filter(new ArrayList<>(config.tiersById().keySet()), arguments[1]);
        }
        if (arguments.length == 2 && List.of("forceclaim", "reset").contains(subcommand)) {
            return filter(
                    Bukkit.getOnlinePlayers().stream().map(Player::getName).sorted().toList(),
                    arguments[1]
            );
        }
        if (arguments.length == 3 && subcommand.equals("forceclaim")) {
            return filter(new ArrayList<>(config.tiersById().keySet()), arguments[2]);
        }
        if (arguments.length == 3 && subcommand.equals("reset")) {
            List<String> values = new ArrayList<>(config.tiersById().keySet());
            values.add("all");
            return filter(values, arguments[2]);
        }
        if (arguments.length == 4 && subcommand.equals("forceclaim")) {
            TierDefinition tier = config.tier(arguments[2]);
            if (tier != null) {
                return filter(
                        java.util.stream.IntStream.rangeClosed(1, tier.cycleLength())
                                .mapToObj(Integer::toString)
                                .toList(),
                        arguments[3]
                );
            }
        }
        return List.of();
    }

    private static List<String> filter(List<String> values, String input) {
        String lower = input.toLowerCase(Locale.ROOT);
        return values.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(lower))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    private static Map<String, String> parsedPlaceholders(TierDefinition tier) {
        Map<String, String> values = new LinkedHashMap<>(tier.placeholders());
        values.put("tier_display", tier.displayName());
        return Map.copyOf(values);
    }

    private static Map<String, String> with(
            Map<String, String> base,
            String key,
            String value
    ) {
        Map<String, String> values = new LinkedHashMap<>(base);
        values.put(key, value);
        return Map.copyOf(values);
    }
}
