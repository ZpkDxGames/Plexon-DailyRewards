package com.zpkdxgames.plexondailyrewards.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

public final class DailyRewardClaimEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final String tierId;
    private final int day;
    private final boolean forced;
    private boolean cancelled;

    public DailyRewardClaimEvent(Player player, String tierId, int day, boolean forced) {
        super(player);
        this.tierId = tierId;
        this.day = day;
        this.forced = forced;
    }

    public String getTierId() {
        return tierId;
    }

    public int getDay() {
        return day;
    }

    public boolean isForced() {
        return forced;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
