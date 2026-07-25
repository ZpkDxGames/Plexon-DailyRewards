package com.zpkdxgames.plexondailyrewards.command;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import com.zpkdxgames.plexondailyrewards.model.OverrideState;
import com.zpkdxgames.plexondailyrewards.placeholder.PlaceholderValueService;
import com.zpkdxgames.plexondailyrewards.service.ClaimService;
import com.zpkdxgames.plexondailyrewards.service.MenuService;
import com.zpkdxgames.plexondailyrewards.service.TierResolver;
import com.zpkdxgames.plexondailyrewards.storage.ClaimDataStore;
import com.zpkdxgames.plexondailyrewards.storage.RuntimeSettingsStore;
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
    private final RuntimeSettingsStore runtimeSettings;

    public DailyRewardsCommand(
            PlexonDailyRewardsPlugin plugin,
            ConfigManager config,
            TextService text,
            TierResolver tiers,
            ClaimService claims,
            MenuService menus,
            ClaimDataStore storage,
            PlaceholderValueService placeholderValues,
            RuntimeSettingsStore runtimeSettings
    ) {
        this.plugin = plugin;
        this.config = config;
        this.text = text;
        this.tiers = tiers;
        this.claims = claims;
        this.menus = menus;
        this.storage = storage;
        this.placeholderValues = placeholderValues;
        this.runtimeSettings = runtimeSettings;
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
            case "calendar", "rewards" -> calendar(sender, arguments);
            case "settings", "configure", "config" -> settings(sender, arguments);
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

    private boolean calendar(CommandSender sender, String[] arguments) {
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
        menus.openRewards(player, tier, 0, false);
        return true;
    }

    private boolean settings(CommandSender sender, String[] arguments) {
        if (arguments.length == 1) {
            Player player = player(sender);
            if (player != null) {
                menus.openSettings(player);
            }
            return true;
        }
        String scope = arguments[1].toLowerCase(Locale.ROOT);
        return switch (scope) {
            case "availability", "master", "window", "start", "end", "limit" ->
                    configureGlobal(sender, scope, arguments);
            case "world" -> configureWorld(sender, arguments);
            case "tier" -> configureTier(sender, arguments);
            default -> {
                text.sendList(sender, "settings-help");
                yield true;
            }
        };
    }

    private boolean configureGlobal(CommandSender sender, String setting, String[] arguments) {
        if (!hasPermission(sender, "plexondailyrewards.settings.global")) {
            return true;
        }
        if (arguments.length < 3) {
            text.sendList(sender, "settings-help");
            return true;
        }
        String value = arguments[2];
        if (setting.equals("availability") || setting.equals("master") || setting.equals("window")) {
            OverrideState state = parseState(value);
            if (state == null) {
                text.send(sender, "invalid-setting-value", "value", value);
                return true;
            }
            if (setting.equals("window")) {
                runtimeSettings.setGlobalWindow(state);
            } else {
                runtimeSettings.setGlobalState(state);
            }
        } else {
            Integer parsed = parseSettingNumber(value, setting.equals("limit") ? 0 : 1);
            if (parsed == null) {
                text.send(sender, "invalid-setting-value", "value", value);
                return true;
            }
            switch (setting) {
                case "start" -> runtimeSettings.setGlobalStartDay(parsed);
                case "end" -> runtimeSettings.setGlobalEndDay(parsed);
                case "limit" -> runtimeSettings.setGlobalLimit(parsed);
                default -> {
                    return true;
                }
            }
        }
        text.send(sender, "settings-updated", "setting", "global " + setting);
        return true;
    }

    private boolean configureWorld(CommandSender sender, String[] arguments) {
        if (!hasPermission(sender, "plexondailyrewards.settings.world")) {
            return true;
        }
        if (arguments.length < 4) {
            text.sendList(sender, "settings-help");
            return true;
        }
        org.bukkit.World world = Bukkit.getWorld(arguments[2]);
        if (world == null) {
            text.send(sender, "invalid-world", "world", arguments[2]);
            return true;
        }
        OverrideState state = parseState(arguments[3]);
        if (state == null) {
            text.send(sender, "invalid-setting-value", "value", arguments[3]);
            return true;
        }
        runtimeSettings.setWorld(world.getName(), state);
        text.send(sender, "settings-updated", "setting", "world " + world.getName());
        return true;
    }

    private boolean configureTier(CommandSender sender, String[] arguments) {
        if (!hasPermission(sender, "plexondailyrewards.settings.tier")) {
            return true;
        }
        if (arguments.length < 4) {
            text.sendList(sender, "settings-help");
            return true;
        }
        TierDefinition tier = config.tier(arguments[2]);
        if (tier == null) {
            text.send(sender, "invalid-tier", "tier", arguments[2]);
            return true;
        }
        String property;
        String raw;
        if (arguments.length == 4) {
            property = "state";
            raw = arguments[3];
        } else {
            property = arguments[3].toLowerCase(Locale.ROOT);
            raw = arguments[4];
        }
        if (property.equals("state") || property.equals("window")) {
            OverrideState state = parseState(raw);
            if (state == null) {
                text.send(sender, "invalid-setting-value", "value", raw);
                return true;
            }
            if (property.equals("state")) {
                runtimeSettings.setTierState(tier.id(), state);
            } else {
                runtimeSettings.setTierWindow(tier.id(), state);
            }
        } else if (List.of("start", "end", "limit").contains(property)) {
            Integer value = parseSettingNumber(raw, property.equals("limit") ? 0 : 1);
            if (value == null) {
                text.send(sender, "invalid-setting-value", "value", raw);
                return true;
            }
            switch (property) {
                case "start" -> runtimeSettings.setTierStartDay(tier.id(), value);
                case "end" -> runtimeSettings.setTierEndDay(tier.id(), value);
                case "limit" -> runtimeSettings.setTierLimit(tier.id(), value);
                default -> {
                }
            }
        } else {
            text.sendList(sender, "settings-help");
            return true;
        }
        text.send(sender, "settings-updated", "setting", "tier " + tier.id() + " " + property);
        return true;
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
                        "<gray>Availability gate: <white><availability></white> <dark_gray>(<availability_reason>)",
                        "<gray>Month: <white><month_day>/<month_days></white> | Claims: <white><monthly_claims>/<monthly_claim_limit>",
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
                "custom_placeholders", Integer.toString(text.customPlaceholderCount()),
                "world_overrides", Integer.toString(runtimeSettings.snapshot().worlds().size()),
                "tier_overrides", Integer.toString(runtimeSettings.snapshot().tiers().size())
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
                        "<gray>Live overrides: <white><world_overrides></white> world / <white><tier_overrides></white> tier",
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
                    "calendar",
                    "claim",
                    "claimall",
                    "status",
                    "placeholders",
                    "info",
                    "help"
            ));
            if (sender.hasPermission("plexondailyrewards.settings")
                    || sender.hasPermission("plexondailyrewards.settings.global")
                    || sender.hasPermission("plexondailyrewards.settings.world")
                    || sender.hasPermission("plexondailyrewards.settings.tier")) {
                commands.add("settings");
            }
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
                && List.of("claim", "status", "preview", "placeholders", "calendar").contains(subcommand)) {
            return filter(new ArrayList<>(config.tiersById().keySet()), arguments[1]);
        }
        if (subcommand.equals("settings")) {
            return completeSettings(arguments);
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

    private List<String> completeSettings(String[] arguments) {
        if (arguments.length == 2) {
            return filter(
                    List.of("availability", "window", "start", "end", "limit", "world", "tier"),
                    arguments[1]
            );
        }
        String scope = arguments[1].toLowerCase(Locale.ROOT);
        if (arguments.length == 3 && scope.equals("world")) {
            return filter(Bukkit.getWorlds().stream().map(org.bukkit.World::getName).toList(), arguments[2]);
        }
        if (arguments.length == 3 && scope.equals("tier")) {
            return filter(new ArrayList<>(config.tiersById().keySet()), arguments[2]);
        }
        if (arguments.length == 3
                && (scope.equals("availability") || scope.equals("window"))) {
            return filter(List.of("on", "off", "inherit"), arguments[2]);
        }
        if (arguments.length == 3 && List.of("start", "end", "limit").contains(scope)) {
            return filter(List.of("inherit"), arguments[2]);
        }
        if (arguments.length == 4 && scope.equals("world")) {
            return filter(List.of("allow", "deny", "inherit"), arguments[3]);
        }
        if (arguments.length == 4 && scope.equals("tier")) {
            return filter(List.of("enable", "disable", "inherit", "window", "start", "end", "limit"),
                    arguments[3]);
        }
        if (arguments.length == 5 && scope.equals("tier")) {
            String property = arguments[3].toLowerCase(Locale.ROOT);
            if (property.equals("window")) {
                return filter(List.of("on", "off", "inherit"), arguments[4]);
            }
            if (List.of("start", "end", "limit").contains(property)) {
                return filter(List.of("inherit"), arguments[4]);
            }
        }
        return List.of();
    }

    private static OverrideState parseState(String input) {
        return switch (input.toLowerCase(Locale.ROOT)) {
            case "inherit", "default", "reset" -> OverrideState.INHERIT;
            case "on", "enable", "enabled", "allow", "allowed", "true" -> OverrideState.ENABLED;
            case "off", "disable", "disabled", "deny", "denied", "false" -> OverrideState.DISABLED;
            default -> null;
        };
    }

    private static Integer parseSettingNumber(String input, int minimum) {
        if (input.equalsIgnoreCase("inherit")
                || input.equalsIgnoreCase("default")
                || input.equalsIgnoreCase("reset")) {
            return -1;
        }
        try {
            int value = Integer.parseInt(input);
            return value >= minimum && value <= 31 ? value : null;
        } catch (NumberFormatException exception) {
            return null;
        }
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
