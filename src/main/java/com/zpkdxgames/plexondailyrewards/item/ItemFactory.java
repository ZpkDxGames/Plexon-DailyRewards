package com.zpkdxgames.plexondailyrewards.item;

import com.destroystokyo.paper.profile.ProfileProperty;
import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.IconDefinition;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ItemFactory {
    private static final Pattern TEXTURE_URL_PATTERN =
            Pattern.compile("\"url\"\\s*:\\s*\"(https?://[^\"]+)\"");

    private final PlexonDailyRewardsPlugin plugin;
    private final TextService text;
    private final Map<String, ResolvableProfile> textureCache = new ConcurrentHashMap<>();
    private final Map<String, ResolvableProfile> namedProfileCache = new ConcurrentHashMap<>();

    public ItemFactory(PlexonDailyRewardsPlugin plugin, TextService text) {
        this.plugin = plugin;
        this.text = text;
    }

    public ItemStack create(IconDefinition definition, Map<String, String> placeholders) {
        return create(definition, null, placeholders, Map.of());
    }

    public ItemStack create(
            IconDefinition definition,
            CommandSender viewer,
            Map<String, String> placeholders,
            Map<String, String> parsedPlaceholders
    ) {
        Material material = Material.matchMaterial(definition.material());
        if (material == null || !material.isItem()) {
            material = Material.BARRIER;
        }
        int amount = Math.min(Math.max(1, definition.amount()), material.getMaxStackSize());
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        if (!definition.name().isBlank()) {
            meta.displayName(text.component(
                    definition.name(),
                    viewer,
                    placeholders,
                    parsedPlaceholders
            ));
        }
        if (!definition.lore().isEmpty()) {
            meta.lore(text.components(
                    definition.lore(),
                    viewer,
                    placeholders,
                    parsedPlaceholders
            ));
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        if (definition.glow()) {
            meta.setEnchantmentGlintOverride(true);
        }
        item.setItemMeta(meta);

        if (definition.customModelData() != null && definition.customModelData() > 0) {
            item.setData(
                    DataComponentTypes.CUSTOM_MODEL_DATA,
                    CustomModelData.customModelData()
                            .addFloat(definition.customModelData().floatValue())
                            .build()
            );
        }
        if (material == Material.PLAYER_HEAD) {
            if (!definition.texture().isBlank()) {
                applyTexture(item, definition.texture());
            } else if (!definition.profileName().isBlank()) {
                String resolvedProfile = text.plainFragment(
                        definition.profileName(),
                        viewer,
                        placeholders,
                        parsedPlaceholders
                ).trim();
                if (!resolvedProfile.isEmpty()) {
                    applyNamedProfile(item, resolvedProfile);
                }
            }
        }
        return item;
    }

    public void applyTexture(ItemStack item, String configuredTexture) {
        Optional<URL> textureUrl = parseTextureUrl(configuredTexture);
        if (textureUrl.isEmpty()) {
            return;
        }
        String key = textureUrl.get().toString();
        ResolvableProfile profile = textureCache.computeIfAbsent(key, ignored -> {
            UUID profileId = UUID.nameUUIDFromBytes(
                    ("PlexonDailyRewards:" + key).getBytes(StandardCharsets.UTF_8)
            );
            String textureJson = "{\"textures\":{\"SKIN\":{\"url\":\"" + key + "\"}}}";
            String textureValue = Base64.getEncoder()
                    .encodeToString(textureJson.getBytes(StandardCharsets.UTF_8));
            return ResolvableProfile.resolvableProfile()
                    .uuid(profileId)
                    .name("PlexonReward")
                    .addProperty(new ProfileProperty("textures", textureValue))
                    .build();
        });
        item.setData(DataComponentTypes.PROFILE, profile);
    }

    private void applyNamedProfile(ItemStack item, String profileName) {
        ResolvableProfile profile = namedProfileCache.computeIfAbsent(
                profileName.toLowerCase(java.util.Locale.ROOT),
                ignored -> ResolvableProfile.resolvableProfile().name(profileName).build()
        );
        item.setData(DataComponentTypes.PROFILE, profile);
    }

    private Optional<URL> parseTextureUrl(String configuredTexture) {
        if (configuredTexture == null || configuredTexture.isBlank()) {
            return Optional.empty();
        }
        String value = configuredTexture.trim();
        String resolved;
        if (value.startsWith("http://") || value.startsWith("https://")) {
            resolved = value;
        } else if (value.matches("[a-fA-F0-9]{32,128}")) {
            resolved = "https://textures.minecraft.net/texture/" + value;
        } else {
            try {
                String decoded = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
                Matcher matcher = TEXTURE_URL_PATTERN.matcher(decoded);
                if (!matcher.find()) {
                    plugin.getLogger().warning("A configured head texture has no valid skin URL.");
                    return Optional.empty();
                }
                resolved = matcher.group(1).replace("\\/", "/");
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("A head texture is not a hash, URL, or valid base64 value.");
                return Optional.empty();
            }
        }
        try {
            return Optional.of(URI.create(resolved).toURL());
        } catch (IllegalArgumentException | MalformedURLException exception) {
            plugin.getLogger().warning("Invalid head texture URL: " + resolved);
            return Optional.empty();
        }
    }
}
