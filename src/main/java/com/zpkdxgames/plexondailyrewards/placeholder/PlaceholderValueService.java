package com.zpkdxgames.plexondailyrewards.placeholder;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.integration.GroupResolver;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.ClaimProgress;
import com.zpkdxgames.plexondailyrewards.model.AvailabilityResult;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import com.zpkdxgames.plexondailyrewards.service.ClaimService;
import com.zpkdxgames.plexondailyrewards.service.DailyClock;
import com.zpkdxgames.plexondailyrewards.service.TierResolver;
import com.zpkdxgames.plexondailyrewards.storage.ClaimDataStore;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlaceholderValueService {
    private static final List<String> TIER_FIELDS = List.of(
            "last_claimed_day",
            "availability_reason",
            "monthly_claim_limit",
            "monthly_claims_left",
            "tier_availability",
            "monthly_claims",
            "window_enabled",
            "window_start",
            "window_end",
            "world_claims",
            "availability",
            "month_days",
            "month_day",
            "time_until_reset",
            "available_tiers",
            "eligible_tiers",
            "claimed_today",
            "online_players",
            "max_players",
            "player_display_name",
            "player_name",
            "player_uuid",
            "uuid",
            "total_claims",
            "cycle_days",
            "next_day",
            "reset_hour",
            "reset_time",
            "tier_display",
            "tier_name",
            "tier_id",
            "available",
            "timezone",
            "pending",
            "status",
            "streak",
            "records",
            "world",
            "group",
            "player",
            "tier",
            "day"
    );

    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final TextService text;
    private final GroupResolver groups;
    private final TierResolver tiers;
    private final ClaimService claims;
    private final ClaimDataStore storage;
    private final DailyClock clock;
    private final Map<CacheKey, CachedValues> cache = new ConcurrentHashMap<>();

    public PlaceholderValueService(
            PlexonDailyRewardsPlugin plugin,
            ConfigManager config,
            TextService text,
            GroupResolver groups,
            TierResolver tiers,
            ClaimService claims,
            ClaimDataStore storage,
            DailyClock clock
    ) {
        this.plugin = plugin;
        this.config = config;
        this.text = text;
        this.groups = groups;
        this.tiers = tiers;
        this.claims = claims;
        this.storage = storage;
        this.clock = clock;
    }

    public Map<String, String> values(Player player, TierDefinition requestedTier) {
        TierDefinition tier = requestedTier == null ? tiers.highestTier(player) : requestedTier;
        String tierId = tier == null ? "" : tier.id();
        CacheKey key = new CacheKey(player.getUniqueId(), tierId);
        long now = System.nanoTime();
        long cacheMillis = Math.max(
                0,
                Math.min(5000, config.longValue("text.placeholderapi.cache-milliseconds", 500))
        );
        if (cacheMillis > 0) {
            CachedValues cached = cache.get(key);
            if (cached != null && cached.expiresAtNanos() > now) {
                return cached.values();
            }
        }

        Map<String, String> computed = Map.copyOf(compute(player, tier));
        if (cacheMillis > 0) {
            cache.put(
                    key,
                    new CachedValues(
                            computed,
                            now + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(cacheMillis)
                    )
            );
        }
        return computed;
    }

    public String resolve(Player player, String parameters) {
        if (!config.bool("text.placeholderapi.enabled", true)
                || parameters == null
                || parameters.isBlank()) {
            return null;
        }
        String normalized = parameters.toLowerCase(Locale.ROOT);
        if (normalized.equals("version")) {
            return plugin.getPluginMeta().getVersion();
        }
        if (normalized.equals("records")) {
            return Integer.toString(storage.size());
        }
        if (normalized.startsWith("custom_")) {
            return resolveCustom(player, normalized.substring("custom_".length()));
        }
        if (player == null) {
            return null;
        }

        String field = normalized;
        TierDefinition tier = null;
        for (String candidate : TIER_FIELDS) {
            String prefix = candidate + "_";
            if (!normalized.startsWith(prefix)) {
                continue;
            }
            TierDefinition requested = config.tier(normalized.substring(prefix.length()));
            if (requested != null) {
                field = candidate;
                tier = requested;
                break;
            }
        }
        Map<String, String> values = values(player, tier);
        return values.get(field);
    }

    private String resolveCustom(Player player, String requestedKey) {
        TierDefinition tier = null;
        String key = requestedKey;
        if (player != null) {
            for (TierDefinition candidate : config.tiersById().values().stream()
                    .sorted((left, right) -> Integer.compare(
                            right.id().length(),
                            left.id().length()
                    ))
                    .toList()) {
                String suffix = "_" + candidate.id();
                if (requestedKey.endsWith(suffix)) {
                    String candidateKey = requestedKey.substring(
                            0,
                            requestedKey.length() - suffix.length()
                    );
                    if (candidate.placeholders().containsKey(candidateKey)) {
                        tier = candidate;
                        key = candidateKey;
                        break;
                    }
                }
            }
        }

        String configured = tier == null
                ? config.customPlaceholders().get(key)
                : tier.placeholders().get(key);
        if (configured == null && player != null) {
            TierDefinition highest = tiers.highestTier(player);
            if (highest != null) {
                configured = highest.placeholders().get(key);
                tier = configured == null ? null : highest;
            }
        }
        if (configured == null) {
            return null;
        }

        Map<String, String> parsed = new LinkedHashMap<>();
        if (tier != null) {
            parsed.putAll(tier.placeholders());
            parsed.put("tier_display", tier.displayName());
        }
        return text.plainFragment(
                configured,
                player,
                player == null ? Map.of() : values(player, tier),
                Map.copyOf(parsed)
        );
    }

    public List<String> supportedPlaceholderNames() {
        return TIER_FIELDS.stream()
                .map(name -> "%plexondailyrewards_" + name + "%")
                .toList();
    }

    public void invalidate(UUID playerId) {
        cache.keySet().removeIf(key -> key.playerId().equals(playerId));
    }

    public void clear() {
        cache.clear();
    }

    private Map<String, String> compute(Player player, TierDefinition tier) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("player", player.getName());
        values.put("player_name", player.getName());
        values.put("player_display_name", text.plain(player.displayName()));
        values.put("player_uuid", player.getUniqueId().toString());
        values.put("uuid", player.getUniqueId().toString());
        values.put("world", player.getWorld().getName());
        values.put("group", groups.resolve(player));
        values.put("online_players", Integer.toString(plugin.getServer().getOnlinePlayers().size()));
        values.put("max_players", Integer.toString(plugin.getServer().getMaxPlayers()));
        values.put("records", Integer.toString(storage.size()));

        List<TierDefinition> eligible = tiers.eligibleTiers(player);
        values.put(
                "eligible_tiers",
                eligible.isEmpty()
                        ? config.string("text.placeholders.empty-value", "none")
                        : eligible.stream().map(TierDefinition::id).collect(java.util.stream.Collectors.joining(", "))
        );
        String availableTiers = eligible.stream()
                .filter(candidate -> {
                    int nextDay = claims.nextClaimDay(player, candidate);
                    return !claims.claimedToday(player, candidate)
                            && claims.availability(player, candidate).available()
                            && candidate.reward(nextDay) != null
                            && !claims.isPending(player, candidate);
                })
                .map(TierDefinition::id)
                .collect(java.util.stream.Collectors.joining(", "));
        values.put(
                "available_tiers",
                availableTiers.isEmpty()
                        ? config.string("text.placeholders.empty-value", "none")
                        : availableTiers
        );

        if (tier == null) {
            putEmptyTierValues(values);
            return values;
        }

        ClaimProgress progress = claims.progress(player, tier);
        int nextDay = claims.nextClaimDay(player, tier);
        boolean claimedToday = claims.claimedToday(player, tier);
        boolean pending = claims.isPending(player, tier);
        boolean eligibleForTier = tiers.isEligible(player, tier);
        boolean cycleComplete = tier.reward(nextDay) == null;
        AvailabilityResult availability = claims.availability(player, tier);
        boolean available = eligibleForTier
                && availability.available()
                && !claimedToday
                && !pending
                && !cycleComplete;

        values.put("tier", tier.id());
        values.put("tier_id", tier.id());
        values.put("tier_name", text.plainFragment(tier.displayName()));
        values.put("tier_display", text.plainFragment(tier.displayName()));
        values.put("day", Integer.toString(nextDay));
        values.put("next_day", Integer.toString(nextDay));
        values.put("cycle_days", Integer.toString(tier.cycleLength()));
        values.put("last_claimed_day", Integer.toString(progress.lastClaimedDay()));
        values.put("streak", Integer.toString(progress.streak()));
        values.put("total_claims", Long.toString(progress.totalClaims()));
        values.put("claimed_today", booleanValue(claimedToday));
        values.put("available", booleanValue(available));
        values.put("pending", booleanValue(pending));
        values.put("availability", booleanValue(availability.available()));
        values.put(
                "availability_reason",
                availability.reason().name().toLowerCase(Locale.ROOT)
        );
        values.put("world_claims", booleanValue(availability.worldAllowed()));
        values.put("tier_availability", booleanValue(availability.tierAllowed()));
        values.put("month_day", Integer.toString(availability.rewardDate().getDayOfMonth()));
        values.put(
                "month_days",
                Integer.toString(java.time.YearMonth.from(availability.rewardDate()).lengthOfMonth())
        );
        values.put("monthly_claims", Integer.toString(availability.claimsThisMonth()));
        values.put("monthly_claim_limit", Integer.toString(availability.monthlyClaimLimit()));
        values.put("monthly_claims_left", Integer.toString(availability.claimsRemaining()));
        values.put("window_enabled", booleanValue(availability.monthlyWindowEnabled()));
        values.put("window_start", Integer.toString(availability.windowStartDay()));
        values.put("window_end", Integer.toString(availability.windowEndDay()));
        values.put(
                "status",
                cycleComplete
                        ? "complete"
                        : pending
                        ? "pending"
                        : claimedToday
                        ? "claimed"
                        : available
                        ? "available"
                        : !availability.available()
                        ? availability.reason().name().toLowerCase(Locale.ROOT)
                        : "ineligible"
        );
        values.put("timezone", tier.calendar().zoneId().getId());
        values.put("reset_hour", Integer.toString(tier.calendar().resetHour()));

        ZonedDateTime nextReset = clock.nextReset(tier.calendar());
        values.put("reset_time", formatResetTime(nextReset));
        values.put("time_until_reset", formatDuration(clock.millisUntilReset(tier.calendar())));
        return values;
    }

    private void putEmptyTierValues(Map<String, String> values) {
        String empty = config.string("text.placeholders.empty-value", "none");
        for (String key : List.of(
                "tier",
                "tier_id",
                "tier_name",
                "tier_display",
                "day",
                "next_day",
                "cycle_days",
                "last_claimed_day",
                "streak",
                "total_claims",
                "claimed_today",
                "available",
                "pending",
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
                "status",
                "timezone",
                "reset_hour",
                "reset_time",
                "time_until_reset"
        )) {
            values.put(key, empty);
        }
    }

    private String booleanValue(boolean value) {
        return config.string(
                value ? "text.placeholders.boolean-true" : "text.placeholders.boolean-false",
                value ? "yes" : "no"
        );
    }

    private String formatResetTime(ZonedDateTime reset) {
        String pattern = config.string(
                "text.placeholders.reset-time-format",
                "yyyy-MM-dd HH:mm z"
        );
        try {
            return DateTimeFormatter.ofPattern(pattern, Locale.ROOT).format(reset);
        } catch (IllegalArgumentException exception) {
            return DateTimeFormatter.ISO_ZONED_DATE_TIME.format(reset);
        }
    }

    private String formatDuration(long milliseconds) {
        Duration duration = Duration.ofMillis(Math.max(0, milliseconds));
        long days = duration.toDays();
        long hours = duration.toHoursPart();
        long minutes = duration.toMinutesPart();
        long seconds = duration.toSecondsPart();
        return config.string(
                        "text.placeholders.duration-format",
                        "{hours}h {minutes}m {seconds}s"
                )
                .replace("{days}", Long.toString(days))
                .replace("{hours}", Long.toString(hours + days * 24))
                .replace("{clock_hours}", Long.toString(hours))
                .replace("{minutes}", Long.toString(minutes))
                .replace("{seconds}", Long.toString(seconds));
    }

    private record CacheKey(UUID playerId, String tierId) {
    }

    private record CachedValues(Map<String, String> values, long expiresAtNanos) {
    }
}
