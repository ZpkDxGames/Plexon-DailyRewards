package com.zpkdxgames.plexondailyrewards.service;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.event.DailyRewardClaimEvent;
import com.zpkdxgames.plexondailyrewards.event.DailyRewardClaimedEvent;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.ClaimKey;
import com.zpkdxgames.plexondailyrewards.model.ClaimProgress;
import com.zpkdxgames.plexondailyrewards.model.ClaimStatus;
import com.zpkdxgames.plexondailyrewards.model.RewardDefinition;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import com.zpkdxgames.plexondailyrewards.storage.ClaimDataStore;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ClaimService {
    private final PlexonDailyRewardsPlugin plugin;
    private final TextService text;
    private final TierResolver tierResolver;
    private final ClaimDataStore storage;
    private final RewardService rewards;
    private final DailyClock clock;
    private final Set<ClaimKey> pending = ConcurrentHashMap.newKeySet();

    public ClaimService(
            PlexonDailyRewardsPlugin plugin,
            TextService text,
            TierResolver tierResolver,
            ClaimDataStore storage,
            RewardService rewards,
            DailyClock clock
    ) {
        this.plugin = plugin;
        this.text = text;
        this.tierResolver = tierResolver;
        this.storage = storage;
        this.rewards = rewards;
        this.clock = clock;
    }

    public boolean claim(Player player, TierDefinition tier) {
        return claim(player, tier, false, null, player);
    }

    public boolean forceClaim(
            Player player,
            TierDefinition tier,
            Integer forcedDay,
            CommandSender initiator
    ) {
        return claim(player, tier, true, forcedDay, initiator);
    }

    public ClaimProgress progress(Player player, TierDefinition tier) {
        ClaimKey key = new ClaimKey(player.getUniqueId(), tier.id());
        return storage.get(key).orElseGet(() -> ClaimProgress.fresh(key, player.getName()));
    }

    public int nextClaimDay(Player player, TierDefinition tier) {
        ClaimProgress progress = progress(player, tier);
        long today = clock.currentEpochDay(tier.calendar());
        return effectiveDay(progress, tier, today);
    }

    public boolean claimedToday(Player player, TierDefinition tier) {
        return progress(player, tier).claimedOn(clock.currentEpochDay(tier.calendar()));
    }

    public ClaimStatus status(Player player, TierDefinition tier, int day) {
        ClaimProgress progress = progress(player, tier);
        long today = clock.currentEpochDay(tier.calendar());
        int nextDay = effectiveDay(progress, tier, today);

        if (progress.claimedOn(today)) {
            if (day <= progress.lastClaimedDay()) {
                return ClaimStatus.CLAIMED;
            }
            return day == progress.nextDay() ? ClaimStatus.WAITING : ClaimStatus.LOCKED;
        }
        if (nextDay > tier.cycleLength()) {
            return ClaimStatus.CLAIMED;
        }
        if (day < nextDay) {
            return ClaimStatus.CLAIMED;
        }
        if (day == nextDay) {
            return ClaimStatus.AVAILABLE;
        }
        return ClaimStatus.LOCKED;
    }

    public boolean isPending(Player player, TierDefinition tier) {
        return pending.contains(new ClaimKey(player.getUniqueId(), tier.id()));
    }

    private boolean claim(
            Player player,
            TierDefinition tier,
            boolean forced,
            Integer forcedDay,
            CommandSender initiator
    ) {
        if (!forced && !tierResolver.isEligible(player, tier)) {
            text.send(player, "no-eligible-tier");
            return false;
        }
        ClaimKey key = new ClaimKey(player.getUniqueId(), tier.id());
        if (!pending.add(key)) {
            text.send(player, "claim-pending");
            return false;
        }

        long today = clock.currentEpochDay(tier.calendar());
        ClaimProgress previous = storage.get(key).orElse(null);
        ClaimProgress current = previous == null
                ? ClaimProgress.fresh(key, player.getName())
                : previous;
        if (!forced && current.claimedOn(today)) {
            pending.remove(key);
            text.send(player, "already-claimed", "tier", tier.id());
            return false;
        }

        int day = forcedDay == null ? effectiveDay(current, tier, today) : forcedDay;
        RewardDefinition reward = tier.reward(day);
        if (reward == null) {
            pending.remove(key);
            if (!forced && day > tier.cycleLength()) {
                text.send(player, "cycle-complete", "tier", tier.id());
            } else {
                text.send(
                        player,
                        "invalid-day",
                        "day", Integer.toString(day),
                        "days", Integer.toString(tier.cycleLength())
                );
            }
            return false;
        }
        if (!rewards.canReceive(player, tier, reward)) {
            pending.remove(key);
            text.send(player, "inventory-full");
            return false;
        }

        DailyRewardClaimEvent event = new DailyRewardClaimEvent(player, tier.id(), day, forced);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            pending.remove(key);
            return false;
        }

        ClaimProgress replacement = current.claim(
                today,
                day,
                tier.cycleLength(),
                tier.calendar().cycleAfterLastDay(),
                player.getName(),
                clock.currentTimeMillis()
        );
        if (!storage.compareAndSet(key, previous, replacement)) {
            pending.remove(key);
            text.send(player, "claim-pending");
            return false;
        }

        storage.persist(replacement).whenComplete((ignored, failure) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    pending.remove(key);
                    if (failure != null) {
                        storage.rollbackIfCurrent(key, replacement, previous);
                        plugin.getLogger().severe(
                                "Could not save a reward claim for " + player.getName()
                                        + ": " + rootMessage(failure)
                        );
                        if (player.isOnline()) {
                            text.send(player, "claim-storage-failed");
                        }
                        return;
                    }
                    if (!player.isOnline()) {
                        storage.rollbackIfCurrent(key, replacement, previous);
                        storage.persistRollback(key, previous).exceptionally(rollbackFailure -> {
                            plugin.getLogger().severe(
                                    "Could not roll back a disconnected player's reward claim: "
                                            + rootMessage(rollbackFailure)
                            );
                            return null;
                        });
                        return;
                    }
                    try {
                        rewards.grant(player, tier, reward);
                        text.send(
                                player,
                                "claim-success",
                                "tier", tier.id(),
                                "day", Integer.toString(day)
                        );
                        if (forced && initiator != player) {
                            text.send(
                                    initiator,
                                    "force-success",
                                    "player", player.getName(),
                                    "tier", tier.id(),
                                    "day", Integer.toString(day)
                            );
                        }
                        Bukkit.getPluginManager().callEvent(
                                new DailyRewardClaimedEvent(player, tier.id(), day, forced)
                        );
                        plugin.refreshRewardsMenu(player, tier);
                    } catch (RuntimeException exception) {
                        plugin.getLogger().severe(
                                "A saved reward could not be fully granted to " + player.getName()
                                        + ": " + exception.getMessage()
                        );
                    }
                })
        );
        return true;
    }

    private int effectiveDay(ClaimProgress progress, TierDefinition tier, long today) {
        if (progress.claimedOn(today)) {
            return progress.nextDay();
        }
        boolean missed = progress.lastClaimEpochDay() != ClaimProgress.NEVER_CLAIMED
                && today - progress.lastClaimEpochDay() > 1;
        if (missed && tier.calendar().resetOnMissedDay()) {
            return 1;
        }
        return progress.nextDay();
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return Optional.ofNullable(current.getMessage()).orElse(current.getClass().getSimpleName());
    }
}
