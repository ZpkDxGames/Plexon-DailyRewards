package com.zpkdxgames.plexondailyrewards.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

public final class DailyRewardClaimedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final String tierId;
    private final int day;
    private final boolean forced;

    public DailyRewardClaimedEvent(Player player, String tierId, int day, boolean forced) {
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
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
