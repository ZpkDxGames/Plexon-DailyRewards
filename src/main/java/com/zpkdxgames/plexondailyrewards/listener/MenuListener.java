package com.zpkdxgames.plexondailyrewards.listener;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.inventory.MenuAction;
import com.zpkdxgames.plexondailyrewards.inventory.MenuHolder;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.ClaimStatus;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import com.zpkdxgames.plexondailyrewards.service.ClaimService;
import com.zpkdxgames.plexondailyrewards.service.MenuService;
import com.zpkdxgames.plexondailyrewards.service.TierResolver;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.ClickType;

import java.util.List;

public final class MenuListener implements Listener {
    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final TextService text;
    private final MenuService menus;
    private final ClaimService claims;
    private final TierResolver tiers;

    public MenuListener(
            PlexonDailyRewardsPlugin plugin,
            ConfigManager config,
            TextService text,
            MenuService menus,
            ClaimService claims,
            TierResolver tiers
    ) {
        this.plugin = plugin;
        this.config = config;
        this.text = text;
        this.menus = menus;
        this.claims = claims;
        this.tiers = tiers;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getView().getTopInventory().getSize()) {
            return;
        }
        ClickType click = event.getClick();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()
                    && player.getOpenInventory().getTopInventory().getHolder() == holder) {
                handleClick(player, holder, slot, click);
            }
        });
    }

    private void handleClick(Player player, MenuHolder holder, int slot, ClickType click) {
        if (holder.type() == MenuHolder.Type.REWARDS) {
            Integer day = holder.days().get(slot);
            if (day != null) {
                TierDefinition tier = config.tier(holder.tierId());
                if (tier != null && !holder.preview()
                        && claims.status(player, tier, day) == ClaimStatus.AVAILABLE) {
                    claims.claim(player, tier);
                }
                return;
            }
        } else if (holder.type() == MenuHolder.Type.ADMIN) {
            String tierId = holder.tiers().get(slot);
            if (tierId != null) {
                TierDefinition tier = config.tier(tierId);
                if (tier != null) {
                    menus.openRewards(player, tier, 0, true);
                }
                return;
            }
        } else if (holder.type() == MenuHolder.Type.WORLD_SETTINGS) {
            String world = holder.worlds().get(slot);
            if (world != null) {
                menus.cycleWorld(player, world, click);
                menus.openWorldSettings(player, holder.page());
                return;
            }
        } else if (holder.type() == MenuHolder.Type.TIER_SETTINGS) {
            String tierId = holder.tiers().get(slot);
            if (tierId != null) {
                TierDefinition tier = config.tier(tierId);
                if (tier != null) {
                    if (click.isRightClick()) {
                        menus.openTierEditor(player, tier);
                    } else {
                        menus.cycleTierState(player, tier, click);
                        menus.openTierSettings(player, holder.page());
                    }
                }
                return;
            }
        }

        MenuAction action = holder.actions().get(slot);
        if (action == null) {
            return;
        }
        handleAction(player, holder, action, click);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    private void handleAction(
            Player player,
            MenuHolder holder,
            MenuAction action,
            ClickType click
    ) {
        switch (action) {
            case OPEN_DASHBOARD -> menus.openFor(player);
            case OPEN_REWARDS -> {
                TierDefinition tier = config.tier(holder.tierId());
                if (tier != null) {
                    menus.openRewards(player, tier, 0, holder.preview());
                }
            }
            case OPEN_ADMIN -> menus.openAdmin(player, 0);
            case OPEN_SETTINGS -> menus.openSettings(player);
            case OPEN_WORLD_SETTINGS -> menus.openWorldSettings(player, 0);
            case OPEN_TIER_SETTINGS -> menus.openTierSettings(player, 0);
            case PREVIOUS_PAGE -> {
                if (holder.type() == MenuHolder.Type.ADMIN) {
                    menus.openAdmin(player, holder.page() - 1);
                } else if (holder.type() == MenuHolder.Type.WORLD_SETTINGS) {
                    menus.openWorldSettings(player, holder.page() - 1);
                } else if (holder.type() == MenuHolder.Type.TIER_SETTINGS) {
                    menus.openTierSettings(player, holder.page() - 1);
                } else {
                    reopenRewardPage(player, holder, holder.page() - 1);
                }
            }
            case NEXT_PAGE -> {
                if (holder.type() == MenuHolder.Type.ADMIN) {
                    menus.openAdmin(player, holder.page() + 1);
                } else if (holder.type() == MenuHolder.Type.WORLD_SETTINGS) {
                    menus.openWorldSettings(player, holder.page() + 1);
                } else if (holder.type() == MenuHolder.Type.TIER_SETTINGS) {
                    menus.openTierSettings(player, holder.page() + 1);
                } else {
                    reopenRewardPage(player, holder, holder.page() + 1);
                }
            }
            case PREVIOUS_TIER -> moveTier(player, holder, -1);
            case NEXT_TIER -> moveTier(player, holder, 1);
            case REFRESH -> {
                if (holder.type() == MenuHolder.Type.ADMIN) {
                    menus.openAdmin(player, holder.page());
                } else if (holder.type() == MenuHolder.Type.DASHBOARD) {
                    menus.openFor(player);
                } else {
                    reopenRewardPage(player, holder, holder.page());
                }
            }
            case CLAIM_ALL -> claims.claimAll(player);
            case CLAIM_CURRENT -> {
                TierDefinition tier = config.tier(holder.tierId());
                if (tier != null) {
                    claims.claim(player, tier);
                }
            }
            case GLOBAL_STATE, GLOBAL_WINDOW, GLOBAL_START, GLOBAL_END, GLOBAL_LIMIT,
                    TIER_STATE, TIER_WINDOW, TIER_START, TIER_END, TIER_LIMIT ->
                    menus.changeSetting(player, holder, action, click);
            case AUTHOR -> menus.openAuthor(
                    player,
                    holder.tierId(),
                    holder.page(),
                    holder.preview(),
                    holder.type()
            );
            case GITHUB -> text.send(player, "author-link");
            case BACK -> {
                if (holder.returnType() == MenuHolder.Type.ADMIN) {
                    menus.openAdmin(player, holder.page());
                } else if (holder.returnType() == MenuHolder.Type.DASHBOARD) {
                    menus.openFor(player);
                } else if (holder.returnType() == MenuHolder.Type.SETTINGS) {
                    menus.openSettings(player);
                } else if (holder.returnType() == MenuHolder.Type.TIER_SETTINGS) {
                    menus.openTierSettings(player, holder.page());
                } else if (holder.tierId() != null) {
                    TierDefinition tier = config.tier(holder.tierId());
                    if (tier == null) {
                        menus.openFor(player);
                    } else {
                        menus.openRewards(player, tier, holder.page(), holder.preview());
                    }
                } else {
                    menus.openFor(player);
                }
            }
        }
    }

    private void reopenRewardPage(Player player, MenuHolder holder, int page) {
        TierDefinition tier = config.tier(holder.tierId());
        if (tier != null) {
            menus.openRewards(player, tier, page, holder.preview());
        }
    }

    private void moveTier(Player player, MenuHolder holder, int direction) {
        List<TierDefinition> eligible = tiers.eligibleTiers(player);
        for (int index = 0; index < eligible.size(); index++) {
            if (!eligible.get(index).id().equals(holder.tierId())) {
                continue;
            }
            int target = index + direction;
            if (target >= 0 && target < eligible.size()) {
                menus.openRewards(player, eligible.get(target), 0, false);
            }
            return;
        }
    }
}
