package com.zpkdxgames.plexondailyrewards.service;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.inventory.MenuAction;
import com.zpkdxgames.plexondailyrewards.inventory.MenuHolder;
import com.zpkdxgames.plexondailyrewards.item.ItemFactory;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.ClaimStatus;
import com.zpkdxgames.plexondailyrewards.model.IconDefinition;
import com.zpkdxgames.plexondailyrewards.model.OverrideState;
import com.zpkdxgames.plexondailyrewards.model.RewardDefinition;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import com.zpkdxgames.plexondailyrewards.placeholder.PlaceholderValueService;
import com.zpkdxgames.plexondailyrewards.storage.RuntimeSettingsStore;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MenuService {
    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final TextService text;
    private final ItemFactory items;
    private final TierResolver tiers;
    private final ClaimService claims;
    private final PlaceholderValueService placeholderValues;
    private final RuntimeSettingsStore runtimeSettings;
    private final AvailabilityService availability;

    public MenuService(
            PlexonDailyRewardsPlugin plugin,
            ConfigManager config,
            TextService text,
            ItemFactory items,
            TierResolver tiers,
            ClaimService claims,
            PlaceholderValueService placeholderValues,
            RuntimeSettingsStore runtimeSettings,
            AvailabilityService availability
    ) {
        this.plugin = plugin;
        this.config = config;
        this.text = text;
        this.items = items;
        this.tiers = tiers;
        this.claims = claims;
        this.placeholderValues = placeholderValues;
        this.runtimeSettings = runtimeSettings;
        this.availability = availability;
    }

    public void openFor(Player player) {
        List<TierDefinition> eligible = tiers.eligibleTiers(player);
        if (eligible.isEmpty()) {
            text.send(player, "no-eligible-tier");
            return;
        }
        if (!config.root().isConfigurationSection("dashboard")) {
            openRewards(player, eligible.getFirst(), 0, false);
            return;
        }
        openDashboard(player, eligible.getFirst());
    }

    public void openDashboard(Player player, TierDefinition requestedTier) {
        TierDefinition tier = requestedTier == null ? tiers.highestTier(player) : requestedTier;
        if (tier == null || !tiers.isEligible(player, tier)) {
            text.send(player, "no-eligible-tier");
            return;
        }
        int rows = clamp(config.integer("dashboard.rows", 6), 1, 6);
        Map<String, String> placeholders = placeholderValues.values(player, tier);
        Map<String, String> parsed = parsedPlaceholders(tier);
        MenuHolder holder = new MenuHolder(
                MenuHolder.Type.DASHBOARD,
                tier.id(),
                0,
                false,
                MenuHolder.Type.DASHBOARD
        );
        Inventory inventory = Bukkit.createInventory(
                holder,
                rows * 9,
                text.component(
                        config.string(
                                "dashboard.title",
                                "<dark_gray>Plexon DailyRewards <gray>• <tier_display>"
                        ),
                        player,
                        placeholders,
                        parsed
                )
        );
        holder.initialize(inventory);
        fill(
                inventory,
                config.rootIcon("dashboard.background"),
                player,
                placeholders,
                parsed
        );
        setInformational(player, inventory, "dashboard.profile", placeholders, parsed);
        setInformational(player, inventory, "dashboard.availability", placeholders, parsed);
        setInformational(player, inventory, "dashboard.progress", placeholders, parsed);
        setInformational(player, inventory, "dashboard.month", placeholders, parsed);
        addButton(
                player,
                inventory,
                holder,
                "dashboard.buttons.calendar",
                MenuAction.OPEN_REWARDS,
                placeholders,
                parsed
        );
        addButton(
                player,
                inventory,
                holder,
                "dashboard.buttons.claim",
                MenuAction.CLAIM_CURRENT,
                placeholders,
                parsed
        );
        if (player.hasPermission("plexondailyrewards.claim-all")) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "dashboard.buttons.claim-all",
                    MenuAction.CLAIM_ALL,
                    placeholders,
                    parsed
            );
        }
        addButton(
                player,
                inventory,
                holder,
                "dashboard.buttons.author",
                MenuAction.AUTHOR,
                placeholders,
                parsed
        );
        if (player.hasPermission("plexondailyrewards.admin-gui")) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "dashboard.buttons.admin",
                    MenuAction.OPEN_ADMIN,
                    placeholders,
                    parsed
            );
        }
        if (canOpenSettings(player)) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "dashboard.buttons.settings",
                    MenuAction.OPEN_SETTINGS,
                    placeholders,
                    parsed
            );
        }
        addButton(
                player,
                inventory,
                holder,
                "dashboard.buttons.refresh",
                MenuAction.REFRESH,
                placeholders,
                parsed
        );
        player.openInventory(inventory);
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
        Map<String, String> basePlaceholders = with(
                placeholderValues.values(player, tier),
                "page", Integer.toString(page + 1),
                "pages", Integer.toString(pages)
        );
        Map<String, String> parsedPlaceholders = parsedPlaceholders(tier);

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
                        player,
                        basePlaceholders,
                        parsedPlaceholders
                )
        );
        holder.initialize(inventory);
        fill(
                inventory,
                config.rootIcon("gui.background"),
                player,
                basePlaceholders,
                parsedPlaceholders
        );
        setInformational(
                player,
                inventory,
                "gui.information.profile",
                basePlaceholders,
                parsedPlaceholders
        );
        setInformational(
                player,
                inventory,
                "gui.information.availability",
                basePlaceholders,
                parsedPlaceholders
        );
        setInformational(
                player,
                inventory,
                "gui.information.progress",
                basePlaceholders,
                parsedPlaceholders
        );

        int firstDay = page * daySlots.size() + 1;
        for (int index = 0; index < daySlots.size(); index++) {
            int day = firstDay + index;
            if (day > tier.cycleLength()) {
                break;
            }
            RewardDefinition reward = tier.reward(day);
            ClaimStatus status = claims.status(player, tier, day);
            IconDefinition presented = statusIcon(reward.icon(), status);
            Map<String, String> placeholders = with(
                    basePlaceholders,
                    "day", Integer.toString(day),
                    "status", status.name().toLowerCase(Locale.ROOT)
            );
            int slot = daySlots.get(index);
            inventory.setItem(slot, items.create(
                    presented,
                    player,
                    placeholders,
                    parsedPlaceholders
            ));
            holder.days().put(slot, day);
        }

        if (page > 0) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "gui.buttons.previous-page",
                    MenuAction.PREVIOUS_PAGE,
                    basePlaceholders,
                    parsedPlaceholders
            );
        }
        if (page + 1 < pages) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "gui.buttons.next-page",
                    MenuAction.NEXT_PAGE,
                    basePlaceholders,
                    parsedPlaceholders
            );
        }
        addButton(
                player,
                inventory,
                holder,
                "gui.buttons.author",
                MenuAction.AUTHOR,
                basePlaceholders,
                parsedPlaceholders
        );
        if (!preview) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "gui.buttons.dashboard",
                    MenuAction.OPEN_DASHBOARD,
                    basePlaceholders,
                    parsedPlaceholders
            );
        }
        addButton(
                player,
                inventory,
                holder,
                "gui.buttons.refresh",
                MenuAction.REFRESH,
                basePlaceholders,
                parsedPlaceholders
        );
        if (!preview
                && player.hasPermission("plexondailyrewards.claim-all")
                && tiers.eligibleTiers(player).size() > 1) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "gui.buttons.claim-all",
                    MenuAction.CLAIM_ALL,
                    basePlaceholders,
                    parsedPlaceholders
            );
        }
        addTierNavigation(
                player,
                inventory,
                holder,
                tier,
                preview,
                basePlaceholders,
                parsedPlaceholders
        );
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
        TierDefinition returnTier = config.tier(returnTierId);
        Map<String, String> basePlaceholders = with(
                placeholderValues.values(player, returnTier),
                "version", plugin.getPluginMeta().getVersion()
        );
        Map<String, String> parsedPlaceholders = parsedPlaceholders(returnTier);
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
                        player,
                        basePlaceholders,
                        parsedPlaceholders
                )
        );
        holder.initialize(inventory);
        fill(
                inventory,
                config.rootIcon("gui.background"),
                player,
                basePlaceholders,
                parsedPlaceholders
        );
        addButton(
                player,
                inventory,
                holder,
                "author-page.author",
                MenuAction.GITHUB,
                basePlaceholders,
                parsedPlaceholders
        );
        setInformational(
                player,
                inventory,
                "author-page.plugin",
                basePlaceholders,
                parsedPlaceholders
        );
        addButton(
                player,
                inventory,
                holder,
                "author-page.github",
                MenuAction.GITHUB,
                basePlaceholders,
                parsedPlaceholders
        );
        addButton(
                player,
                inventory,
                holder,
                "author-page.back",
                MenuAction.BACK,
                basePlaceholders,
                parsedPlaceholders
        );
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
        Map<String, String> menuPlaceholders = with(
                placeholderValues.values(player, null),
                "page", Integer.toString(page + 1),
                "pages", Integer.toString(pages)
        );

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
                        player,
                        menuPlaceholders
                )
        );
        holder.initialize(inventory);
        fill(inventory, config.rootIcon("gui.background"), player, menuPlaceholders, Map.of());

        int first = page * slots.size();
        for (int index = 0; index < slots.size() && first + index < allTiers.size(); index++) {
            TierDefinition tier = allTiers.get(first + index);
            List<String> appendedLore = config.stringList("admin-gui.tier-lore");
            IconDefinition icon = tier.menuIcon().withPresentation("", "", appendedLore, false);
            Map<String, String> placeholders = with(
                    placeholderValues.values(player, tier),
                    "priority", Integer.toString(tier.priority()),
                    "days", Integer.toString(tier.cycleLength()),
                    "groups", displayList(tier.groups()),
                    "worlds", displayList(tier.worlds())
            );
            int slot = slots.get(index);
            inventory.setItem(slot, items.create(
                    icon,
                    player,
                    placeholders,
                    parsedPlaceholders(tier)
            ));
            holder.tiers().put(slot, tier.id());
        }
        if (page > 0) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "gui.buttons.previous-page",
                    MenuAction.PREVIOUS_PAGE,
                    menuPlaceholders,
                    Map.of()
            );
        }
        if (page + 1 < pages) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "gui.buttons.next-page",
                    MenuAction.NEXT_PAGE,
                    menuPlaceholders,
                    Map.of()
            );
        }
        addButton(
                player,
                inventory,
                holder,
                "gui.buttons.author",
                MenuAction.AUTHOR,
                menuPlaceholders,
                Map.of()
        );
        player.openInventory(inventory);
    }

    public void openSettings(Player player) {
        if (!canOpenSettings(player)) {
            text.send(player, "no-permission");
            return;
        }
        TierDefinition tier = tiers.highestTier(player);
        Map<String, String> placeholders = settingsPlaceholders(player, tier);
        Map<String, String> parsed = parsedPlaceholders(tier);
        MenuHolder holder = new MenuHolder(
                MenuHolder.Type.SETTINGS,
                tier == null ? null : tier.id(),
                0,
                false,
                MenuHolder.Type.DASHBOARD
        );
        int rows = clamp(config.integer("settings-gui.rows", 6), 1, 6);
        Inventory inventory = Bukkit.createInventory(
                holder,
                rows * 9,
                text.component(
                        config.string("settings-gui.title", "<dark_gray>DailyRewards Control Center"),
                        player,
                        placeholders,
                        parsed
                )
        );
        holder.initialize(inventory);
        fill(inventory, config.rootIcon("settings-gui.background"), player, placeholders, parsed);
        setInformational(player, inventory, "settings-gui.information", placeholders, parsed);
        if (player.hasPermission("plexondailyrewards.settings.global")) {
            addButton(player, inventory, holder, "settings-gui.global.state",
                    MenuAction.GLOBAL_STATE, placeholders, parsed);
            addButton(player, inventory, holder, "settings-gui.global.window",
                    MenuAction.GLOBAL_WINDOW, placeholders, parsed);
            addButton(player, inventory, holder, "settings-gui.global.start-day",
                    MenuAction.GLOBAL_START, placeholders, parsed);
            addButton(player, inventory, holder, "settings-gui.global.end-day",
                    MenuAction.GLOBAL_END, placeholders, parsed);
            addButton(player, inventory, holder, "settings-gui.global.monthly-limit",
                    MenuAction.GLOBAL_LIMIT, placeholders, parsed);
        }
        if (player.hasPermission("plexondailyrewards.settings.world")) {
            addButton(player, inventory, holder, "settings-gui.buttons.worlds",
                    MenuAction.OPEN_WORLD_SETTINGS, placeholders, parsed);
        }
        if (player.hasPermission("plexondailyrewards.settings.tier")) {
            addButton(player, inventory, holder, "settings-gui.buttons.tiers",
                    MenuAction.OPEN_TIER_SETTINGS, placeholders, parsed);
        }
        if (player.hasPermission("plexondailyrewards.admin-gui")) {
            addButton(player, inventory, holder, "settings-gui.buttons.admin",
                    MenuAction.OPEN_ADMIN, placeholders, parsed);
        }
        addButton(player, inventory, holder, "settings-gui.buttons.back",
                MenuAction.OPEN_DASHBOARD, placeholders, parsed);
        player.openInventory(inventory);
    }

    public void openWorldSettings(Player player, int requestedPage) {
        if (!player.hasPermission("plexondailyrewards.settings.world")) {
            text.send(player, "no-permission");
            return;
        }
        int rows = clamp(config.integer("settings-gui.worlds.rows", 6), 1, 6);
        int size = rows * 9;
        List<Integer> slots = validSlots(config.integerList("settings-gui.worlds.slots"), size);
        List<World> worlds = Bukkit.getWorlds().stream()
                .sorted(java.util.Comparator.comparing(World::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        int pages = Math.max(1, divideRoundUp(worlds.size(), slots.size()));
        int page = clamp(requestedPage, 0, pages - 1);
        Map<String, String> base = with(
                settingsPlaceholders(player, tiers.highestTier(player)),
                "page", Integer.toString(page + 1),
                "pages", Integer.toString(pages)
        );
        MenuHolder holder = new MenuHolder(
                MenuHolder.Type.WORLD_SETTINGS,
                null,
                page,
                false,
                MenuHolder.Type.SETTINGS
        );
        Inventory inventory = Bukkit.createInventory(
                holder,
                size,
                text.component(
                        config.string("settings-gui.worlds.title", "<dark_gray>World Availability"),
                        player,
                        base
                )
        );
        holder.initialize(inventory);
        fill(inventory, config.rootIcon("settings-gui.background"), player, base, Map.of());

        int first = page * slots.size();
        for (int index = 0; index < slots.size() && first + index < worlds.size(); index++) {
            World world = worlds.get(first + index);
            OverrideState state = runtimeSettings.worldState(world.getName());
            boolean configured = config.configuredWorldAllowed(world.getName());
            boolean effective = state.resolve(configured);
            Map<String, String> values = with(
                    base,
                    "world", world.getName(),
                    "override", stateLabel(state),
                    "effective", enabledLabel(effective),
                    "environment", world.getEnvironment().name().toLowerCase(Locale.ROOT)
            );
            IconDefinition icon = config.rootIcon("settings-gui.worlds.entry")
                    .withPresentation(
                            "",
                            "",
                            config.stringList("settings-gui.worlds.entry-status"),
                            effective
                    );
            int slot = slots.get(index);
            inventory.setItem(slot, items.create(icon, player, values, Map.of()));
            holder.worlds().put(slot, world.getName());
        }
        addPagedNavigation(player, inventory, holder, page, pages, base);
        addButton(player, inventory, holder, "settings-gui.worlds.back",
                MenuAction.OPEN_SETTINGS, base, Map.of());
        player.openInventory(inventory);
    }

    public void openTierSettings(Player player, int requestedPage) {
        if (!player.hasPermission("plexondailyrewards.settings.tier")) {
            text.send(player, "no-permission");
            return;
        }
        int rows = clamp(config.integer("settings-gui.tiers.rows", 6), 1, 6);
        int size = rows * 9;
        List<Integer> slots = validSlots(config.integerList("settings-gui.tiers.slots"), size);
        List<TierDefinition> availableTiers = config.tiersByPriority();
        int pages = Math.max(1, divideRoundUp(availableTiers.size(), slots.size()));
        int page = clamp(requestedPage, 0, pages - 1);
        Map<String, String> base = with(
                placeholderValues.values(player, tiers.highestTier(player)),
                "page", Integer.toString(page + 1),
                "pages", Integer.toString(pages)
        );
        MenuHolder holder = new MenuHolder(
                MenuHolder.Type.TIER_SETTINGS,
                null,
                page,
                false,
                MenuHolder.Type.SETTINGS
        );
        Inventory inventory = Bukkit.createInventory(
                holder,
                size,
                text.component(
                        config.string("settings-gui.tiers.title", "<dark_gray>Tier Availability"),
                        player,
                        base
                )
        );
        holder.initialize(inventory);
        fill(inventory, config.rootIcon("settings-gui.background"), player, base, Map.of());

        int first = page * slots.size();
        for (int index = 0;
             index < slots.size() && first + index < availableTiers.size();
             index++) {
            TierDefinition tier = availableTiers.get(first + index);
            RuntimeSettingsStore.TierOverride override = runtimeSettings.tier(tier.id());
            boolean effective = override.state().resolve(tier.availability().enabled());
            Map<String, String> values = with(
                    placeholderValues.values(player, tier),
                    "override", stateLabel(override.state()),
                    "effective", enabledLabel(effective)
            );
            IconDefinition icon = tier.menuIcon().withPresentation(
                    "",
                    "",
                    config.stringList("settings-gui.tiers.entry-lore"),
                    effective
            );
            int slot = slots.get(index);
            inventory.setItem(slot, items.create(
                    icon,
                    player,
                    values,
                    parsedPlaceholders(tier)
            ));
            holder.tiers().put(slot, tier.id());
        }
        addPagedNavigation(player, inventory, holder, page, pages, base);
        addButton(player, inventory, holder, "settings-gui.tiers.back",
                MenuAction.OPEN_SETTINGS, base, Map.of());
        player.openInventory(inventory);
    }

    public void openTierEditor(Player player, TierDefinition tier) {
        if (!player.hasPermission("plexondailyrewards.settings.tier")) {
            text.send(player, "no-permission");
            return;
        }
        RuntimeSettingsStore.TierOverride override = runtimeSettings.tier(tier.id());
        Map<String, String> values = tierSettingsPlaceholders(player, tier, override);
        Map<String, String> parsed = parsedPlaceholders(tier);
        MenuHolder holder = new MenuHolder(
                MenuHolder.Type.TIER_EDITOR,
                tier.id(),
                0,
                false,
                MenuHolder.Type.TIER_SETTINGS
        );
        int rows = clamp(config.integer("settings-gui.tier-editor.rows", 5), 1, 6);
        Inventory inventory = Bukkit.createInventory(
                holder,
                rows * 9,
                text.component(
                        config.string(
                                "settings-gui.tier-editor.title",
                                "<dark_gray>Tier Settings <gray>• <tier_display>"
                        ),
                        player,
                        values,
                        parsed
                )
        );
        holder.initialize(inventory);
        fill(inventory, config.rootIcon("settings-gui.background"), player, values, parsed);
        setInformational(player, inventory, "settings-gui.tier-editor.information", values, parsed);
        addButton(player, inventory, holder, "settings-gui.tier-editor.state",
                MenuAction.TIER_STATE, values, parsed);
        addButton(player, inventory, holder, "settings-gui.tier-editor.window",
                MenuAction.TIER_WINDOW, values, parsed);
        addButton(player, inventory, holder, "settings-gui.tier-editor.start-day",
                MenuAction.TIER_START, values, parsed);
        addButton(player, inventory, holder, "settings-gui.tier-editor.end-day",
                MenuAction.TIER_END, values, parsed);
        addButton(player, inventory, holder, "settings-gui.tier-editor.monthly-limit",
                MenuAction.TIER_LIMIT, values, parsed);
        addButton(player, inventory, holder, "settings-gui.tier-editor.back",
                MenuAction.OPEN_TIER_SETTINGS, values, parsed);
        player.openInventory(inventory);
    }

    public void cycleWorld(Player player, String world, ClickType click) {
        if (!player.hasPermission("plexondailyrewards.settings.world")) {
            text.send(player, "no-permission");
            return;
        }
        OverrideState current = runtimeSettings.worldState(world);
        runtimeSettings.setWorld(world, cycleState(current, click));
        settingsUpdated(player, "world " + world);
    }

    public void cycleTierState(Player player, TierDefinition tier, ClickType click) {
        if (!player.hasPermission("plexondailyrewards.settings.tier")) {
            text.send(player, "no-permission");
            return;
        }
        OverrideState current = runtimeSettings.tier(tier.id()).state();
        runtimeSettings.setTierState(tier.id(), cycleState(current, click));
        settingsUpdated(player, "tier " + tier.id());
    }

    public void changeSetting(
            Player player,
            MenuHolder holder,
            MenuAction action,
            ClickType click
    ) {
        if (action.name().startsWith("GLOBAL_")) {
            if (!player.hasPermission("plexondailyrewards.settings.global")) {
                text.send(player, "no-permission");
                return;
            }
            RuntimeSettingsStore.GlobalOverride global = runtimeSettings.global();
            switch (action) {
                case GLOBAL_STATE ->
                        runtimeSettings.setGlobalState(cycleState(global.state(), click));
                case GLOBAL_WINDOW ->
                        runtimeSettings.setGlobalWindow(cycleState(global.monthlyWindow(), click));
                case GLOBAL_START -> runtimeSettings.setGlobalStartDay(adjustValue(
                        global.startDay(),
                        config.integer("availability.monthly-window.start-day", 1),
                        click,
                        1
                ));
                case GLOBAL_END -> runtimeSettings.setGlobalEndDay(adjustValue(
                        global.endDay(),
                        config.integer("availability.monthly-window.end-day", 31),
                        click,
                        1
                ));
                case GLOBAL_LIMIT -> runtimeSettings.setGlobalLimit(adjustValue(
                        global.monthlyClaimLimit(),
                        config.integer("availability.monthly-claim-limit", 0),
                        click,
                        0
                ));
                default -> {
                    return;
                }
            }
            settingsUpdated(player, "global availability");
            openSettings(player);
            return;
        }

        TierDefinition tier = config.tier(holder.tierId());
        if (tier == null || !player.hasPermission("plexondailyrewards.settings.tier")) {
            text.send(player, "no-permission");
            return;
        }
        RuntimeSettingsStore.TierOverride current = runtimeSettings.tier(tier.id());
        var effective = availability.evaluate(player, tier);
        switch (action) {
            case TIER_STATE ->
                    runtimeSettings.setTierState(tier.id(), cycleState(current.state(), click));
            case TIER_WINDOW ->
                    runtimeSettings.setTierWindow(tier.id(), cycleState(current.monthlyWindow(), click));
            case TIER_START -> runtimeSettings.setTierStartDay(
                    tier.id(),
                    adjustValue(current.startDay(), effective.windowStartDay(), click, 1)
            );
            case TIER_END -> runtimeSettings.setTierEndDay(
                    tier.id(),
                    adjustValue(current.endDay(), effective.windowEndDay(), click, 1)
            );
            case TIER_LIMIT -> runtimeSettings.setTierLimit(
                    tier.id(),
                    adjustValue(current.monthlyClaimLimit(), effective.monthlyClaimLimit(), click, 0)
            );
            default -> {
                return;
            }
        }
        settingsUpdated(player, "tier " + tier.id());
        openTierEditor(player, tier);
    }

    public void refresh(Player player, TierDefinition tier) {
        if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        if (!tier.id().equals(holder.tierId())) {
            return;
        }
        if (holder.type() == MenuHolder.Type.REWARDS) {
            openRewards(player, tier, holder.page(), holder.preview());
        } else if (holder.type() == MenuHolder.Type.DASHBOARD) {
            openDashboard(player, tier);
        }
    }

    private void addTierNavigation(
            Player player,
            Inventory inventory,
            MenuHolder holder,
            TierDefinition current,
            boolean preview,
            Map<String, String> placeholders,
            Map<String, String> parsedPlaceholders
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
            addButton(
                    player,
                    inventory,
                    holder,
                    "gui.buttons.previous-tier",
                    MenuAction.PREVIOUS_TIER,
                    placeholders,
                    parsedPlaceholders
            );
        }
        if (index >= 0 && index + 1 < eligible.size()) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "gui.buttons.next-tier",
                    MenuAction.NEXT_TIER,
                    placeholders,
                    parsedPlaceholders
            );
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

    public boolean canOpenSettings(Player player) {
        return player.hasPermission("plexondailyrewards.settings")
                || player.hasPermission("plexondailyrewards.settings.global")
                || player.hasPermission("plexondailyrewards.settings.world")
                || player.hasPermission("plexondailyrewards.settings.tier");
    }

    private void addPagedNavigation(
            Player player,
            Inventory inventory,
            MenuHolder holder,
            int page,
            int pages,
            Map<String, String> placeholders
    ) {
        if (page > 0) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "gui.buttons.previous-page",
                    MenuAction.PREVIOUS_PAGE,
                    placeholders,
                    Map.of()
            );
        }
        if (page + 1 < pages) {
            addButton(
                    player,
                    inventory,
                    holder,
                    "gui.buttons.next-page",
                    MenuAction.NEXT_PAGE,
                    placeholders,
                    Map.of()
            );
        }
    }

    private Map<String, String> settingsPlaceholders(Player player, TierDefinition tier) {
        Map<String, String> values = new LinkedHashMap<>(placeholderValues.values(player, tier));
        RuntimeSettingsStore.GlobalOverride global = runtimeSettings.global();
        values.put("global_state_override", stateLabel(global.state()));
        values.put("global_window_override", stateLabel(global.monthlyWindow()));
        values.put("global_start_override", valueLabel(global.startDay(), false));
        values.put("global_end_override", valueLabel(global.endDay(), false));
        values.put("global_limit_override", valueLabel(global.monthlyClaimLimit(), true));
        values.put("world_override_count", Integer.toString(runtimeSettings.snapshot().worlds().size()));
        values.put("tier_override_count", Integer.toString(runtimeSettings.snapshot().tiers().size()));
        return Map.copyOf(values);
    }

    private Map<String, String> tierSettingsPlaceholders(
            Player player,
            TierDefinition tier,
            RuntimeSettingsStore.TierOverride override
    ) {
        Map<String, String> values = new LinkedHashMap<>(placeholderValues.values(player, tier));
        values.put("tier_state_override", stateLabel(override.state()));
        values.put("tier_window_override", stateLabel(override.monthlyWindow()));
        values.put("tier_start_override", valueLabel(override.startDay(), false));
        values.put("tier_end_override", valueLabel(override.endDay(), false));
        values.put("tier_limit_override", valueLabel(override.monthlyClaimLimit(), true));
        return Map.copyOf(values);
    }

    private void settingsUpdated(Player player, String setting) {
        placeholderValues.clear();
        text.send(player, "settings-updated", "setting", setting);
    }

    private static OverrideState cycleState(OverrideState current, ClickType click) {
        if (click == ClickType.MIDDLE) {
            return OverrideState.INHERIT;
        }
        if (click.isRightClick()) {
            return current.next().next();
        }
        return current.next();
    }

    private static int adjustValue(
            int configured,
            int effective,
            ClickType click,
            int minimum
    ) {
        if (click == ClickType.MIDDLE) {
            return -1;
        }
        int step = click.isShiftClick() ? 5 : 1;
        int current = configured >= minimum ? configured : effective;
        int changed = click.isRightClick() ? current - step : current + step;
        return clamp(changed, minimum, 31);
    }

    private static String stateLabel(OverrideState state) {
        return switch (state) {
            case INHERIT -> "inherit";
            case ENABLED -> "enabled";
            case DISABLED -> "disabled";
        };
    }

    private static String enabledLabel(boolean enabled) {
        return enabled ? "enabled" : "disabled";
    }

    private static String valueLabel(int value, boolean unlimited) {
        if (value < 0) {
            return "inherit";
        }
        if (unlimited && value == 0) {
            return "unlimited";
        }
        return Integer.toString(value);
    }

    private void addButton(
            Player player,
            Inventory inventory,
            MenuHolder holder,
            String path,
            MenuAction action,
            Map<String, String> placeholders,
            Map<String, String> parsedPlaceholders
    ) {
        int slot = config.integer(path + ".slot", -1);
        if (slot < 0 || slot >= inventory.getSize()) {
            return;
        }
        inventory.setItem(slot, items.create(
                config.rootIcon(path),
                player,
                placeholders,
                parsedPlaceholders
        ));
        holder.actions().put(slot, action);
    }

    private void setInformational(
            Player player,
            Inventory inventory,
            String path,
            Map<String, String> placeholders,
            Map<String, String> parsedPlaceholders
    ) {
        int slot = config.integer(path + ".slot", -1);
        if (slot >= 0 && slot < inventory.getSize()) {
            inventory.setItem(slot, items.create(
                    config.rootIcon(path),
                    player,
                    placeholders,
                    parsedPlaceholders
            ));
        }
    }

    private void fill(
            Inventory inventory,
            IconDefinition definition,
            Player player,
            Map<String, String> placeholders,
            Map<String, String> parsedPlaceholders
    ) {
        ItemStack item = items.create(
                definition,
                player,
                placeholders,
                parsedPlaceholders
        );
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

    private static Map<String, String> parsedPlaceholders(TierDefinition tier) {
        if (tier == null) {
            return Map.of();
        }
        Map<String, String> values = new LinkedHashMap<>(tier.placeholders());
        values.put("tier_display", tier.displayName());
        return Map.copyOf(values);
    }

    private static Map<String, String> with(
            Map<String, String> base,
            String... keyValues
    ) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("Placeholder values must be key/value pairs");
        }
        Map<String, String> values = new LinkedHashMap<>(base);
        for (int index = 0; index < keyValues.length; index += 2) {
            values.put(keyValues[index], keyValues[index + 1]);
        }
        return Map.copyOf(values);
    }
}
