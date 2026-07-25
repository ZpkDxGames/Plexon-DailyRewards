package com.zpkdxgames.plexondailyrewards.listener;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.integration.GroupResolver;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import com.zpkdxgames.plexondailyrewards.placeholder.PlaceholderValueService;
import com.zpkdxgames.plexondailyrewards.service.ClaimService;
import com.zpkdxgames.plexondailyrewards.service.MenuService;
import com.zpkdxgames.plexondailyrewards.service.TierResolver;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.LinkedHashMap;
import java.util.Map;

public final class PlayerListener implements Listener {
    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final TextService text;
    private final GroupResolver groups;
    private final TierResolver tiers;
    private final ClaimService claims;
    private final MenuService menus;
    private final PlaceholderValueService placeholderValues;

    public PlayerListener(
            PlexonDailyRewardsPlugin plugin,
            ConfigManager config,
            TextService text,
            GroupResolver groups,
            TierResolver tiers,
            ClaimService claims,
            MenuService menus,
            PlaceholderValueService placeholderValues
    ) {
        this.plugin = plugin;
        this.config = config;
        this.text = text;
        this.groups = groups;
        this.tiers = tiers;
        this.claims = claims;
        this.menus = menus;
        this.placeholderValues = placeholderValues;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        groups.invalidate(player.getUniqueId());
        placeholderValues.invalidate(player.getUniqueId());
        if (!config.bool("settings.join-notification.enabled", true)) {
            return;
        }
        long delay = Math.max(1, config.longValue("settings.join-notification.delay-ticks", 40));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> notifyIfAvailable(player), delay);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        groups.invalidate(event.getPlayer().getUniqueId());
        placeholderValues.invalidate(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        groups.invalidate(event.getPlayer().getUniqueId());
        placeholderValues.invalidate(event.getPlayer().getUniqueId());
    }

    private void notifyIfAvailable(Player player) {
        if (!player.isOnline()) {
            return;
        }
        TierDefinition tier = tiers.highestTier(player);
        if (tier == null
                || claims.claimedToday(player, tier)
                || !claims.availability(player, tier).available()) {
            return;
        }
        int day = claims.nextClaimDay(player, tier);
        if (tier.reward(day) == null) {
            return;
        }
        Map<String, String> parsed = new LinkedHashMap<>(tier.placeholders());
        parsed.put("tier_display", tier.displayName());
        text.send(
                player,
                "joined-available",
                placeholderValues.values(player, tier),
                Map.copyOf(parsed)
        );
        if (config.bool("settings.join-notification.auto-open-gui", false)) {
            menus.openFor(player);
        }
    }
}
