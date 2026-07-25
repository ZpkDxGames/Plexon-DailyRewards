package com.zpkdxgames.plexondailyrewards.service;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.event.DailyRewardClaimEvent;
import com.zpkdxgames.plexondailyrewards.event.DailyRewardClaimedEvent;
import com.zpkdxgames.plexondailyrewards.message.TextService;
import com.zpkdxgames.plexondailyrewards.model.ClaimKey;
import com.zpkdxgames.plexondailyrewards.model.ClaimProgress;
import com.zpkdxgames.plexondailyrewards.model.ClaimStatus;
import com.zpkdxgames.plexondailyrewards.model.AvailabilityResult;
import com.zpkdxgames.plexondailyrewards.model.RewardDefinition;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import com.zpkdxgames.plexondailyrewards.storage.ClaimDataStore;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class ClaimService {
    private final PlexonDailyRewardsPlugin plugin;
    private final TextService text;
    private final TierResolver tierResolver;
    private final ClaimDataStore storage;
    private final RewardService rewards;
    private final DailyClock clock;
    private final AvailabilityService availability;
    private final Set<ClaimKey> pending = ConcurrentHashMap.newKeySet();
    private volatile Consumer<UUID> cacheInvalidator = ignored -> {
    };

    public ClaimService(
            PlexonDailyRewardsPlugin plugin,
            TextService text,
            TierResolver tierResolver,
            ClaimDataStore storage,
            RewardService rewards,
            DailyClock clock,
            AvailabilityService availability
    ) {
        this.plugin = plugin;
        this.text = text;
        this.tierResolver = tierResolver;
        this.storage = storage;
        this.rewards = rewards;
        this.clock = clock;
        this.availability = availability;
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

    public int claimAll(Player player) {
        int started = 0;
        for (TierDefinition tier : tierResolver.eligibleTiers(player)) {
            int day = nextClaimDay(player, tier);
            if (claimedToday(player, tier)
                    || isPending(player, tier)
                    || !availability(player, tier).available()
                    || tier.reward(day) == null) {
                continue;
            }
            if (claim(player, tier)) {
                started++;
            }
        }
        if (started == 0) {
            text.send(player, "nothing-to-claim");
        } else {
            text.send(player, "claim-all-started", "count", Integer.toString(started));
        }
        return started;
    }

    public void setCacheInvalidator(Consumer<UUID> invalidator) {
        cacheInvalidator = invalidator == null ? ignored -> {
        } : invalidator;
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
            return availability(player, tier).available()
                    ? ClaimStatus.AVAILABLE
                    : ClaimStatus.UNAVAILABLE;
        }
        return ClaimStatus.LOCKED;
    }

    public boolean isPending(Player player, TierDefinition tier) {
        return pending.contains(new ClaimKey(player.getUniqueId(), tier.id()));
    }

    public int pendingCount() {
        return pending.size();
    }

    public AvailabilityResult availability(Player player, TierDefinition tier) {
        return availability.evaluate(player, tier);
    }

    private boolean claim(
            Player player,
            TierDefinition tier,
            boolean forced,
            Integer forcedDay,
        CommandSender initiator
    ) {
        if (!forced && !tierResolver.isEligible(player, tier)) {
            sendTierMessage(player, player, "no-eligible-tier", tier);
            return false;
        }
        if (!forced) {
            AvailabilityResult result = availability(player, tier);
            if (!result.available()) {
                sendTierMessage(
                        player,
                        player,
                        "availability-closed",
                        tier,
                        "availability_reason", result.reason().name().toLowerCase(java.util.Locale.ROOT),
                        "window_start", Integer.toString(result.windowStartDay()),
                        "window_end", Integer.toString(result.windowEndDay()),
                        "monthly_claims", Integer.toString(result.claimsThisMonth()),
                        "monthly_claim_limit", Integer.toString(result.monthlyClaimLimit())
                );
                return false;
            }
        }
        ClaimKey key = new ClaimKey(player.getUniqueId(), tier.id());
        if (!pending.add(key)) {
            sendTierMessage(player, player, "claim-pending", tier);
            return false;
        }

        long today = clock.currentEpochDay(tier.calendar());
        ClaimProgress previous = storage.get(key).orElse(null);
        ClaimProgress current = previous == null
                ? ClaimProgress.fresh(key, player.getName())
                : previous;
        if (!forced && current.claimedOn(today)) {
            pending.remove(key);
            sendTierMessage(player, player, "already-claimed", tier);
            return false;
        }

        int day = forcedDay == null ? effectiveDay(current, tier, today) : forcedDay;
        RewardDefinition reward = tier.reward(day);
        if (reward == null) {
            pending.remove(key);
            if (!forced && day > tier.cycleLength()) {
                sendTierMessage(player, player, "cycle-complete", tier);
            } else {
                sendTierMessage(
                        player,
                        player,
                        "invalid-day",
                        tier,
                        "day", Integer.toString(day),
                        "days", Integer.toString(tier.cycleLength())
                );
            }
            return false;
        }
        ClaimProgress replacement = current.claim(
                today,
                day,
                tier.cycleLength(),
                tier.calendar().cycleAfterLastDay(),
                player.getName(),
                clock.currentTimeMillis(),
                clock.currentMonthKey(tier.calendar())
        );
        if (!rewards.canReceive(player, tier, reward, replacement)) {
            pending.remove(key);
            sendTierMessage(player, player, "inventory-full", tier);
            return false;
        }

        DailyRewardClaimEvent event = new DailyRewardClaimEvent(player, tier.id(), day, forced);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            pending.remove(key);
            return false;
        }

        if (!storage.compareAndSet(key, previous, replacement)) {
            pending.remove(key);
            sendTierMessage(player, player, "claim-pending", tier);
            return false;
        }
        cacheInvalidator.accept(player.getUniqueId());

        storage.persist(replacement).whenComplete((ignored, failure) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    pending.remove(key);
                    cacheInvalidator.accept(player.getUniqueId());
                    if (failure != null) {
                        storage.rollbackIfCurrent(key, replacement, previous);
                        plugin.getLogger().severe(
                                "Could not save a reward claim for " + player.getName()
                                        + ": " + rootMessage(failure)
                        );
                        if (player.isOnline()) {
                            sendTierMessage(player, player, "claim-storage-failed", tier);
                        }
                        return;
                    }
                    if (!player.isOnline()) {
                        storage.rollbackIfCurrent(key, replacement, previous);
                        cacheInvalidator.accept(player.getUniqueId());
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
                        rewards.grant(player, tier, reward, replacement);
                        sendTierMessage(
                                player,
                                player,
                                "claim-success",
                                tier,
                                "day", Integer.toString(day)
                        );
                        if (forced && initiator != player) {
                            sendTierMessage(
                                    initiator,
                                    player,
                                    "force-success",
                                    tier,
                                    "player", player.getName(),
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

    private void sendTierMessage(
            CommandSender recipient,
            Player subject,
            String path,
            TierDefinition tier,
            String... additional
    ) {
        if (additional.length % 2 != 0) {
            throw new IllegalArgumentException("Placeholder values must be key/value pairs");
        }
        ClaimProgress progress = progress(subject, tier);
        int nextDay = nextClaimDay(subject, tier);
        boolean claimedToday = claimedToday(subject, tier);
        boolean claimPending = isPending(subject, tier);
        AvailabilityResult availabilityResult = availability(subject, tier);
        Map<String, String> plain = new LinkedHashMap<>(text.placeholders(
                "player", subject.getName(),
                "player_name", subject.getName(),
                "uuid", subject.getUniqueId().toString(),
                "player_uuid", subject.getUniqueId().toString(),
                "world", subject.getWorld().getName(),
                "tier", tier.id(),
                "tier_id", tier.id(),
                "day", Integer.toString(nextDay),
                "next_day", Integer.toString(nextDay),
                "cycle_days", Integer.toString(tier.cycleLength()),
                "last_claimed_day", Integer.toString(progress.lastClaimedDay()),
                "streak", Integer.toString(progress.streak()),
                "total_claims", Long.toString(progress.totalClaims()),
                "claimed_today", claimedToday ? "yes" : "no",
                "pending", claimPending ? "yes" : "no",
                "availability", availabilityResult.available() ? "yes" : "no",
                "availability_reason",
                availabilityResult.reason().name().toLowerCase(java.util.Locale.ROOT),
                "month_day", Integer.toString(availabilityResult.rewardDate().getDayOfMonth()),
                "month_days", Integer.toString(
                        java.time.YearMonth.from(availabilityResult.rewardDate()).lengthOfMonth()
                ),
                "monthly_claims", Integer.toString(availabilityResult.claimsThisMonth()),
                "monthly_claim_limit", Integer.toString(availabilityResult.monthlyClaimLimit()),
                "monthly_claims_left", Integer.toString(availabilityResult.claimsRemaining()),
                "window_start", Integer.toString(availabilityResult.windowStartDay()),
                "window_end", Integer.toString(availabilityResult.windowEndDay()),
                "timezone", tier.calendar().zoneId().getId(),
                "reset_hour", Integer.toString(tier.calendar().resetHour())
        ));
        for (int index = 0; index < additional.length; index += 2) {
            plain.put(additional[index], additional[index + 1]);
        }
        Map<String, String> parsed = new LinkedHashMap<>(tier.placeholders());
        parsed.put("tier_display", tier.displayName());
        text.send(recipient, path, Map.copyOf(plain), Map.copyOf(parsed));
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return Optional.ofNullable(current.getMessage()).orElse(current.getClass().getSimpleName());
    }
}
