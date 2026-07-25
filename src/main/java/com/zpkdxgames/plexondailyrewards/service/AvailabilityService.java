package com.zpkdxgames.plexondailyrewards.service;

import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.model.AvailabilityResult;
import com.zpkdxgames.plexondailyrewards.model.ClaimKey;
import com.zpkdxgames.plexondailyrewards.model.ClaimProgress;
import com.zpkdxgames.plexondailyrewards.model.OverrideState;
import com.zpkdxgames.plexondailyrewards.model.TierAvailabilitySettings;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import com.zpkdxgames.plexondailyrewards.storage.ClaimDataStore;
import com.zpkdxgames.plexondailyrewards.storage.RuntimeSettingsStore;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.time.YearMonth;

public final class AvailabilityService {
    private final ConfigManager config;
    private final RuntimeSettingsStore runtime;
    private final ClaimDataStore storage;
    private final DailyClock clock;

    public AvailabilityService(
            ConfigManager config,
            RuntimeSettingsStore runtime,
            ClaimDataStore storage,
            DailyClock clock
    ) {
        this.config = config;
        this.runtime = runtime;
        this.storage = storage;
        this.clock = clock;
    }

    public AvailabilityResult evaluate(Player player, TierDefinition tier) {
        LocalDate rewardDate = clock.currentRewardDate(tier.calendar());
        int monthDays = YearMonth.from(rewardDate).lengthOfMonth();
        RuntimeSettingsStore.GlobalOverride global = runtime.global();
        RuntimeSettingsStore.TierOverride tierOverride = runtime.tier(tier.id());
        TierAvailabilitySettings tierSettings = tier.availability();

        boolean enabled = config.bool("availability.enabled", true);
        enabled = global.state().resolve(enabled);
        boolean tierEnabled = tierOverride.state().resolve(tierSettings.enabled());

        boolean worldAllowed = config.configuredWorldAllowed(player.getWorld().getName());
        OverrideState worldOverride = runtime.worldState(player.getWorld().getName());
        worldAllowed = worldOverride.resolve(worldAllowed);

        boolean windowEnabled = config.bool("availability.monthly-window.enabled", false);
        windowEnabled = global.monthlyWindow().resolve(windowEnabled);
        windowEnabled = tierSettings.monthlyWindowMode().resolve(windowEnabled);
        windowEnabled = tierOverride.monthlyWindow().resolve(windowEnabled);

        int startDay = config.integer("availability.monthly-window.start-day", 1);
        if (global.startDay() >= 1) {
            startDay = global.startDay();
        }
        if (tierSettings.startDay() >= 1) {
            startDay = tierSettings.startDay();
        }
        if (tierOverride.startDay() >= 1) {
            startDay = tierOverride.startDay();
        }

        int endDay = config.integer("availability.monthly-window.end-day", 31);
        if (global.endDay() >= 1) {
            endDay = global.endDay();
        }
        if (tierSettings.endDay() >= 1) {
            endDay = tierSettings.endDay();
        }
        if (tierOverride.endDay() >= 1) {
            endDay = tierOverride.endDay();
        }
        startDay = clamp(startDay, 1, monthDays);
        endDay = clamp(endDay, startDay, monthDays);

        int monthlyLimit = config.integer("availability.monthly-claim-limit", 0);
        if (global.monthlyClaimLimit() >= 0) {
            monthlyLimit = global.monthlyClaimLimit();
        }
        if (tierSettings.monthlyClaimLimit() >= 0) {
            monthlyLimit = tierSettings.monthlyClaimLimit();
        }
        if (tierOverride.monthlyClaimLimit() >= 0) {
            monthlyLimit = tierOverride.monthlyClaimLimit();
        }
        monthlyLimit = clamp(monthlyLimit, 0, 31);

        ClaimKey key = new ClaimKey(player.getUniqueId(), tier.id());
        ClaimProgress progress = storage.get(key).orElseGet(() ->
                ClaimProgress.fresh(key, player.getName())
        );
        int claimsThisMonth = progress.claimsInMonth(clock.currentMonthKey(tier.calendar()));
        int remaining = monthlyLimit == 0
                ? Math.max(0, monthDays - claimsThisMonth)
                : Math.max(0, monthlyLimit - claimsThisMonth);

        AvailabilityResult.Reason reason = AvailabilityResult.Reason.OPEN;
        boolean available = true;
        if (!enabled) {
            reason = AvailabilityResult.Reason.PLUGIN_DISABLED;
            available = false;
        } else if (!tierEnabled) {
            reason = AvailabilityResult.Reason.TIER_DISABLED;
            available = false;
        } else if (!worldAllowed) {
            reason = AvailabilityResult.Reason.WORLD_DENIED;
            available = false;
        } else if (windowEnabled
                && (rewardDate.getDayOfMonth() < startDay || rewardDate.getDayOfMonth() > endDay)) {
            reason = AvailabilityResult.Reason.OUTSIDE_MONTHLY_WINDOW;
            available = false;
        } else if (monthlyLimit > 0 && claimsThisMonth >= monthlyLimit) {
            reason = AvailabilityResult.Reason.MONTHLY_LIMIT_REACHED;
            available = false;
        }

        String bypassPermission = config.string(
                "availability.bypass-permission",
                "plexondailyrewards.bypass-availability"
        ).trim();
        boolean bypassed = !available
                && !bypassPermission.isEmpty()
                && player.hasPermission(bypassPermission);
        if (bypassed) {
            available = true;
            reason = AvailabilityResult.Reason.BYPASS;
        }

        return new AvailabilityResult(
                available,
                reason,
                bypassed,
                player.getWorld().getName(),
                worldAllowed,
                tierEnabled,
                rewardDate,
                windowEnabled,
                startDay,
                endDay,
                monthlyLimit,
                claimsThisMonth,
                remaining
        );
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
