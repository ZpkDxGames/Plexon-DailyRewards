package com.zpkdxgames.plexondailyrewards.model;

import java.util.List;

public record IconDefinition(
        String material,
        int amount,
        String texture,
        String profileName,
        String name,
        List<String> lore,
        Integer customModelData,
        boolean glow
) {
    public IconDefinition {
        material = material == null || material.isBlank() ? "STONE" : material;
        amount = Math.max(1, amount);
        texture = texture == null ? "" : texture.trim();
        profileName = profileName == null ? "" : profileName.trim();
        name = name == null ? "" : name;
        lore = lore == null ? List.of() : List.copyOf(lore);
    }

    public IconDefinition withPresentation(
            String replacementTexture,
            String nameSuffix,
            List<String> appendedLore,
            boolean glowing
    ) {
        String finalTexture = replacementTexture == null || replacementTexture.isBlank()
                ? texture
                : replacementTexture;
        List<String> mergedLore = new java.util.ArrayList<>(lore);
        if (appendedLore != null) {
            mergedLore.addAll(appendedLore);
        }
        return new IconDefinition(
                material,
                amount,
                finalTexture,
                profileName,
                name + (nameSuffix == null ? "" : nameSuffix),
                mergedLore,
                customModelData,
                glowing
        );
    }
}
