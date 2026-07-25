package com.zpkdxgames.plexondailyrewards;

import com.zpkdxgames.plexondailyrewards.command.DailyRewardsCommand;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.integration.GroupResolver;
import com.zpkdxgames.plexondailyrewards.inventory.MenuHolder;
import com.zpkdxgames.plexondailyrewards.item.ItemFactory;
import com.zpkdxgames.plexondailyrewards.listener.MenuListener;
import com.zpkdxgames.plexondailyrewards.listener.PlayerListener;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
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

    @Override
    public void onEnable() {
        configManager = new ConfigManager(this);
        configManager.ensureBundledDefaults();
        if (!configManager.reload()) {
            getLogger().severe("Plexon DailyRewards is disabling because configuration is invalid.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        textService = new TextService(configManager);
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

        RewardService rewardService = new RewardService(
                this,
                configManager,
                textService,
                itemFactory
        );
        claimService = new ClaimService(
                this,
                textService,
                tierResolver,
                dataStore,
                rewardService,
                new DailyClock()
        );
        menuService = new MenuService(
                this,
                configManager,
                textService,
                itemFactory,
                tierResolver,
                claimService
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
                        menuService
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
                dataStore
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
        groupResolver.clear();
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
}
