package com.zpkdxgames.plexondailyrewards.service;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.inventory.MenuAction;
import com.zpkdxgames.plexondailyrewards.inventory.MenuHolder;
import com.zpkdxgames.plexondailyrewards.item.ItemFactory;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.ClaimStatus;
import com.zpkdxgames.plexondailyrewards.model.IconDefinition;
import com.zpkdxgames.plexondailyrewards.model.RewardDefinition;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MenuService {
    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final TextService text;
    private final ItemFactory items;
    private final TierResolver tiers;
    private final ClaimService claims;

    public MenuService(
            PlexonDailyRewardsPlugin plugin,
            ConfigManager config,
            TextService text,
            ItemFactory items,
            TierResolver tiers,
            ClaimService claims
    ) {
        this.plugin = plugin;
        this.config = config;
        this.text = text;
        this.items = items;
        this.tiers = tiers;
        this.claims = claims;
    }

    public void openFor(Player player) {
        List<TierDefinition> eligible = tiers.eligibleTiers(player);
        if (eligible.isEmpty()) {
            text.send(player, "no-eligible-tier");
            return;
        }
        openRewards(player, eligible.getFirst(), 0, false);
    }

    public void openRewards(
            Player player,
            TierDefinition tier,
            int requestedPage,
            boolean preview
    ) {
        if (!preview && !tiers.isEligible(player, tier)) {
            text.send(player, "no-eligible-tier");
            return;
        }
        int rows = clamp(config.integer("gui.rows", 6), 1, 6);
        int size = rows * 9;
        List<Integer> daySlots = validSlots(config.integerList("gui.day-slots"), size);
        int pages = Math.max(1, divideRoundUp(tier.cycleLength(), daySlots.size()));
        int page = clamp(requestedPage, 0, pages - 1);

        MenuHolder holder = new MenuHolder(
                MenuHolder.Type.REWARDS,
                tier.id(),
                page,
                preview,
                MenuHolder.Type.REWARDS
        );
        Inventory inventory = Bukkit.createInventory(
                holder,
                size,
                text.component(
                        tier.inventoryTitle(),
                        "player", player.getName(),
                        "tier", tier.id(),
                        "page", Integer.toString(page + 1),
                        "pages", Integer.toString(pages)
                )
        );
        holder.initialize(inventory);
        fill(inventory, config.rootIcon("gui.background"), Map.of());

        int firstDay = page * daySlots.size() + 1;
        for (int index = 0; index < daySlots.size(); index++) {
            int day = firstDay + index;
            if (day > tier.cycleLength()) {
                break;
            }
            RewardDefinition reward = tier.reward(day);
            ClaimStatus status = claims.status(player, tier, day);
            IconDefinition presented = statusIcon(reward.icon(), status);
            Map<String, String> placeholders = text.placeholders(
                    "player", player.getName(),
                    "tier", tier.id(),
                    "day", Integer.toString(day),
                    "status", status.name().toLowerCase(Locale.ROOT)
            );
            int slot = daySlots.get(index);
            inventory.setItem(slot, items.create(presented, placeholders));
            holder.days().put(slot, day);
        }

        if (page > 0) {
            addButton(inventory, holder, "gui.buttons.previous-page", MenuAction.PREVIOUS_PAGE,
                    "page", Integer.toString(page + 1), "pages", Integer.toString(pages));
        }
        if (page + 1 < pages) {
            addButton(inventory, holder, "gui.buttons.next-page", MenuAction.NEXT_PAGE,
                    "page", Integer.toString(page + 1), "pages", Integer.toString(pages));
        }
        addButton(inventory, holder, "gui.buttons.author", MenuAction.AUTHOR);
        addTierNavigation(player, inventory, holder, tier, preview);
        player.openInventory(inventory);
    }

    public void openAuthor(
            Player player,
            String returnTierId,
            int returnPage,
            boolean returnPreview,
            MenuHolder.Type returnType
    ) {
        int rows = clamp(config.integer("author-page.rows", 3), 1, 6);
        MenuHolder holder = new MenuHolder(
                MenuHolder.Type.AUTHOR,
                returnTierId,
                returnPage,
                returnPreview,
                returnType
        );
        Inventory inventory = Bukkit.createInventory(
                holder,
                rows * 9,
                text.component(
                        config.string("author-page.title", "<dark_gray>About Plexon DailyRewards"),
                        "version", plugin.getPluginMeta().getVersion()
                )
        );
        holder.initialize(inventory);
        fill(inventory, config.rootIcon("gui.background"), Map.of());
        addButton(inventory, holder, "author-page.author", MenuAction.GITHUB,
                "version", plugin.getPluginMeta().getVersion());
        setInformational(inventory, "author-page.plugin",
                "version", plugin.getPluginMeta().getVersion());
        addButton(inventory, holder, "author-page.github", MenuAction.GITHUB,
                "version", plugin.getPluginMeta().getVersion());
        addButton(inventory, holder, "author-page.back", MenuAction.BACK,
                "version", plugin.getPluginMeta().getVersion());
        player.openInventory(inventory);
    }

    public void openAdmin(Player player, int requestedPage) {
        if (!player.hasPermission("plexondailyrewards.admin-gui")) {
            text.send(player, "no-permission");
            return;
        }
        int rows = clamp(config.integer("admin-gui.rows", 6), 1, 6);
        int size = rows * 9;
        List<Integer> slots = validSlots(config.integerList("admin-gui.tier-slots"), size);
        List<TierDefinition> allTiers = config.tiersByPriority();
        int pages = Math.max(1, divideRoundUp(allTiers.size(), slots.size()));
        int page = clamp(requestedPage, 0, pages - 1);

        MenuHolder holder = new MenuHolder(
                MenuHolder.Type.ADMIN,
                null,
                page,
                true,
                MenuHolder.Type.ADMIN
        );
        Inventory inventory = Bukkit.createInventory(
                holder,
                size,
                text.component(
                        config.string("admin-gui.title", "<dark_gray>Plexon DailyRewards Admin"),
                        "page", Integer.toString(page + 1),
                        "pages", Integer.toString(pages)
                )
        );
        holder.initialize(inventory);
        fill(inventory, config.rootIcon("gui.background"), Map.of());

        int first = page * slots.size();
        for (int index = 0; index < slots.size() && first + index < allTiers.size(); index++) {
            TierDefinition tier = allTiers.get(first + index);
            List<String> appendedLore = config.stringList("admin-gui.tier-lore");
            IconDefinition icon = tier.menuIcon().withPresentation("", "", appendedLore, false);
            Map<String, String> placeholders = text.placeholders(
                    "tier", tier.id(),
                    "priority", Integer.toString(tier.priority()),
                    "days", Integer.toString(tier.cycleLength()),
                    "groups", displayList(tier.groups()),
                    "worlds", displayList(tier.worlds())
            );
            int slot = slots.get(index);
            inventory.setItem(slot, items.create(icon, placeholders));
            holder.tiers().put(slot, tier.id());
        }
        if (page > 0) {
            addButton(inventory, holder, "gui.buttons.previous-page", MenuAction.PREVIOUS_PAGE,
                    "page", Integer.toString(page + 1), "pages", Integer.toString(pages));
        }
        if (page + 1 < pages) {
            addButton(inventory, holder, "gui.buttons.next-page", MenuAction.NEXT_PAGE,
                    "page", Integer.toString(page + 1), "pages", Integer.toString(pages));
        }
        addButton(inventory, holder, "gui.buttons.author", MenuAction.AUTHOR);
        player.openInventory(inventory);
    }

    public void refresh(Player player, TierDefinition tier) {
        if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        if (holder.type() != MenuHolder.Type.REWARDS || !tier.id().equals(holder.tierId())) {
            return;
        }
        openRewards(player, tier, holder.page(), holder.preview());
    }

    private void addTierNavigation(
            Player player,
            Inventory inventory,
            MenuHolder holder,
            TierDefinition current,
            boolean preview
    ) {
        if (preview) {
            return;
        }
        List<TierDefinition> eligible = tiers.eligibleTiers(player);
        if (eligible.size() < 2) {
            return;
        }
        int index = -1;
        for (int currentIndex = 0; currentIndex < eligible.size(); currentIndex++) {
            if (eligible.get(currentIndex).id().equals(current.id())) {
                index = currentIndex;
                break;
            }
        }
        if (index > 0) {
            addButton(inventory, holder, "gui.buttons.previous-tier", MenuAction.PREVIOUS_TIER);
        }
        if (index >= 0 && index + 1 < eligible.size()) {
            addButton(inventory, holder, "gui.buttons.next-tier", MenuAction.NEXT_TIER);
        }
    }

    private IconDefinition statusIcon(IconDefinition base, ClaimStatus status) {
        String path = "gui.status." + status.name().toLowerCase(Locale.ROOT);
        return base.withPresentation(
                config.string(path + ".texture", ""),
                config.string(path + ".name-suffix", ""),
                config.stringList(path + ".lore"),
                config.bool(path + ".glow", false)
        );
    }

    private void addButton(
            Inventory inventory,
            MenuHolder holder,
            String path,
            MenuAction action,
            String... placeholders
    ) {
        int slot = config.integer(path + ".slot", -1);
        if (slot < 0 || slot >= inventory.getSize()) {
            return;
        }
        inventory.setItem(slot, items.create(config.rootIcon(path), text.placeholders(placeholders)));
        holder.actions().put(slot, action);
    }

    private void setInformational(Inventory inventory, String path, String... placeholders) {
        int slot = config.integer(path + ".slot", -1);
        if (slot >= 0 && slot < inventory.getSize()) {
            inventory.setItem(slot, items.create(config.rootIcon(path), text.placeholders(placeholders)));
        }
    }

    private void fill(Inventory inventory, IconDefinition definition, Map<String, String> placeholders) {
        ItemStack item = items.create(definition, placeholders);
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, item.clone());
        }
    }

    private static List<Integer> validSlots(List<Integer> configured, int inventorySize) {
        List<Integer> result = new ArrayList<>();
        for (Integer slot : configured) {
            if (slot != null && slot >= 0 && slot < inventorySize && !result.contains(slot)) {
                result.add(slot);
            }
        }
        if (result.isEmpty()) {
            throw new IllegalStateException("The configured menu has no valid content slots");
        }
        return List.copyOf(result);
    }

    private static int divideRoundUp(int value, int divisor) {
        return (value + divisor - 1) / divisor;
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static String displayList(List<String> values) {
        return values.isEmpty() ? "—" : String.join(", ", values);
    }
}
