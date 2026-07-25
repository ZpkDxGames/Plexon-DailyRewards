package com.zpkdxgames.plexondailyrewards.integration;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.placeholder.PlexonPlaceholderExpansion;
import com.zpkdxgames.plexondailyrewards.placeholder.PlaceholderValueService;
import me.clip.placeholderapi.PAPIComponents;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import org.bukkit.entity.Player;

import java.util.function.Function;

public final class PlaceholderApiBridge implements ExternalPlaceholderBridge {
    private final PlexonPlaceholderExpansion expansion;
    private final boolean registered;

    public PlaceholderApiBridge(
            PlexonDailyRewardsPlugin plugin,
            PlaceholderValueService values
    ) {
        expansion = new PlexonPlaceholderExpansion(plugin, values);
        registered = expansion.register();
        if (!registered) {
            plugin.getLogger().warning(
                    "PlaceholderAPI was found, but the plexondailyrewards expansion could not register."
            );
        }
    }

    @Override
    public Component replace(
            Player player,
            Component component,
            Function<String, ComponentLike> valueDeserializer
    ) {
        return PAPIComponents.setPlaceholders(player, component, valueDeserializer);
    }

    @Override
    public String replace(Player player, String input) {
        String replaced = PlaceholderAPI.setPlaceholders(player, input);
        return PlaceholderAPI.setBracketPlaceholders(player, replaced);
    }

    @Override
    public boolean active() {
        return registered;
    }

    @Override
    public void close() {
        if (registered) {
            expansion.unregister();
        }
    }
}
