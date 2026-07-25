package com.zpkdxgames.plexondailyrewards.config;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.model.CalendarSettings;
import com.zpkdxgames.plexondailyrewards.model.IconDefinition;
import com.zpkdxgames.plexondailyrewards.model.OverrideState;
import com.zpkdxgames.plexondailyrewards.model.RewardDefinition;
import com.zpkdxgames.plexondailyrewards.model.TierAvailabilitySettings;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;

import java.io.File;
import java.io.IOException;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

public final class ConfigManager {
    private static final Pattern TIER_ID = Pattern.compile("[a-z0-9_-]{1,48}");
    private static final Pattern PLACEHOLDER_ID = Pattern.compile("[a-z0-9_-]{1,48}");
    private static final List<String> BUNDLED_TIERS = List.of("default", "vip", "premium");
    private static final Set<String> RESERVED_PLACEHOLDERS = Set.of(
            "prefix",
            "plugin",
            "version",
            "author",
            "github",
            "player",
            "player_name",
            "player_display_name",
            "player_uuid",
            "uuid",
            "world",
            "group",
            "online_players",
            "max_players",
            "tier",
            "tier_id",
            "tier_name",
            "tier_display",
            "eligible_tiers",
            "available_tiers",
            "day",
            "next_day",
            "cycle_days",
            "last_claimed_day",
            "streak",
            "total_claims",
            "claimed_today",
            "available",
            "pending",
            "status",
            "timezone",
            "reset_hour",
            "reset_time",
            "time_until_reset",
            "records",
            "availability",
            "availability_reason",
            "world_claims",
            "tier_availability",
            "month_day",
            "month_days",
            "monthly_claims",
            "monthly_claim_limit",
            "monthly_claims_left",
            "window_enabled",
            "window_start",
            "window_end",
            "page",
            "pages"
    );

    private final PlexonDailyRewardsPlugin plugin;
    private volatile FileConfiguration root = new YamlConfiguration();
    private volatile Map<String, TierDefinition> tiers = Map.of();
    private volatile Map<String, String> customPlaceholders = Map.of();

    public ConfigManager(PlexonDailyRewardsPlugin plugin) {
        this.plugin = plugin;
    }

    public void ensureBundledDefaults() {
        if (!new File(plugin.getDataFolder(), "config.yml").isFile()) {
            plugin.saveResource("config.yml", false);
        }
        for (String tier : BUNDLED_TIERS) {
            String path = "tiers/" + tier + "/config.yml";
            if (!new File(plugin.getDataFolder(), path).isFile()) {
                plugin.saveResource(path, false);
            }
        }
    }

    public synchronized boolean reload() {
        try {
            FileConfiguration nextRoot = loadYaml(new File(plugin.getDataFolder(), "config.yml"));
            validateRoot(nextRoot);
            Map<String, String> nextCustomPlaceholders =
                    parseCustomPlaceholders(nextRoot, "text.custom-placeholders", "root config");
            Map<String, TierDefinition> nextTiers = loadTiers(nextRoot);
            if (nextTiers.isEmpty()) {
                throw new IllegalArgumentException("No enabled, valid tiers were found in the tiers folder");
            }
            root = nextRoot;
            tiers = Map.copyOf(nextTiers);
            customPlaceholders = nextCustomPlaceholders;
            return true;
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException exception) {
            plugin.getLogger().severe("Could not load Plexon DailyRewards configuration: " + exception.getMessage());
            return false;
        }
    }

    public FileConfiguration root() {
        return root;
    }

    public Map<String, TierDefinition> tiersById() {
        return tiers;
    }

    public List<TierDefinition> tiersByPriority() {
        return tiers.values().stream()
                .sorted(Comparator.comparingInt(TierDefinition::priority).reversed()
                        .thenComparing(TierDefinition::id))
                .toList();
    }

    public TierDefinition tier(String id) {
        if (id == null) {
            return null;
        }
        return tiers.get(id.toLowerCase(Locale.ROOT));
    }

    public String string(String path, String fallback) {
        return root.getString(path, fallback);
    }

    public int integer(String path, int fallback) {
        return root.getInt(path, fallback);
    }

    public long longValue(String path, long fallback) {
        return root.getLong(path, fallback);
    }

    public boolean bool(String path, boolean fallback) {
        return root.getBoolean(path, fallback);
    }

    public List<Integer> integerList(String path) {
        return List.copyOf(root.getIntegerList(path));
    }

    public List<String> stringList(String path) {
        return List.copyOf(root.getStringList(path));
    }

    public IconDefinition rootIcon(String path) {
        ConfigurationSection section = root.getConfigurationSection(path);
        if (section == null) {
            return new IconDefinition("BARRIER", 1, "", "", "<red>Missing icon", List.of(), null, false);
        }
        return parseIcon(section);
    }

    public Map<String, String> customPlaceholders() {
        return customPlaceholders;
    }

    public boolean configuredWorldAllowed(String worldName) {
        boolean fallback = root.getBoolean("availability.worlds.default-available", true);
        ConfigurationSection section = root.getConfigurationSection("availability.worlds.overrides");
        if (section == null || worldName == null) {
            return fallback;
        }
        String world = worldName.toLowerCase(Locale.ROOT);
        String bestMatch = null;
        int bestLength = -1;
        for (String configured : section.getKeys(false)) {
            String pattern = configured.toLowerCase(Locale.ROOT);
            if (pattern.equals(world)) {
                return section.getBoolean(configured, fallback);
            }
            boolean matches = pattern.equals("*")
                    || (pattern.endsWith("*")
                    && world.startsWith(pattern.substring(0, pattern.length() - 1)));
            if (matches && pattern.length() > bestLength) {
                bestMatch = configured;
                bestLength = pattern.length();
            }
        }
        return bestMatch == null ? fallback : section.getBoolean(bestMatch, fallback);
    }

    private Map<String, TierDefinition> loadTiers(FileConfiguration nextRoot)
            throws IOException, InvalidConfigurationException {
        File tierRoot = new File(plugin.getDataFolder(), "tiers");
        File[] directories = tierRoot.listFiles(File::isDirectory);
        if (directories == null) {
            throw new IllegalArgumentException("The tiers folder does not exist or cannot be read");
        }
        java.util.Arrays.sort(directories, Comparator.comparing(File::getName));

        Map<String, TierDefinition> loaded = new LinkedHashMap<>();
        for (File directory : directories) {
            String id = directory.getName().toLowerCase(Locale.ROOT);
            if (!TIER_ID.matcher(id).matches()) {
                plugin.getLogger().warning("Skipping tier folder with invalid ID: " + directory.getName());
                continue;
            }
            File file = new File(directory, "config.yml");
            if (!file.isFile()) {
                plugin.getLogger().warning("Skipping tier '" + id + "': config.yml is missing");
                continue;
            }
            FileConfiguration tierConfig = loadYaml(file);
            if (!tierConfig.getBoolean("enabled", true)) {
                continue;
            }
            TierDefinition definition = parseTier(id, tierConfig, nextRoot);
            loaded.put(id, definition);
        }
        return loaded;
    }

    private TierDefinition parseTier(String id, FileConfiguration config, FileConfiguration nextRoot) {
        String displayName = config.getString("display-name", "<white>" + id);
        int priority = config.getInt("priority", 0);
        String permission = config.getString("eligibility.permission", "");
        List<String> groups = config.getStringList("eligibility.groups");
        List<String> worlds = config.getStringList("eligibility.worlds");
        String windowMode = config.getString(
                "availability.monthly-window.mode",
                "INHERIT"
        ).toUpperCase(Locale.ROOT);
        if (!List.of("INHERIT", "ENABLED", "DISABLED").contains(windowMode)) {
            throw new IllegalArgumentException(
                    "Tier '" + id + "' has invalid availability.monthly-window.mode"
            );
        }
        int tierStartDay = config.getInt("availability.monthly-window.start-day", -1);
        int tierEndDay = config.getInt("availability.monthly-window.end-day", -1);
        int tierLimit = config.getInt("availability.monthly-claim-limit", -1);
        validateOptionalDay(tierStartDay, "Tier '" + id + "' monthly start-day");
        validateOptionalDay(tierEndDay, "Tier '" + id + "' monthly end-day");
        if (tierLimit < -1 || tierLimit > 31) {
            throw new IllegalArgumentException(
                    "Tier '" + id + "' monthly-claim-limit must be -1 through 31"
            );
        }
        TierAvailabilitySettings availability = new TierAvailabilitySettings(
                config.getBoolean("availability.enabled", true),
                OverrideState.parse(windowMode),
                tierStartDay,
                tierEndDay,
                tierLimit
        );

        String configuredZone = config.getString("calendar.timezone", "").trim();
        String zoneName = configuredZone.isEmpty()
                ? nextRoot.getString("settings.timezone", "UTC")
                : configuredZone;
        ZoneId zoneId;
        try {
            zoneId = ZoneId.of(zoneName);
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Tier '" + id + "' has invalid timezone '" + zoneName + "'");
        }
        int configuredResetHour = config.getInt("calendar.reset-hour", -1);
        int resetHour = configuredResetHour < 0
                ? nextRoot.getInt("settings.reset-hour", 0)
                : configuredResetHour;
        CalendarSettings calendar = new CalendarSettings(
                zoneId,
                resetHour,
                config.getBoolean("calendar.reset-on-missed-day", false),
                config.getBoolean("calendar.cycle-after-last-day", true)
        );

        String inventoryTitle = config.getString(
                "gui.title",
                "<dark_gray>Daily Rewards <gray>• <white>" + id
        );
        ConfigurationSection menuIconSection = requireSection(config, "gui.menu-icon", id);
        IconDefinition menuIcon = parseIcon(menuIconSection);
        Map<String, String> customPlaceholders =
                parseCustomPlaceholders(config, "placeholders", "tier '" + id + "'");
        Map<String, String> combinedPlaceholders = new LinkedHashMap<>(
                parseCustomPlaceholders(nextRoot, "text.custom-placeholders", "root config")
        );
        combinedPlaceholders.putAll(customPlaceholders);
        validatePlaceholderCycles(combinedPlaceholders, "tier '" + id + "'");

        ConfigurationSection rewardsSection = requireSection(config, "rewards", id);
        NavigableMap<Integer, RewardDefinition> rewards = new TreeMap<>();
        for (String key : rewardsSection.getKeys(false)) {
            int day;
            try {
                day = Integer.parseInt(key);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Tier '" + id + "' has non-numeric reward day '" + key + "'");
            }
            ConfigurationSection rewardSection = rewardsSection.getConfigurationSection(key);
            if (rewardSection == null) {
                throw new IllegalArgumentException("Tier '" + id + "' reward day " + day + " is not a section");
            }
            RewardDefinition reward = parseReward(id, day, rewardSection);
            if (rewards.put(day, reward) != null) {
                throw new IllegalArgumentException("Tier '" + id + "' defines day " + day + " more than once");
            }
        }
        if (rewards.isEmpty()) {
            throw new IllegalArgumentException("Tier '" + id + "' contains no rewards");
        }
        for (int expected = 1; expected <= rewards.lastKey(); expected++) {
            if (!rewards.containsKey(expected)) {
                throw new IllegalArgumentException("Tier '" + id + "' is missing reward day " + expected);
            }
        }

        return new TierDefinition(
                id,
                true,
                priority,
                displayName,
                permission,
                groups,
                worlds,
                availability,
                calendar,
                inventoryTitle,
                menuIcon,
                customPlaceholders,
                rewards
        );
    }

    private RewardDefinition parseReward(String tierId, int day, ConfigurationSection section) {
        IconDefinition icon = parseIcon(requireSection(section, "icon", tierId + " day " + day));
        List<IconDefinition> items = new ArrayList<>();
        for (Map<?, ?> itemMap : section.getMapList("items")) {
            items.add(parseIcon(itemMap));
        }
        int points = section.getInt("experience.points", 0);
        int levels = section.getInt("experience.levels", 0);
        return new RewardDefinition(
                day,
                icon,
                items,
                points,
                levels,
                section.getStringList("commands"),
                section.getString("claim-message", ""),
                section.getString("sound", "")
        );
    }

    private IconDefinition parseIcon(ConfigurationSection section) {
        String material = validateMaterial(section.getString("material", "STONE"));
        return new IconDefinition(
                material,
                section.getInt("amount", 1),
                section.getString("texture", ""),
                section.getString("profile-name", ""),
                section.getString("name", ""),
                section.getStringList("lore"),
                section.contains("custom-model-data") ? section.getInt("custom-model-data") : null,
                section.getBoolean("glow", false)
        );
    }

    private IconDefinition parseIcon(Map<?, ?> map) {
        String material = validateMaterial(stringValue(map.get("material"), "STONE"));
        Object loreValue = map.get("lore");
        List<String> lore = loreValue instanceof List<?> list
                ? list.stream().map(String::valueOf).toList()
                : List.of();
        return new IconDefinition(
                material,
                intValue(map.get("amount"), 1),
                stringValue(map.get("texture"), ""),
                stringValue(map.get("profile-name"), ""),
                stringValue(map.get("name"), ""),
                lore,
                map.containsKey("custom-model-data") ? intValue(map.get("custom-model-data"), 0) : null,
                booleanValue(map.get("glow"), false)
        );
    }

    private String validateMaterial(String value) {
        String normalized = value == null ? "STONE" : value.trim().toUpperCase(Locale.ROOT);
        if (Material.matchMaterial(normalized) == null) {
            throw new IllegalArgumentException("Unknown material '" + value + "'");
        }
        return normalized;
    }

    private void validateRoot(FileConfiguration candidate) {
        int version = candidate.getInt("config-version", -1);
        if (version < 1 || version > 3) {
            throw new IllegalArgumentException(
                    "Unsupported config-version " + version + " (expected 1, 2, or 3)"
            );
        }
        try {
            ZoneId.of(candidate.getString("settings.timezone", "UTC"));
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("settings.timezone is not a valid ZoneId");
        }
        int resetHour = candidate.getInt("settings.reset-hour", 0);
        if (resetHour < 0 || resetHour > 23) {
            throw new IllegalArgumentException("settings.reset-hour must be between 0 and 23");
        }
        int rows = candidate.getInt("gui.rows", 6);
        if (rows < 1 || rows > 6) {
            throw new IllegalArgumentException("gui.rows must be between 1 and 6");
        }
        int size = rows * 9;
        List<Integer> slots = candidate.getIntegerList("gui.day-slots");
        if (slots.isEmpty() || slots.stream().anyMatch(slot -> slot < 0 || slot >= size)) {
            throw new IllegalArgumentException("gui.day-slots contains no slots or a slot outside the GUI");
        }
        String mode = candidate.getString("tier-selection.mode", "GROUP").toUpperCase(Locale.ROOT);
        if (!List.of("GROUP", "PERMISSION", "WORLD", "GROUP_OR_WORLD", "GROUP_AND_WORLD").contains(mode)) {
            throw new IllegalArgumentException("Unknown tier-selection.mode '" + mode + "'");
        }
        String access = candidate.getString("tier-selection.access-mode", "HIGHEST_ONLY")
                .toUpperCase(Locale.ROOT);
        if (!List.of("HIGHEST_ONLY", "ALL_ELIGIBLE").contains(access)) {
            throw new IllegalArgumentException("Unknown tier-selection.access-mode '" + access + "'");
        }
        validateDay(candidate, "availability.monthly-window.start-day", 1);
        validateDay(candidate, "availability.monthly-window.end-day", 31);
        if (candidate.getInt("availability.monthly-window.start-day", 1)
                > candidate.getInt("availability.monthly-window.end-day", 31)) {
            throw new IllegalArgumentException(
                    "availability.monthly-window.start-day cannot be after end-day"
            );
        }
        int monthlyLimit = candidate.getInt("availability.monthly-claim-limit", 0);
        if (monthlyLimit < 0 || monthlyLimit > 31) {
            throw new IllegalArgumentException(
                    "availability.monthly-claim-limit must be between 0 and 31"
            );
        }
        Map<String, String> customPlaceholders =
                parseCustomPlaceholders(candidate, "text.custom-placeholders", "root config");
        validatePlaceholderCycles(customPlaceholders, "root config");
    }

    private static void validateDay(ConfigurationSection configuration, String path, int fallback) {
        int value = configuration.getInt(path, fallback);
        if (value < 1 || value > 31) {
            throw new IllegalArgumentException(path + " must be between 1 and 31");
        }
    }

    private static void validateOptionalDay(int value, String name) {
        if (value != -1 && (value < 1 || value > 31)) {
            throw new IllegalArgumentException(name + " must be -1 or between 1 and 31");
        }
    }

    private Map<String, String> parseCustomPlaceholders(
            ConfigurationSection configuration,
            String path,
            String owner
    ) {
        ConfigurationSection section = configuration.getConfigurationSection(path);
        if (section == null) {
            return Map.of();
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (String configuredKey : section.getKeys(false)) {
            String key = configuredKey.toLowerCase(Locale.ROOT);
            if (!configuredKey.equals(key) || !PLACEHOLDER_ID.matcher(key).matches()) {
                throw new IllegalArgumentException(
                        owner + " has invalid custom placeholder name '" + configuredKey + "'"
                );
            }
            if (RESERVED_PLACEHOLDERS.contains(key) || StandardTags.defaults().has(key)) {
                throw new IllegalArgumentException(
                        owner + " custom placeholder '" + key + "' uses a reserved MiniMessage tag"
                );
            }
            if (!section.isString(configuredKey)) {
                throw new IllegalArgumentException(
                        owner + " custom placeholder '" + key + "' must be a string"
                );
            }
            values.put(key, section.getString(configuredKey, ""));
        }
        return Map.copyOf(values);
    }

    private static void validatePlaceholderCycles(Map<String, String> placeholders, String owner) {
        for (String key : placeholders.keySet()) {
            detectPlaceholderCycle(key, placeholders, new java.util.LinkedHashSet<>(), owner);
        }
    }

    private static void detectPlaceholderCycle(
            String key,
            Map<String, String> placeholders,
            java.util.LinkedHashSet<String> path,
            String owner
    ) {
        if (!path.add(key)) {
            throw new IllegalArgumentException(
                    owner + " contains a custom-placeholder cycle: "
                            + String.join(" -> ", path) + " -> " + key
            );
        }
        String value = placeholders.getOrDefault(key, "");
        java.util.regex.Matcher matcher =
                Pattern.compile("<([a-z0-9_-]{1,48})(?::[^>]*)?>").matcher(value.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String dependency = matcher.group(1);
            if (placeholders.containsKey(dependency)) {
                detectPlaceholderCycle(
                        dependency,
                        placeholders,
                        new java.util.LinkedHashSet<>(path),
                        owner
                );
            }
        }
    }

    private static ConfigurationSection requireSection(
            ConfigurationSection parent,
            String path,
            String owner
    ) {
        ConfigurationSection section = parent.getConfigurationSection(path);
        if (section == null) {
            throw new IllegalArgumentException("Missing section '" + path + "' in " + owner);
        }
        return section;
    }

    private static FileConfiguration loadYaml(File file)
            throws IOException, InvalidConfigurationException {
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.load(file);
        return configuration;
    }

    private static String stringValue(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static int intValue(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return value == null ? fallback : Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static boolean booleanValue(Object value, boolean fallback) {
        return value == null ? fallback : Boolean.parseBoolean(String.valueOf(value));
    }
}
