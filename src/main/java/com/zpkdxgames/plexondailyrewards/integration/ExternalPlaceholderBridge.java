package com.zpkdxgames.plexondailyrewards.integration;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import org.bukkit.entity.Player;

import java.util.function.Function;

public interface ExternalPlaceholderBridge extends AutoCloseable {
    Component replace(
            Player player,
            Component component,
            Function<String, ComponentLike> valueDeserializer
    );

    String replace(Player player, String input);

    boolean active();

    @Override
    default void close() {
    }

    static ExternalPlaceholderBridge none() {
        return NoExternalPlaceholderBridge.INSTANCE;
    }

    enum NoExternalPlaceholderBridge implements ExternalPlaceholderBridge {
        INSTANCE;

        @Override
        public Component replace(
                Player player,
                Component component,
                Function<String, ComponentLike> valueDeserializer
        ) {
            return component;
        }

        @Override
        public String replace(Player player, String input) {
            return input;
        }

        @Override
        public boolean active() {
            return false;
        }
    }
}
