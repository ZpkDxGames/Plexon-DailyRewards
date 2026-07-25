package com.zpkdxgames.plexondailyrewards.storage;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.model.OverrideState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.InvalidConfigurationException;

import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.UnaryOperator;

public final class RuntimeSettingsStore {
    public static final GlobalOverride DEFAULT_GLOBAL =
            new GlobalOverride(OverrideState.INHERIT, OverrideState.INHERIT, -1, -1, -1);
    public static final TierOverride DEFAULT_TIER =
            new TierOverride(OverrideState.INHERIT, OverrideState.INHERIT, -1, -1, -1);

    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(task ->
            Thread.ofPlatform()
                    .name("PlexonDailyRewards-Settings")
                    .daemon(true)
                    .unstarted(task)
    );
    private volatile Snapshot snapshot = new Snapshot(DEFAULT_GLOBAL, Map.of(), Map.of());
    private volatile Runnable changeListener = () -> {
    };
    private Path file;

    public RuntimeSettingsStore(PlexonDailyRewardsPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
    }

    public synchronized boolean load() {
        try {
            awaitPendingWrites();
            Path base = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
            file = base.resolve(config.string("availability.runtime-settings-file", "runtime-settings.yml"))
                    .normalize();
            if (!file.startsWith(base)) {
                throw new IOException("availability.runtime-settings-file must stay inside the plugin folder");
            }
            Files.createDirectories(file.getParent());
            Snapshot loaded = Files.isRegularFile(file)
                    ? read(file.toFile())
                    : new Snapshot(DEFAULT_GLOBAL, Map.of(), Map.of());
            snapshot = loaded;
            if (!Files.exists(file)) {
                saveSnapshot(loaded, file);
            }
            return true;
        } catch (IOException | RuntimeException exception) {
            plugin.getLogger().severe("Could not load in-game settings: " + exception.getMessage());
            return false;
        }
    }

    private void awaitPendingWrites() throws IOException {
        try {
            writer.submit(() -> {
            }).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted while waiting for pending settings writes", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new IOException("timed out while waiting for pending settings writes", exception);
        }
    }

    public Snapshot snapshot() {
        return snapshot;
    }

    public GlobalOverride global() {
        return snapshot.global();
    }

    public OverrideState worldState(String world) {
        if (world == null) {
            return OverrideState.INHERIT;
        }
        return snapshot.worlds().getOrDefault(world.toLowerCase(Locale.ROOT), OverrideState.INHERIT);
    }

    public TierOverride tier(String tierId) {
        if (tierId == null) {
            return DEFAULT_TIER;
        }
        return snapshot.tiers().getOrDefault(tierId.toLowerCase(Locale.ROOT), DEFAULT_TIER);
    }

    public void setChangeListener(Runnable listener) {
        changeListener = listener == null ? () -> {
        } : listener;
    }

    public void setGlobalState(OverrideState state) {
        mutate(current -> new Snapshot(
                new GlobalOverride(
                        state,
                        current.global().monthlyWindow(),
                        current.global().startDay(),
                        current.global().endDay(),
                        current.global().monthlyClaimLimit()
                ),
                current.worlds(),
                current.tiers()
        ));
    }

    public void setGlobalWindow(OverrideState state) {
        mutate(current -> new Snapshot(
                new GlobalOverride(
                        current.global().state(),
                        state,
                        current.global().startDay(),
                        current.global().endDay(),
                        current.global().monthlyClaimLimit()
                ),
                current.worlds(),
                current.tiers()
        ));
    }

    public void setGlobalStartDay(int value) {
        mutate(current -> new Snapshot(
                new GlobalOverride(
                        current.global().state(),
                        current.global().monthlyWindow(),
                        normalizeDay(value),
                        current.global().endDay(),
                        current.global().monthlyClaimLimit()
                ),
                current.worlds(),
                current.tiers()
        ));
    }

    public void setGlobalEndDay(int value) {
        mutate(current -> new Snapshot(
                new GlobalOverride(
                        current.global().state(),
                        current.global().monthlyWindow(),
                        current.global().startDay(),
                        normalizeDay(value),
                        current.global().monthlyClaimLimit()
                ),
                current.worlds(),
                current.tiers()
        ));
    }

    public void setGlobalLimit(int value) {
        mutate(current -> new Snapshot(
                new GlobalOverride(
                        current.global().state(),
                        current.global().monthlyWindow(),
                        current.global().startDay(),
                        current.global().endDay(),
                        normalizeLimit(value)
                ),
                current.worlds(),
                current.tiers()
        ));
    }

    public void setWorld(String world, OverrideState state) {
        String key = world.toLowerCase(Locale.ROOT);
        mutate(current -> {
            Map<String, OverrideState> values = new LinkedHashMap<>(current.worlds());
            if (state == null || state == OverrideState.INHERIT) {
                values.remove(key);
            } else {
                values.put(key, state);
            }
            return new Snapshot(current.global(), values, current.tiers());
        });
    }

    public void setTierState(String tierId, OverrideState state) {
        updateTier(tierId, current -> new TierOverride(
                state,
                current.monthlyWindow(),
                current.startDay(),
                current.endDay(),
                current.monthlyClaimLimit()
        ));
    }

    public void setTierWindow(String tierId, OverrideState state) {
        updateTier(tierId, current -> new TierOverride(
                current.state(),
                state,
                current.startDay(),
                current.endDay(),
                current.monthlyClaimLimit()
        ));
    }

    public void setTierStartDay(String tierId, int value) {
        updateTier(tierId, current -> new TierOverride(
                current.state(),
                current.monthlyWindow(),
                normalizeDay(value),
                current.endDay(),
                current.monthlyClaimLimit()
        ));
    }

    public void setTierEndDay(String tierId, int value) {
        updateTier(tierId, current -> new TierOverride(
                current.state(),
                current.monthlyWindow(),
                current.startDay(),
                normalizeDay(value),
                current.monthlyClaimLimit()
        ));
    }

    public void setTierLimit(String tierId, int value) {
        updateTier(tierId, current -> new TierOverride(
                current.state(),
                current.monthlyWindow(),
                current.startDay(),
                current.endDay(),
                normalizeLimit(value)
        ));
    }

    public void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) {
                plugin.getLogger().warning("Timed out while saving in-game settings.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            plugin.getLogger().warning("Interrupted while saving in-game settings.");
        }
    }

    private void updateTier(String tierId, UnaryOperator<TierOverride> operation) {
        String key = tierId.toLowerCase(Locale.ROOT);
        mutate(current -> {
            Map<String, TierOverride> values = new LinkedHashMap<>(current.tiers());
            TierOverride updated = operation.apply(values.getOrDefault(key, DEFAULT_TIER));
            if (updated.equals(DEFAULT_TIER)) {
                values.remove(key);
            } else {
                values.put(key, updated);
            }
            return new Snapshot(current.global(), current.worlds(), values);
        });
    }

    private synchronized void mutate(UnaryOperator<Snapshot> operation) {
        Snapshot updated = operation.apply(snapshot);
        snapshot = updated;
        changeListener.run();
        Path destination = file;
        writer.execute(() -> {
            try {
                saveSnapshot(updated, destination);
            } catch (IOException | RuntimeException exception) {
                plugin.getLogger().severe("Could not save in-game settings: " + exception.getMessage());
            }
        });
    }

    private Snapshot read(File source) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(source);
        } catch (InvalidConfigurationException exception) {
            throw new IOException("runtime settings YAML is invalid: " + exception.getMessage(), exception);
        }
        int version = yaml.getInt("config-version", 1);
        if (version != 1) {
            throw new IOException("unsupported runtime settings config-version " + version);
        }
        GlobalOverride global = new GlobalOverride(
                OverrideState.parse(yaml.getString("global.state", "INHERIT")),
                OverrideState.parse(yaml.getString("global.monthly-window", "INHERIT")),
                normalizeDay(yaml.getInt("global.start-day", -1)),
                normalizeDay(yaml.getInt("global.end-day", -1)),
                normalizeLimit(yaml.getInt("global.monthly-claim-limit", -1))
        );

        Map<String, OverrideState> worlds = new LinkedHashMap<>();
        for (Map<?, ?> entry : yaml.getMapList("world-overrides")) {
            Object configuredWorld = entry.containsKey("world") ? entry.get("world") : "";
            Object configuredState = entry.containsKey("state") ? entry.get("state") : "INHERIT";
            String world = String.valueOf(configuredWorld).trim().toLowerCase(Locale.ROOT);
            OverrideState state = OverrideState.parse(String.valueOf(configuredState));
            if (!world.isEmpty() && state != OverrideState.INHERIT) {
                worlds.put(world, state);
            }
        }

        Map<String, TierOverride> tiers = new LinkedHashMap<>();
        var section = yaml.getConfigurationSection("tier-overrides");
        if (section != null) {
            for (String configuredId : section.getKeys(false)) {
                String id = configuredId.toLowerCase(Locale.ROOT);
                TierOverride value = new TierOverride(
                        OverrideState.parse(section.getString(configuredId + ".state", "INHERIT")),
                        OverrideState.parse(section.getString(configuredId + ".monthly-window", "INHERIT")),
                        normalizeDay(section.getInt(configuredId + ".start-day", -1)),
                        normalizeDay(section.getInt(configuredId + ".end-day", -1)),
                        normalizeLimit(section.getInt(configuredId + ".monthly-claim-limit", -1))
                );
                if (!value.equals(DEFAULT_TIER)) {
                    tiers.put(id, value);
                }
            }
        }
        return new Snapshot(global, worlds, tiers);
    }

    private void saveSnapshot(Snapshot value, Path destination) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of(
                "Plexon DailyRewards in-game overrides.",
                "INHERIT falls back to config.yml or the tier's config.yml."
        ));
        yaml.set("config-version", 1);
        yaml.set("global.state", value.global().state().name());
        yaml.set("global.monthly-window", value.global().monthlyWindow().name());
        yaml.set("global.start-day", value.global().startDay());
        yaml.set("global.end-day", value.global().endDay());
        yaml.set("global.monthly-claim-limit", value.global().monthlyClaimLimit());

        List<Map<String, Object>> worldValues = new ArrayList<>();
        value.worlds().forEach((world, state) -> worldValues.add(
                Map.of("world", world, "state", state.name())
        ));
        yaml.set("world-overrides", worldValues);
        value.tiers().forEach((id, override) -> {
            String path = "tier-overrides." + id;
            yaml.set(path + ".state", override.state().name());
            yaml.set(path + ".monthly-window", override.monthlyWindow().name());
            yaml.set(path + ".start-day", override.startDay());
            yaml.set(path + ".end-day", override.endDay());
            yaml.set(path + ".monthly-claim-limit", override.monthlyClaimLimit());
        });

        Path temporary = destination.resolveSibling(destination.getFileName() + ".tmp");
        Files.writeString(
                temporary,
                yaml.saveToString(),
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
        );
        try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
        try {
            Files.move(
                    temporary,
                    destination,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
            );
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static int normalizeDay(int value) {
        return value < 1 ? -1 : Math.min(31, value);
    }

    private static int normalizeLimit(int value) {
        return value < 0 ? -1 : Math.min(31, value);
    }

    public record Snapshot(
            GlobalOverride global,
            Map<String, OverrideState> worlds,
            Map<String, TierOverride> tiers
    ) {
        public Snapshot {
            global = global == null ? DEFAULT_GLOBAL : global;
            worlds = worlds == null ? Map.of() : Map.copyOf(worlds);
            tiers = tiers == null ? Map.of() : Map.copyOf(tiers);
        }
    }

    public record GlobalOverride(
            OverrideState state,
            OverrideState monthlyWindow,
            int startDay,
            int endDay,
            int monthlyClaimLimit
    ) {
        public GlobalOverride {
            state = state == null ? OverrideState.INHERIT : state;
            monthlyWindow = monthlyWindow == null ? OverrideState.INHERIT : monthlyWindow;
            startDay = normalizeDay(startDay);
            endDay = normalizeDay(endDay);
            monthlyClaimLimit = normalizeLimit(monthlyClaimLimit);
        }
    }

    public record TierOverride(
            OverrideState state,
            OverrideState monthlyWindow,
            int startDay,
            int endDay,
            int monthlyClaimLimit
    ) {
        public TierOverride {
            state = state == null ? OverrideState.INHERIT : state;
            monthlyWindow = monthlyWindow == null ? OverrideState.INHERIT : monthlyWindow;
            startDay = normalizeDay(startDay);
            endDay = normalizeDay(endDay);
            monthlyClaimLimit = normalizeLimit(monthlyClaimLimit);
        }
    }
}
