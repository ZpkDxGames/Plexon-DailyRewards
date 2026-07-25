package com.zpkdxgames.plexondailyrewards.model;

import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

public record TierDefinition(
        String id,
        boolean enabled,
        int priority,
        String displayName,
        String permission,
        List<String> groups,
        List<String> worlds,
        TierAvailabilitySettings availability,
        CalendarSettings calendar,
        String inventoryTitle,
        IconDefinition menuIcon,
        Map<String, String> placeholders,
        NavigableMap<Integer, RewardDefinition> rewards
) {
    public TierDefinition {
        id = id.toLowerCase(java.util.Locale.ROOT);
        displayName = displayName == null ? id : displayName;
        permission = permission == null ? "" : permission.trim();
        groups = normalize(groups);
        worlds = normalize(worlds);
        availability = availability == null ? TierAvailabilitySettings.DEFAULT : availability;
        placeholders = placeholders == null ? Map.of() : Map.copyOf(placeholders);
        rewards = java.util.Collections.unmodifiableNavigableMap(new TreeMap<>(rewards));
    }

    public TierDefinition(
            String id,
            boolean enabled,
            int priority,
            String displayName,
            String permission,
            List<String> groups,
            List<String> worlds,
            CalendarSettings calendar,
            String inventoryTitle,
            IconDefinition menuIcon,
            Map<String, String> placeholders,
            NavigableMap<Integer, RewardDefinition> rewards
    ) {
        this(
                id,
                enabled,
                priority,
                displayName,
                permission,
                groups,
                worlds,
                TierAvailabilitySettings.DEFAULT,
                calendar,
                inventoryTitle,
                menuIcon,
                placeholders,
                rewards
        );
    }

    private static List<String> normalize(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(java.util.Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(value -> value.toLowerCase(java.util.Locale.ROOT))
                .distinct()
                .toList();
    }

    public int cycleLength() {
        return rewards.isEmpty() ? 0 : rewards.lastKey();
    }

    public RewardDefinition reward(int day) {
        return rewards.get(day);
    }
}
