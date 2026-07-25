package com.zpkdxgames.plexondailyrewards.message;

import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class TextService {
    private final ConfigManager config;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public TextService(ConfigManager config) {
        this.config = config;
    }

    public Component component(String input, Map<String, String> placeholders) {
        String source = input == null ? "" : input;
        if (source.contains("<prefix>")) {
            source = source.replace("<prefix>", config.string("messages.prefix", ""));
        }

        TagResolver.Builder resolver = TagResolver.builder();
        placeholders.forEach((key, value) ->
                resolver.resolver(Placeholder.unparsed(key, value == null ? "" : value)));
        return miniMessage.deserialize(source, resolver.build());
    }

    public Component component(String input, String... keyValues) {
        return component(input, placeholders(keyValues));
    }

    public List<Component> components(List<String> lines, Map<String, String> placeholders) {
        List<Component> components = new ArrayList<>(lines.size());
        for (String line : lines) {
            components.add(component(line, placeholders));
        }
        return List.copyOf(components);
    }

    public List<Component> components(List<String> lines, String... keyValues) {
        return components(lines, placeholders(keyValues));
    }

    public void send(CommandSender sender, String messagePath, String... keyValues) {
        String raw = config.string("messages." + messagePath, "");
        if (!raw.isBlank()) {
            sender.sendMessage(component(raw, keyValues));
        }
    }

    public void sendRaw(CommandSender sender, String raw, String... keyValues) {
        if (raw != null && !raw.isBlank()) {
            sender.sendMessage(component(raw, keyValues));
        }
    }

    public void sendList(CommandSender sender, String messagePath, String... keyValues) {
        for (String line : config.stringList("messages." + messagePath)) {
            sender.sendMessage(component(line, keyValues));
        }
    }

    public String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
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
}
