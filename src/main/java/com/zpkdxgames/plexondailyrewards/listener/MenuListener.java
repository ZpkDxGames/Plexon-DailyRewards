package com.zpkdxgames.plexondailyrewards.listener;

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

import java.util.List;

public final class MenuListener implements Listener {
    private final ConfigManager config;
    private final TextService text;
    private final MenuService menus;
    private final ClaimService claims;
    private final TierResolver tiers;

    public MenuListener(
            ConfigManager config,
            TextService text,
            MenuService menus,
            ClaimService claims,
            TierResolver tiers
    ) {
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
        }

        MenuAction action = holder.actions().get(slot);
        if (action == null) {
            return;
        }
        handleAction(player, holder, action);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    private void handleAction(Player player, MenuHolder holder, MenuAction action) {
        switch (action) {
            case PREVIOUS_PAGE -> {
                if (holder.type() == MenuHolder.Type.ADMIN) {
                    menus.openAdmin(player, holder.page() - 1);
                } else {
                    reopenRewardPage(player, holder, holder.page() - 1);
                }
            }
            case NEXT_PAGE -> {
                if (holder.type() == MenuHolder.Type.ADMIN) {
                    menus.openAdmin(player, holder.page() + 1);
                } else {
                    reopenRewardPage(player, holder, holder.page() + 1);
                }
            }
            case PREVIOUS_TIER -> moveTier(player, holder, -1);
            case NEXT_TIER -> moveTier(player, holder, 1);
            case REFRESH -> {
                if (holder.type() == MenuHolder.Type.ADMIN) {
                    menus.openAdmin(player, holder.page());
                } else {
                    reopenRewardPage(player, holder, holder.page());
                }
            }
            case CLAIM_ALL -> claims.claimAll(player);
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
