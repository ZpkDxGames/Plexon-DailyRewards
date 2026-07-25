package com.zpkdxgames.plexondailyrewards.model;

import java.util.List;

public record RewardDefinition(
        int day,
        IconDefinition icon,
        List<IconDefinition> items,
        int experiencePoints,
        int experienceLevels,
        List<String> commands,
        String claimMessage,
        String sound
) {
    public RewardDefinition {
        if (day < 1) {
            throw new IllegalArgumentException("Reward day must be at least one");
        }
        items = items == null ? List.of() : List.copyOf(items);
        commands = commands == null ? List.of() : List.copyOf(commands);
        claimMessage = claimMessage == null ? "" : claimMessage;
        sound = sound == null ? "" : sound.trim();
        experiencePoints = Math.max(0, experiencePoints);
        experienceLevels = Math.max(0, experienceLevels);
    }
}
