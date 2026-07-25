package com.zpkdxgames.plexondailyrewards.storage;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.model.ClaimKey;
import com.zpkdxgames.plexondailyrewards.model.ClaimProgress;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

public final class ClaimDataStore {
    private static final String HEADER_LINE =
            "operation,uuid,tier,last_claim_epoch_day,next_day,last_claimed_day,"
                    + "streak,total_claims,last_known_name,updated_at_epoch_millis,"
                    + "claim_month,claims_in_month";
    private static final String HEADER = HEADER_LINE + "\n";

    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final Map<ClaimKey, ClaimProgress> progress = new ConcurrentHashMap<>();
    private final AtomicLong appendedUpdates = new AtomicLong();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(task ->
            Thread.ofPlatform()
                    .name("PlexonDailyRewards-Storage")
                    .daemon(true)
                    .unstarted(task)
    );
    private Path dataFile;

    public ClaimDataStore(PlexonDailyRewardsPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
    }

    public void load() throws IOException {
        Path base = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
        dataFile = base.resolve(config.string("storage.file", "data/claims.csv")).normalize();
        if (!dataFile.startsWith(base)) {
            throw new IOException("storage.file must stay inside the PlexonDailyRewards folder");
        }
        Files.createDirectories(dataFile.getParent());
        if (!Files.exists(dataFile)) {
            Files.writeString(
                    dataFile,
                    HEADER,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE
            );
            return;
        }

        long validRows = 0;
        boolean migrationNeeded = false;
        long lineNumber = 1;
        try (BufferedReader reader = Files.newBufferedReader(dataFile, StandardCharsets.UTF_8)) {
            String header = reader.readLine();
            if (header == null) {
                Files.writeString(
                        dataFile,
                        HEADER,
                        StandardCharsets.UTF_8,
                        StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE
                );
                return;
            }
            migrationNeeded = !HEADER_LINE.equals(header);
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                try {
                    List<String> columns = parseCsv(line);
                    migrationNeeded |= columns.size() == 10;
                    applyLoadedRow(columns);
                    validRows++;
                } catch (RuntimeException exception) {
                    plugin.getLogger().warning(
                            "Skipping malformed claim-data row " + lineNumber + ": " + exception.getMessage()
                    );
                }
            }
        }
        appendedUpdates.set(Math.max(0, validRows - progress.size()));
        if (migrationNeeded) {
            compact();
            plugin.getLogger().info("Migrated claim data to the monthly-count storage format.");
        }
        plugin.getLogger().info("Loaded " + progress.size() + " daily-reward progress record(s).");
    }

    public Optional<ClaimProgress> get(ClaimKey key) {
        return Optional.ofNullable(progress.get(key));
    }

    public List<ClaimProgress> snapshot() {
        return progress.values().stream()
                .sorted(Comparator.comparing((ClaimProgress value) -> value.key().playerId())
                        .thenComparing(value -> value.key().tierId()))
                .toList();
    }

    public synchronized boolean compareAndSet(
            ClaimKey key,
            ClaimProgress expected,
            ClaimProgress replacement
    ) {
        ClaimProgress current = progress.get(key);
        if (!Objects.equals(current, expected)) {
            return false;
        }
        progress.put(key, replacement);
        return true;
    }

    public synchronized void rollbackIfCurrent(
            ClaimKey key,
            ClaimProgress failedValue,
            ClaimProgress previousValue
    ) {
        if (!Objects.equals(progress.get(key), failedValue)) {
            return;
        }
        if (previousValue == null) {
            progress.remove(key);
        } else {
            progress.put(key, previousValue);
        }
    }

    public CompletableFuture<Void> persist(ClaimProgress value) {
        return CompletableFuture.runAsync(() -> {
            try {
                append(upsertLine(value));
                maybeCompact();
            } catch (IOException exception) {
                throw new CompletionException(exception);
            }
        }, writer);
    }

    public CompletableFuture<Void> persistRollback(ClaimKey key, ClaimProgress previousValue) {
        return CompletableFuture.runAsync(() -> {
            try {
                if (previousValue == null) {
                    append(deleteLine(key, System.currentTimeMillis()));
                } else {
                    append(upsertLine(previousValue));
                }
                maybeCompact();
            } catch (IOException exception) {
                throw new CompletionException(exception);
            }
        }, writer);
    }

    public CompletableFuture<Integer> reset(UUID playerId, String tierId) {
        Predicate<ClaimKey> matches = key ->
                key.playerId().equals(playerId)
                        && (tierId == null || key.tierId().equalsIgnoreCase(tierId));
        List<ClaimProgress> removed;
        synchronized (this) {
            removed = progress.entrySet().stream()
                    .filter(entry -> matches.test(entry.getKey()))
                    .map(Map.Entry::getValue)
                    .toList();
            removed.forEach(value -> progress.remove(value.key(), value));
        }
        if (removed.isEmpty()) {
            return CompletableFuture.completedFuture(0);
        }
        return CompletableFuture.supplyAsync(() -> {
            try {
                for (ClaimProgress value : removed) {
                    append(deleteLine(value.key(), System.currentTimeMillis()));
                }
                maybeCompact();
                return removed.size();
            } catch (IOException exception) {
                synchronized (this) {
                    removed.forEach(value -> progress.putIfAbsent(value.key(), value));
                }
                throw new CompletionException(exception);
            }
        }, writer);
    }

    public CompletableFuture<Void> compactAsync() {
        return CompletableFuture.runAsync(() -> {
            try {
                compact();
            } catch (IOException exception) {
                throw new CompletionException(exception);
            }
        }, writer);
    }

    public void close() {
        writer.shutdown();
        long seconds = Math.max(1, config.longValue("storage.shutdown-wait-seconds", 10));
        try {
            if (!writer.awaitTermination(seconds, TimeUnit.SECONDS)) {
                plugin.getLogger().warning("Timed out while waiting for daily-reward data writes.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            plugin.getLogger().warning("Interrupted while waiting for daily-reward data writes.");
        }
    }

    public int size() {
        return progress.size();
    }

    public Optional<UUID> findPlayerId(String nameOrUuid) {
        try {
            return Optional.of(UUID.fromString(nameOrUuid));
        } catch (IllegalArgumentException ignored) {
            return progress.values().stream()
                    .filter(value -> value.lastKnownName().equalsIgnoreCase(nameOrUuid))
                    .max(Comparator.comparingLong(ClaimProgress::updatedAtEpochMillis))
                    .map(value -> value.key().playerId());
        }
    }

    private void applyLoadedRow(List<String> columns) {
        if (columns.size() != 10 && columns.size() != 12) {
            throw new IllegalArgumentException("expected 10 or 12 columns, found " + columns.size());
        }
        String operation = columns.get(0);
        ClaimKey key = new ClaimKey(UUID.fromString(columns.get(1)), columns.get(2));
        if (operation.equals("DELETE")) {
            progress.remove(key);
            return;
        }
        if (!operation.equals("UPSERT")) {
            throw new IllegalArgumentException("unknown operation '" + operation + "'");
        }
        long lastClaimEpochDay = Long.parseLong(columns.get(3));
        int claimMonth = columns.size() == 12 ? Integer.parseInt(columns.get(10)) : 0;
        int claimsInMonth = columns.size() == 12 ? Integer.parseInt(columns.get(11)) : 0;
        if (columns.size() == 10 && lastClaimEpochDay != ClaimProgress.NEVER_CLAIMED) {
            java.time.LocalDate lastClaimDate = java.time.LocalDate.ofEpochDay(lastClaimEpochDay);
            claimMonth = lastClaimDate.getYear() * 100 + lastClaimDate.getMonthValue();
            claimsInMonth = 1;
        }
        ClaimProgress value = new ClaimProgress(
                key,
                lastClaimEpochDay,
                Integer.parseInt(columns.get(4)),
                Integer.parseInt(columns.get(5)),
                Integer.parseInt(columns.get(6)),
                Long.parseLong(columns.get(7)),
                columns.get(8),
                Long.parseLong(columns.get(9)),
                claimMonth,
                claimsInMonth
        );
        progress.put(key, value);
    }

    private void append(String line) throws IOException {
        byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
        try (FileChannel channel = FileChannel.open(
                dataFile,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
                StandardOpenOption.APPEND
        )) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) {
                channel.write(buffer);
            }
            if (config.bool("storage.fsync-each-claim", true)) {
                channel.force(false);
            }
        }
        appendedUpdates.incrementAndGet();
    }

    private void maybeCompact() throws IOException {
        long threshold = Math.max(
                100,
                config.longValue("storage.compaction-threshold-updates", 10000)
        );
        if (appendedUpdates.get() >= threshold) {
            compact();
        }
    }

    private void compact() throws IOException {
        Path temporary = dataFile.resolveSibling(dataFile.getFileName() + ".tmp");
        List<ClaimProgress> values = snapshot();
        try (BufferedWriter output = Files.newBufferedWriter(
                temporary,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
        )) {
            output.write(HEADER);
            for (ClaimProgress value : values) {
                output.write(upsertLine(value));
            }
        }
        try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
        try {
            Files.move(
                    temporary,
                    dataFile,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
            );
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, dataFile, StandardCopyOption.REPLACE_EXISTING);
        }
        appendedUpdates.set(0);
    }

    private static String upsertLine(ClaimProgress value) {
        return csv(
                "UPSERT",
                value.key().playerId().toString(),
                value.key().tierId(),
                Long.toString(value.lastClaimEpochDay()),
                Integer.toString(value.nextDay()),
                Integer.toString(value.lastClaimedDay()),
                Integer.toString(value.streak()),
                Long.toString(value.totalClaims()),
                value.lastKnownName(),
                Long.toString(value.updatedAtEpochMillis()),
                Integer.toString(value.claimMonth()),
                Integer.toString(value.claimsInMonth())
        );
    }

    private static String deleteLine(ClaimKey key, long timestamp) {
        return csv(
                "DELETE",
                key.playerId().toString(),
                key.tierId(),
                "0",
                "1",
                "0",
                "0",
                "0",
                "",
                Long.toString(timestamp),
                "0",
                "0"
        );
    }

    private static String csv(String... values) {
        StringBuilder output = new StringBuilder();
        for (int index = 0; index < values.length; index++) {
            if (index > 0) {
                output.append(',');
            }
            String value = values[index] == null ? "" : values[index];
            boolean quote = value.indexOf(',') >= 0 || value.indexOf('"') >= 0
                    || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
            if (quote) {
                output.append('"').append(value.replace("\"", "\"\"")).append('"');
            } else {
                output.append(value);
            }
        }
        return output.append('\n').toString();
    }

    static List<String> parseCsv(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < line.length(); index++) {
            char character = line.charAt(index);
            if (quoted) {
                if (character == '"' && index + 1 < line.length() && line.charAt(index + 1) == '"') {
                    current.append('"');
                    index++;
                } else if (character == '"') {
                    quoted = false;
                } else {
                    current.append(character);
                }
            } else if (character == ',') {
                values.add(current.toString());
                current.setLength(0);
            } else if (character == '"' && current.isEmpty()) {
                quoted = true;
            } else {
                current.append(character);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("unterminated quoted field");
        }
        values.add(current.toString());
        return values;
    }
}
