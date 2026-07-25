package com.zpkdxgames.plexondailyrewards.integration;

import com.zpkdxgames.plexondailyrewards.PlexonDailyRewardsPlugin;
import com.zpkdxgames.plexondailyrewards.config.ConfigManager;
import com.zpkdxgames.plexondailyrewards.model.TierDefinition;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class GroupResolver {
    private final PlexonDailyRewardsPlugin plugin;
    private final ConfigManager config;
    private final Map<UUID, CachedGroup> cache = new ConcurrentHashMap<>();
    private final Set<String> warnedProviders = ConcurrentHashMap.newKeySet();

    public GroupResolver(PlexonDailyRewardsPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
    }

    public String resolve(Player player) {
        long now = System.nanoTime();
        CachedGroup cached = cache.get(player.getUniqueId());
        if (cached != null && cached.expiresAtNanos() > now) {
            return cached.group();
        }

        String resolved = null;
        for (String provider : config.stringList("tier-selection.group-resolution.providers")) {
            resolved = switch (provider.toUpperCase(Locale.ROOT)) {
                case "VAULT" -> resolveVault(player);
                case "LUCKPERMS" -> resolveLuckPerms(player);
                case "PERMISSION" -> resolvePermissionGroup(player);
                default -> {
                    warnOnce("unknown:" + provider, "Unknown group provider '" + provider + "'.");
                    yield null;
                }
            };
            if (resolved != null && !resolved.isBlank()) {
                break;
            }
        }
        if (resolved == null || resolved.isBlank()) {
            resolved = config.string(
                    "tier-selection.group-resolution.fallback-group",
                    "default"
            );
        }
        resolved = resolved.toLowerCase(Locale.ROOT);
        long cacheSeconds = Math.max(0, config.longValue("tier-selection.cache-seconds", 5));
        cache.put(
                player.getUniqueId(),
                new CachedGroup(resolved, now + java.util.concurrent.TimeUnit.SECONDS.toNanos(cacheSeconds))
        );
        return resolved;
    }

    public void invalidate(UUID playerId) {
        cache.remove(playerId);
    }

    public void clear() {
        cache.clear();
        warnedProviders.clear();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private String resolveVault(Player player) {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            return null;
        }
        try {
            Class permissionClass = Class.forName("net.milkbowl.vault.permission.Permission");
            RegisteredServiceProvider<?> registration =
                    Bukkit.getServicesManager().getRegistration(permissionClass);
            if (registration == null) {
                return null;
            }
            Object provider = registration.getProvider();
            Method method = findMethod(permissionClass, "getPrimaryGroup", Player.class);
            if (method == null) {
                method = findMethod(permissionClass, "getPrimaryGroup", OfflinePlayer.class);
            }
            if (method != null) {
                Object result = method.invoke(provider, player);
                return result == null ? null : result.toString();
            }
            Method legacy = findMethod(
                    permissionClass,
                    "getPrimaryGroup",
                    String.class,
                    OfflinePlayer.class
            );
            if (legacy != null) {
                Object result = legacy.invoke(provider, player.getWorld().getName(), player);
                return result == null ? null : result.toString();
            }
        } catch (ReflectiveOperationException | LinkageError exception) {
            warnOnce("vault", "Vault group detection is unavailable: " + exception.getMessage());
        }
        return null;
    }

    private String resolveLuckPerms(Player player) {
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
            return null;
        }
        try {
            Class<?> providerClass = Class.forName("net.luckperms.api.LuckPermsProvider");
            Object luckPerms = providerClass.getMethod("get").invoke(null);
            Object userManager = luckPerms.getClass().getMethod("getUserManager").invoke(luckPerms);
            Object user = userManager.getClass()
                    .getMethod("getUser", UUID.class)
                    .invoke(userManager, player.getUniqueId());
            if (user == null) {
                return null;
            }
            Object group = user.getClass().getMethod("getPrimaryGroup").invoke(user);
            return group == null ? null : group.toString();
        } catch (ReflectiveOperationException | LinkageError exception) {
            warnOnce("luckperms", "LuckPerms group detection is unavailable: " + exception.getMessage());
            return null;
        }
    }

    private String resolvePermissionGroup(Player player) {
        String prefix = config.string(
                "tier-selection.group-resolution.permission-prefix",
                "plexondailyrewards.group."
        );
        for (TierDefinition tier : config.tiersByPriority()) {
            for (String group : tier.groups()) {
                if (!group.equals("*") && player.hasPermission(prefix + group)) {
                    return group;
                }
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... parameters) {
        try {
            return type.getMethod(name, parameters);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private void warnOnce(String key, String message) {
        if (warnedProviders.add(key)) {
            plugin.getLogger().warning(message);
        }
    }

    private record CachedGroup(String group, long expiresAtNanos) {
    }
}
