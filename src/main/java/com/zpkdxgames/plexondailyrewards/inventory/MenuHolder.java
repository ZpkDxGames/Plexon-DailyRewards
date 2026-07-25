package com.zpkdxgames.plexondailyrewards.inventory;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

public final class MenuHolder implements InventoryHolder {
    public enum Type {
        DASHBOARD,
        REWARDS,
        AUTHOR,
        ADMIN,
        SETTINGS,
        WORLD_SETTINGS,
        TIER_SETTINGS,
        TIER_EDITOR
    }

    private final Type type;
    private final String tierId;
    private final int page;
    private final boolean preview;
    private final Type returnType;
    private final Map<Integer, Integer> days = new HashMap<>();
    private final Map<Integer, String> tiers = new HashMap<>();
    private final Map<Integer, String> worlds = new HashMap<>();
    private final Map<Integer, MenuAction> actions = new HashMap<>();
    private Inventory inventory;

    public MenuHolder(
            Type type,
            String tierId,
            int page,
            boolean preview,
            Type returnType
    ) {
        this.type = type;
        this.tierId = tierId;
        this.page = page;
        this.preview = preview;
        this.returnType = returnType;
    }

    public void initialize(Inventory inventory) {
        if (this.inventory != null) {
            throw new IllegalStateException("Menu inventory is already initialized");
        }
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        if (inventory == null) {
            throw new IllegalStateException("Menu inventory is not initialized");
        }
        return inventory;
    }

    public Type type() {
        return type;
    }

    public String tierId() {
        return tierId;
    }

    public int page() {
        return page;
    }

    public boolean preview() {
        return preview;
    }

    public Type returnType() {
        return returnType;
    }

    public Map<Integer, Integer> days() {
        return days;
    }

    public Map<Integer, String> tiers() {
        return tiers;
    }

    public Map<Integer, String> worlds() {
        return worlds;
    }

    public Map<Integer, MenuAction> actions() {
        return actions;
    }
}
