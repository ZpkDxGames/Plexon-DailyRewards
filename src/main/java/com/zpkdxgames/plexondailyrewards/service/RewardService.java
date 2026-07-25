package com.zpkdxgames.plexondailyrewards.service;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.integration.GroupResolver;
import com.zpkdxgames.plexondailyrewards.item.ItemFactory;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.ClaimProgress;
import com.zpkdxgames.plexondailyrewards.model.IconDefinition;
import com.zpkdxgames.plexondailyrewards.model.RewardDefinition;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class RewardService {
    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final TextService text;
    private final ItemFactory items;
    private final GroupResolver groups;
    private final DailyClock clock;

    public RewardService(
            PlexonDailyRewardsPlugin plugin,
            ConfigManager config,
            TextService text,
            ItemFactory items,
            GroupResolver groups,
            DailyClock clock
    ) {
        this.plugin = plugin;
        this.config = config;
        this.text = text;
        this.items = items;
        this.groups = groups;
        this.clock = clock;
    }

    public boolean canReceive(
            Player player,
            TierDefinition tier,
            RewardDefinition reward,
            ClaimProgress progress
    ) {
        if (!config.string("settings.inventory-overflow", "DROP").equalsIgnoreCase("CANCEL")) {
            return true;
        }
        return fits(player, buildItems(player, tier, reward, progress));
    }

    public void grant(
            Player player,
            TierDefinition tier,
            RewardDefinition reward,
            ClaimProgress progress
    ) {
        Map<String, String> placeholders = placeholders(player, tier, reward.day(), progress);
        Map<String, String> parsedPlaceholders = parsedPlaceholders(tier);
        boolean dropped = false;
        for (ItemStack stack : buildItems(player, tier, reward, progress)) {
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(stack);
            if (!overflow.isEmpty()) {
                dropped = true;
                overflow.values().forEach(leftover ->
                        player.getWorld().dropItemNaturally(player.getLocation(), leftover));
            }
        }
        if (dropped) {
            text.send(player, "overflow-dropped");
        }

        if (reward.experiencePoints() > 0) {
            player.giveExp(reward.experiencePoints(), true);
        }
        if (reward.experienceLevels() > 0) {
            player.giveExpLevels(reward.experienceLevels());
        }
        for (String configuredCommand : reward.commands()) {
            dispatchCommand(
                    player,
                    configuredCommand,
                    placeholders,
                    parsedPlaceholders
            );
        }
        if (!reward.claimMessage().isBlank()) {
            text.sendRaw(
                    player,
                    reward.claimMessage(),
                    placeholders,
                    parsedPlaceholders
            );
        }
        playSound(
                player,
                text.command(player, reward.sound(), placeholders, parsedPlaceholders)
        );
    }

    private List<ItemStack> buildItems(
            Player player,
            TierDefinition tier,
            RewardDefinition reward,
            ClaimProgress progress
    ) {
        Map<String, String> placeholders = placeholders(player, tier, reward.day(), progress);
        Map<String, String> parsedPlaceholders = parsedPlaceholders(tier);
        List<ItemStack> result = new ArrayList<>();
        for (IconDefinition definition : reward.items()) {
            org.bukkit.Material material = org.bukkit.Material.matchMaterial(definition.material());
            int maxStack = material == null ? 64 : Math.max(1, material.getMaxStackSize());
            int remaining = definition.amount();
            while (remaining > 0) {
                int amount = Math.min(remaining, maxStack);
                IconDefinition chunk = new IconDefinition(
                        definition.material(),
                        amount,
                        definition.texture(),
                        definition.profileName(),
                        definition.name(),
                        definition.lore(),
                        definition.customModelData(),
                        definition.glow()
                );
                result.add(items.create(
                        chunk,
                        player,
                        placeholders,
                        parsedPlaceholders
                ));
                remaining -= amount;
            }
        }
        return result;
    }

    private boolean fits(Player player, List<ItemStack> rewards) {
        ItemStack[] virtual = Arrays.stream(player.getInventory().getStorageContents())
                .map(stack -> stack == null ? null : stack.clone())
                .toArray(ItemStack[]::new);
        for (ItemStack reward : rewards) {
            int remaining = reward.getAmount();
            for (ItemStack slot : virtual) {
                if (slot == null || !slot.isSimilar(reward)) {
                    continue;
                }
                int capacity = slot.getMaxStackSize() - slot.getAmount();
                int moved = Math.min(capacity, remaining);
                slot.setAmount(slot.getAmount() + moved);
                remaining -= moved;
                if (remaining == 0) {
                    break;
                }
            }
            while (remaining > 0) {
                int empty = firstEmpty(virtual);
                if (empty < 0) {
                    return false;
                }
                ItemStack placed = reward.clone();
                int amount = Math.min(remaining, placed.getMaxStackSize());
                placed.setAmount(amount);
                virtual[empty] = placed;
                remaining -= amount;
            }
        }
        return true;
    }

    private static int firstEmpty(ItemStack[] contents) {
        for (int index = 0; index < contents.length; index++) {
            if (contents[index] == null || contents[index].isEmpty()) {
                return index;
            }
        }
        return -1;
    }

    private void dispatchCommand(
            Player player,
            String configured,
            Map<String, String> placeholders,
            Map<String, String> parsedPlaceholders
    ) {
        if (configured == null || configured.isBlank()) {
            return;
        }
        String command = configured.trim();
        boolean asPlayer = command.regionMatches(true, 0, "[player]", 0, 8);
        if (asPlayer) {
            command = command.substring(8).trim();
        } else if (command.regionMatches(true, 0, "[console]", 0, 9)) {
            command = command.substring(9).trim();
        }
        command = text.command(player, command, placeholders, parsedPlaceholders);
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        if (command.isBlank()) {
            return;
        }
        boolean success = asPlayer
                ? Bukkit.dispatchCommand(player, command)
                : Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        if (!success) {
            plugin.getLogger().warning(
                    "Reward command returned false for " + player.getName() + ": " + command
            );
        }
    }

    private void playSound(Player player, String configuredSound) {
        if (configuredSound == null || configuredSound.isBlank()) {
            return;
        }
        String value = configuredSound.toLowerCase(Locale.ROOT);
        NamespacedKey key = value.contains(":")
                ? NamespacedKey.fromString(value)
                : NamespacedKey.minecraft(value);
        Sound sound = key == null ? null : Registry.SOUNDS.get(key);
        if (sound == null) {
            plugin.getLogger().warning("Unknown reward sound '" + configuredSound + "'.");
            return;
        }
        player.playSound(player.getLocation(), sound, 1.0f, 1.0f);
    }

    private Map<String, String> placeholders(
            Player player,
            TierDefinition tier,
            int day,
            ClaimProgress progress
    ) {
        Map<String, String> values = new LinkedHashMap<>(text.placeholders(
                "player", player.getName(),
                "player_name", player.getName(),
                "uuid", player.getUniqueId().toString(),
                "player_uuid", player.getUniqueId().toString(),
                "world", player.getWorld().getName(),
                "group", groups.resolve(player),
                "tier", tier.id(),
                "tier_id", tier.id(),
                "day", Integer.toString(day),
                "next_day", Integer.toString(progress.nextDay()),
                "cycle_days", Integer.toString(tier.cycleLength()),
                "last_claimed_day", Integer.toString(progress.lastClaimedDay()),
                "streak", Integer.toString(progress.streak()),
                "total_claims", Long.toString(progress.totalClaims()),
                "claimed_today", "yes",
                "timezone", tier.calendar().zoneId().getId(),
                "reset_hour", Integer.toString(tier.calendar().resetHour()),
                "time_until_reset", Long.toString(clock.millisUntilReset(tier.calendar()) / 1000)
        ));
        return Map.copyOf(values);
    }

    private static Map<String, String> parsedPlaceholders(TierDefinition tier) {
        Map<String, String> values = new LinkedHashMap<>(tier.placeholders());
        values.put("tier_display", tier.displayName());
        return Map.copyOf(values);
    }
}
