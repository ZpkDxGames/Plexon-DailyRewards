package com.zpkdxgames.plexondailyrewards.message;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.integration.ExternalPlaceholderBridge;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Pattern;

public final class TextService {
    private static final Pattern VALID_TAG = Pattern.compile("[a-z0-9_-]{1,64}");
    private static final Map<String, String> MESSAGE_FALLBACKS = Map.of(
            "claim-all-started",
            "<prefix><green>Started <white><count></white> reward claims.",
            "nothing-to-claim",
            "<prefix><yellow>You have no available rewards to claim."
    );

    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final Set<Integer> warnedInputs = ConcurrentHashMap.newKeySet();
    private volatile MiniMessage miniMessage = MiniMessage.miniMessage();
    private volatile Map<String, String> customPlaceholders = Map.of();
    private volatile boolean customMayContainExternalPlaceholders;
    private volatile ExternalPlaceholderBridge externalBridge = ExternalPlaceholderBridge.none();

    public TextService(PlexonDailyRewardsPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
        reload();
    }

    public synchronized void reload() {
        MiniMessage.Builder builder = MiniMessage.builder()
                .strict(config.bool("text.minimessage.strict", false));
        if (config.bool("text.minimessage.debug", false)) {
            builder.debug(message -> plugin.getLogger().warning("[MiniMessage] " + message));
        }
        miniMessage = builder.build();
        customPlaceholders = config.customPlaceholders();
        customMayContainExternalPlaceholders = customPlaceholders.values().stream()
                .anyMatch(TextService::containsExternalPlaceholder);
        warnedInputs.clear();
    }

    public void setExternalBridge(ExternalPlaceholderBridge bridge) {
        externalBridge = bridge == null ? ExternalPlaceholderBridge.none() : bridge;
    }

    public Component component(String input, Map<String, String> placeholders) {
        return component(input, null, placeholders, Map.of());
    }

    public Component component(String input, String... keyValues) {
        return component(input, placeholders(keyValues));
    }

    public Component component(
            String input,
            CommandSender viewer,
            Map<String, String> plainPlaceholders
    ) {
        return component(input, viewer, plainPlaceholders, Map.of());
    }

    public Component component(String input, CommandSender viewer, String... keyValues) {
        return component(input, viewer, placeholders(keyValues), Map.of());
    }

    public Component component(
            String input,
            CommandSender viewer,
            Map<String, String> plainPlaceholders,
            Map<String, String> parsedPlaceholders
    ) {
        return render(input, viewer, plainPlaceholders, parsedPlaceholders, true);
    }

    public List<Component> components(List<String> lines, Map<String, String> placeholders) {
        return components(lines, null, placeholders, Map.of());
    }

    public List<Component> components(List<String> lines, String... keyValues) {
        return components(lines, placeholders(keyValues));
    }

    public List<Component> components(
            List<String> lines,
            CommandSender viewer,
            Map<String, String> plainPlaceholders,
            Map<String, String> parsedPlaceholders
    ) {
        List<Component> result = new ArrayList<>(lines.size());
        for (String line : lines) {
            result.add(component(line, viewer, plainPlaceholders, parsedPlaceholders));
        }
        return List.copyOf(result);
    }

    public void send(CommandSender sender, String messagePath, String... keyValues) {
        String raw = message(messagePath);
        if (!raw.isBlank()) {
            sender.sendMessage(component(raw, sender, keyValues));
        }
    }

    public void send(
            CommandSender sender,
            String messagePath,
            Map<String, String> plainPlaceholders,
            Map<String, String> parsedPlaceholders
    ) {
        String raw = message(messagePath);
        if (!raw.isBlank()) {
            sender.sendMessage(component(raw, sender, plainPlaceholders, parsedPlaceholders));
        }
    }

    public void sendRaw(CommandSender sender, String raw, String... keyValues) {
        if (raw != null && !raw.isBlank()) {
            sender.sendMessage(component(raw, sender, keyValues));
        }
    }

    public void sendRaw(
            CommandSender sender,
            String raw,
            Map<String, String> plainPlaceholders,
            Map<String, String> parsedPlaceholders
    ) {
        if (raw != null && !raw.isBlank()) {
            sender.sendMessage(component(raw, sender, plainPlaceholders, parsedPlaceholders));
        }
    }

    public void sendList(CommandSender sender, String messagePath, String... keyValues) {
        for (String line : config.stringList("messages." + messagePath)) {
            sender.sendMessage(component(line, sender, keyValues));
        }
    }

    public void sendList(
            CommandSender sender,
            String messagePath,
            List<String> fallback,
            Map<String, String> plainPlaceholders,
            Map<String, String> parsedPlaceholders
    ) {
        List<String> lines = config.stringList("messages." + messagePath);
        if (lines.isEmpty()) {
            lines = fallback;
        }
        for (String line : lines) {
            sender.sendMessage(component(line, sender, plainPlaceholders, parsedPlaceholders));
        }
    }

    public String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    public String plainFragment(String miniMessageInput) {
        return plain(render(miniMessageInput, null, Map.of(), Map.of(), false));
    }

    public String plainFragment(
            String miniMessageInput,
            CommandSender viewer,
            Map<String, String> plainPlaceholders,
            Map<String, String> parsedPlaceholders
    ) {
        return plain(render(
                miniMessageInput,
                viewer,
                plainPlaceholders,
                parsedPlaceholders,
                false
        ));
    }

    public String command(
            Player player,
            String input,
            Map<String, String> plainPlaceholders,
            Map<String, String> parsedPlaceholders
    ) {
        String result = input == null ? "" : input;
        Map<String, String> mergedPlain = automaticPlain(player);
        addNormalized(mergedPlain, plainPlaceholders);
        for (Map.Entry<String, String> entry : mergedPlain.entrySet()) {
            result = replaceCommandToken(result, entry.getKey(), entry.getValue());
        }

        Map<String, String> mergedParsed = new LinkedHashMap<>(customPlaceholders);
        addNormalized(mergedParsed, parsedPlaceholders);
        for (Map.Entry<String, String> entry : mergedParsed.entrySet()) {
            String replacement = plain(render(
                    entry.getValue(),
                    player,
                    mergedPlain,
                    mergedParsed,
                    false
            ));
            result = replaceCommandToken(result, entry.getKey(), replacement);
        }

        ExternalPlaceholderBridge bridge = externalBridge;
        if (player != null
                && config.bool("text.placeholderapi.enabled", true)
                && bridge.active()
                && containsExternalPlaceholder(result)) {
            result = bridge.replace(player, result);
        }
        return result;
    }

    public boolean externalPlaceholdersActive() {
        return config.bool("text.placeholderapi.enabled", true) && externalBridge.active();
    }

    public int customPlaceholderCount() {
        return customPlaceholders.size();
    }

    public Map<String, String> placeholders(String... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("Placeholder arguments must be key/value pairs");
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (int index = 0; index < keyValues.length; index += 2) {
            values.put(keyValues[index], keyValues[index + 1]);
        }
        return values;
    }

    private String message(String path) {
        return config.string(
                "messages." + path,
                MESSAGE_FALLBACKS.getOrDefault(path, "")
        );
    }

    private Component render(
            String input,
            CommandSender viewer,
            Map<String, String> plainPlaceholders,
            Map<String, String> parsedPlaceholders,
            boolean applyExternalPlaceholders
    ) {
        String source = input == null ? "" : input;
        Map<String, String> plain = automaticPlain(viewer);
        addNormalized(plain, plainPlaceholders);

        Map<String, String> parsed = new LinkedHashMap<>(customPlaceholders);
        addNormalized(parsed, parsedPlaceholders);
        parsed.put("prefix", config.string("messages.prefix", ""));
        plain.keySet().forEach(parsed::remove);

        TagResolver.Builder resolver = TagResolver.builder();
        parsed.forEach((key, value) -> {
            if (validTag(key)) {
                resolver.resolver(Placeholder.parsed(key, value == null ? "" : value));
            }
        });
        plain.forEach((key, value) -> {
            if (validTag(key)) {
                resolver.resolver(Placeholder.unparsed(key, value == null ? "" : value));
            }
        });
        if (viewer instanceof Player player) {
            resolver.resolver(Placeholder.component("player_display_name", player.displayName()));
        }

        Component component;
        try {
            component = miniMessage.deserialize(source, resolver.build());
        } catch (RuntimeException exception) {
            int key = source.hashCode();
            if (warnedInputs.add(key)) {
                plugin.getLogger().warning(
                        "Could not parse MiniMessage text; displaying it as plain text: "
                                + exception.getMessage()
                );
            }
            component = Component.text(source);
        }

        ExternalPlaceholderBridge bridge = externalBridge;
        if (applyExternalPlaceholders
                && viewer instanceof Player player
                && config.bool("text.placeholderapi.enabled", true)
                && bridge.active()
                && shouldApplyExternal(source, parsedPlaceholders)) {
            Function<String, ComponentLike> deserializer =
                    config.bool("text.placeholderapi.parse-output-as-minimessage", true)
                            ? value -> render(value, player, plain, parsed, false)
                            : null;
            component = bridge.replace(player, component, deserializer);
        }
        return component;
    }

    private Map<String, String> automaticPlain(CommandSender viewer) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("plugin", "Plexon DailyRewards");
        values.put("version", plugin.getPluginMeta().getVersion());
        values.put("author", "ZpkDxGames");
        values.put("github", "https://github.com/ZpkDxGames");
        values.put("online_players", Integer.toString(Bukkit.getOnlinePlayers().size()));
        values.put("max_players", Integer.toString(Bukkit.getMaxPlayers()));
        if (viewer instanceof Player player) {
            values.put("player", player.getName());
            values.put("player_name", player.getName());
            values.put("uuid", player.getUniqueId().toString());
            values.put("player_uuid", player.getUniqueId().toString());
            values.put("world", player.getWorld().getName());
        }
        return values;
    }

    private boolean shouldApplyExternal(
            String source,
            Map<String, String> parsedPlaceholders
    ) {
        return containsExternalPlaceholder(source)
                || customMayContainExternalPlaceholders
                || parsedPlaceholders.values().stream()
                .anyMatch(TextService::containsExternalPlaceholder);
    }

    private static void addNormalized(
            Map<String, String> destination,
            Map<String, String> additions
    ) {
        if (additions == null) {
            return;
        }
        additions.forEach((key, value) -> {
            if (key != null) {
                destination.put(key.toLowerCase(Locale.ROOT), value == null ? "" : value);
            }
        });
    }

    private static String replaceCommandToken(String input, String key, String value) {
        return input.replace("{" + key + "}", value).replace("%" + key + "%", value);
    }

    private static boolean containsExternalPlaceholder(String value) {
        if (value == null) {
            return false;
        }
        int firstPercent = value.indexOf('%');
        if (firstPercent >= 0 && value.indexOf('%', firstPercent + 1) > firstPercent) {
            return true;
        }
        int firstBrace = value.indexOf('{');
        return firstBrace >= 0 && value.indexOf('}', firstBrace + 1) > firstBrace;
    }

    private static boolean validTag(String key) {
        return key != null && VALID_TAG.matcher(key).matches();
    }
}
