package com.zpkdxgames.plexondailyrewards;

import com.zpkdxgames.plexondailyrewards.command.DailyRewardsCommand;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.integration.GroupResolver;
import com.zpkdxgames.plexondailyrewards.integration.ExternalPlaceholderBridge;
import com.zpkdxgames.plexondailyrewards.integration.PlaceholderApiBridge;
import com.zpkdxgames.plexondailyrewards.inventory.MenuHolder;
import com.zpkdxgames.plexondailyrewards.item.ItemFactory;
import com.zpkdxgames.plexondailyrewards.listener.MenuListener;
import com.zpkdxgames.plexondailyrewards.listener.PlayerListener;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import com.zpkdxgames.plexondailyrewards.placeholder.PlaceholderValueService;
import com.zpkdxgames.plexondailyrewards.service.ClaimService;
import com.zpkdxgames.plexondailyrewards.service.DailyClock;
import com.zpkdxgames.plexondailyrewards.service.MenuService;
import com.zpkdxgames.plexondailyrewards.service.RewardService;
import com.zpkdxgames.plexondailyrewards.service.TierResolver;
import com.zpkdxgames.plexondailyrewards.storage.ClaimDataStore;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;

public final class PlexonDailyRewardsPlugin extends JavaPlugin {
    private ConfigManager configManager;
    private TextService textService;
    private GroupResolver groupResolver;
    private TierResolver tierResolver;
    private ClaimDataStore dataStore;
    private ClaimService claimService;
    private MenuService menuService;
    private PlaceholderValueService placeholderValueService;
    private ExternalPlaceholderBridge externalPlaceholderBridge =
            ExternalPlaceholderBridge.none();

    @Override
    public void onEnable() {
        configManager = new ConfigManager(this);
        configManager.ensureBundledDefaults();
        if (!configManager.reload()) {
            getLogger().severe("Plexon DailyRewards is disabling because configuration is invalid.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        textService = new TextService(this, configManager);
        ItemFactory itemFactory = new ItemFactory(this, textService);
        groupResolver = new GroupResolver(this, configManager);
        tierResolver = new TierResolver(configManager, groupResolver);
        dataStore = new ClaimDataStore(this, configManager);
        try {
            dataStore.load();
        } catch (IOException exception) {
            getLogger().severe("Could not initialize reward data: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        DailyClock dailyClock = new DailyClock();
        RewardService rewardService = new RewardService(
                this,
                configManager,
                textService,
                itemFactory,
                groupResolver,
                dailyClock
        );
        claimService = new ClaimService(
                this,
                textService,
                tierResolver,
                dataStore,
                rewardService,
                dailyClock
        );
        placeholderValueService = new PlaceholderValueService(
                this,
                configManager,
                textService,
                groupResolver,
                tierResolver,
                claimService,
                dataStore,
                dailyClock
        );
        claimService.setCacheInvalidator(placeholderValueService::invalidate);
        configureExternalPlaceholders();
        menuService = new MenuService(
                this,
                configManager,
                textService,
                itemFactory,
                tierResolver,
                claimService,
                placeholderValueService
        );

        getServer().getPluginManager().registerEvents(
                new MenuListener(configManager, textService, menuService, claimService, tierResolver),
                this
        );
        getServer().getPluginManager().registerEvents(
                new PlayerListener(
                        this,
                        configManager,
                        textService,
                        groupResolver,
                        tierResolver,
                        claimService,
                        menuService,
                        placeholderValueService
                ),
                this
        );

        DailyRewardsCommand executor = new DailyRewardsCommand(
                this,
                configManager,
                textService,
                tierResolver,
                claimService,
                menuService,
                dataStore,
                placeholderValueService
        );
        PluginCommand command = getCommand("dailyrewards");
        if (command == null) {
            getLogger().severe("The dailyrewards command is missing from plugin.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        getLogger().info(
                "Enabled Plexon DailyRewards " + getPluginMeta().getVersion()
                        + " with " + configManager.tiersById().size() + " tier(s)."
        );
    }

    @Override
    public void onDisable() {
        externalPlaceholderBridge.close();
        if (dataStore != null) {
            dataStore.compactAsync().exceptionally(failure -> {
                getLogger().severe("Could not compact reward data during shutdown: " + failure.getMessage());
                return null;
            });
            dataStore.close();
        }
    }

    public boolean reloadPluginConfiguration() {
        if (!configManager.reload()) {
            return false;
        }
        textService.reload();
        configureExternalPlaceholders();
        groupResolver.clear();
        placeholderValueService.clear();
        for (Player player : getServer().getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof MenuHolder) {
                player.closeInventory();
            }
        }
        return true;
    }

    public void refreshRewardsMenu(Player player, TierDefinition tier) {
        if (menuService != null) {
            menuService.refresh(player, tier);
        }
    }

    private void configureExternalPlaceholders() {
        externalPlaceholderBridge.close();
        externalPlaceholderBridge = ExternalPlaceholderBridge.none();
        if (configManager.bool("text.placeholderapi.enabled", true)
                && getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                externalPlaceholderBridge = new PlaceholderApiBridge(
                        this,
                        placeholderValueService
                );
            } catch (LinkageError | RuntimeException exception) {
                getLogger().warning(
                        "PlaceholderAPI integration could not start. Install PlaceholderAPI 2.12.3 "
                                + "or newer: " + exception.getMessage()
                );
            }
        }
        textService.setExternalBridge(externalPlaceholderBridge);
    }
}
