package com.zpkdxgames.plexondailyrewards.service;

import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.integration.GroupResolver;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TierResolver {
    private final ConfigManager config;
    private final GroupResolver groups;

    public TierResolver(ConfigManager config, GroupResolver groups) {
        this.config = config;
        this.groups = groups;
    }

    public List<TierDefinition> eligibleTiers(Player player) {
        String mode = config.string("tier-selection.mode", "GROUP").toUpperCase(Locale.ROOT);
        String group = mode.equals("PERMISSION") || mode.equals("WORLD")
                ? ""
                : groups.resolve(player);
        String world = player.getWorld().getName().toLowerCase(Locale.ROOT);

        List<TierDefinition> eligible = new ArrayList<>();
        for (TierDefinition tier : config.tiersByPriority()) {
            if (matches(player, tier, mode, group, world)) {
                eligible.add(tier);
            }
        }

        if (eligible.isEmpty()) {
            TierDefinition fallback = config.tier(config.string("tier-selection.fallback-tier", "default"));
            if (fallback != null && explicitPermissionAllows(player, fallback)) {
                eligible.add(fallback);
            }
        }
        if (eligible.size() > 1 && config.string(
                "tier-selection.access-mode",
                "HIGHEST_ONLY"
        ).equalsIgnoreCase("HIGHEST_ONLY")) {
            return List.of(eligible.getFirst());
        }
        return List.copyOf(eligible);
    }

    public TierDefinition highestTier(Player player) {
        List<TierDefinition> eligible = eligibleTiers(player);
        return eligible.isEmpty() ? null : eligible.getFirst();
    }

    public boolean isEligible(Player player, TierDefinition tier) {
        if (player.hasPermission("plexondailyrewards.bypass-tier")) {
            return true;
        }
        return eligibleTiers(player).stream().anyMatch(candidate -> candidate.id().equals(tier.id()));
    }

    private boolean matches(
            Player player,
            TierDefinition tier,
            String mode,
            String group,
            String world
    ) {
        if (!explicitPermissionAllows(player, tier)) {
            return false;
        }
        boolean groupMatch = tier.groups().stream().anyMatch(pattern -> wildcardMatch(group, pattern));
        boolean worldMatch = tier.worlds().stream().anyMatch(pattern -> wildcardMatch(world, pattern));
        return switch (mode) {
            case "PERMISSION" -> player.hasPermission(
                    tier.permission().isBlank()
                            ? "plexondailyrewards.tier." + tier.id()
                            : tier.permission()
            );
            case "WORLD" -> worldMatch;
            case "GROUP_OR_WORLD" -> groupMatch || worldMatch;
            case "GROUP_AND_WORLD" -> groupMatch && worldMatch;
            default -> groupMatch;
        };
    }

    private static boolean explicitPermissionAllows(Player player, TierDefinition tier) {
        return tier.permission().isBlank() || player.hasPermission(tier.permission());
    }

    private static boolean wildcardMatch(String value, String pattern) {
        if (pattern.equals("*")) {
            return true;
        }
        if (pattern.endsWith("*")) {
            return value.startsWith(pattern.substring(0, pattern.length() - 1));
        }
        return value.equalsIgnoreCase(pattern);
    }
}
