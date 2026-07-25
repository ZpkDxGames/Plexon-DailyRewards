package com.zpkdxgames.plexondailyrewards.placeholder;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public final class PlexonPlaceholderExpansion extends PlaceholderExpansion {
    private final PlexonDailyRewardsPlugin plugin;
    private final PlaceholderValueService values;

    public PlexonPlaceholderExpansion(
            PlexonDailyRewardsPlugin plugin,
            PlaceholderValueService values
    ) {
        this.plugin = plugin;
        this.values = values;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "plexondailyrewards";
    }

    @Override
    public @NotNull String getAuthor() {
        return "ZpkDxGames";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer offlinePlayer, @NotNull String parameters) {
        Player player = offlinePlayer == null ? null : offlinePlayer.getPlayer();
        if (player != null && !player.isOnline()) {
            player = null;
        }
        return values.resolve(player, parameters);
    }
}
