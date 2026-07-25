# Plexon DailyRewards

A standalone, production-oriented daily rewards plugin for Paper 26.2, created by
[ZpkDxGames](https://github.com/ZpkDxGames).

Plexon DailyRewards gives every reward track its own
`plugins/PlexonDailyRewards/tiers/<tier-id>/config.yml`. A track can be selected
from a player's primary permission group, direct permissions, current world, or a
combination of group and world.

## Highlights

- One sequential claim per configured calendar day
- Per-tier time zones, reset hours, missed-day behavior, and repeating/finite cycles
- `GROUP`, `PERMISSION`, `WORLD`, `GROUP_OR_WORLD`, and `GROUP_AND_WORLD` selection
- `HIGHEST_ONLY` or independent `ALL_ELIGIBLE` reward tracks
- Optional Vault and LuckPerms primary-group discovery, with no hard dependency
- Fully configurable MiniMessage GUI, messages, slots, materials, lore, and sounds
- Custom player heads from a texture hash, `textures.minecraft.net` URL, base64
  texture value, or player profile name
- Direct item, experience point/level, console-command, player-command, sound, and
  message rewards
- Player reward calendar, admin tier browser, tier previews, and author/GitHub page
- Asynchronous append-only CSV persistence, durable claim writes, and atomic
  compaction
- Safe claim reservation, duplicate-click protection, and reward delivery only
  after the claim has been saved
- Public cancellable before-claim and after-claim Bukkit events

The bundled example tracks are `default`, `vip`, and `premium`.

## Requirements

- Paper 26.2
- Java 25
- Optional: Vault and/or LuckPerms for primary-group lookup

## Installation

1. Stop the server.
2. Place `PlexonDailyRewards-1.0.0.jar` in the server's `plugins` folder.
3. Start the server once to generate the configuration.
4. Edit `plugins/PlexonDailyRewards/config.yml` and the tier files.
5. Run `/dailyrewards reload` or restart the server.

Generated layout:

```text
plugins/PlexonDailyRewards/
├── config.yml
├── data/
│   └── claims.csv
└── tiers/
    ├── default/
    │   └── config.yml
    ├── vip/
    │   └── config.yml
    └── premium/
        └── config.yml
```

Create another track by adding `tiers/<new-id>/config.yml`. Tier IDs may contain
lowercase letters, numbers, `_`, and `-`. Reward days must start at `1` and remain
contiguous.

See [Tier configuration](docs/TIER_CONFIGURATION.md) for a complete world-based
example and every supported reward field.

## Tier selection

Set `tier-selection.mode` in the root `config.yml`.

| Mode | A tier matches when |
|---|---|
| `GROUP` | The player's resolved primary group matches `eligibility.groups` |
| `PERMISSION` | The player has the tier permission |
| `WORLD` | The current world matches `eligibility.worlds` |
| `GROUP_OR_WORLD` | The group or current world matches |
| `GROUP_AND_WORLD` | The group and current world both match |

World and group entries accept `*` and a trailing wildcard such as
`survival_*`. An explicit `eligibility.permission` is always an additional gate.
In `PERMISSION` mode, a blank permission defaults to
`plexondailyrewards.tier.<tier-id>`.

Group providers are tried in the configured order:

1. Vault permission provider
2. LuckPerms API
3. `plexondailyrewards.group.<group>` permission nodes
4. Configured fallback group

With `HIGHEST_ONLY`, the eligible tier with the highest `priority` wins. With
`ALL_ELIGIBLE`, each matching tier is a separate claim track and the GUI exposes
tier navigation.

## Commands

The aliases `/dailyreward`, `/drewards`, and `/rewards` are also available.

| Command | Purpose |
|---|---|
| `/dailyrewards` | Open the eligible reward calendar |
| `/dailyrewards claim [tier]` | Claim today's next reward |
| `/dailyrewards status [tier]` | Show claim status |
| `/dailyrewards info` | Open the author and plugin page |
| `/dailyrewards admin` | Open the admin tier browser |
| `/dailyrewards preview <tier>` | Preview any configured tier |
| `/dailyrewards forceclaim <player> [tier] [day]` | Force a claim for an online player |
| `/dailyrewards reset <player> [tier\|all]` | Reset stored progress |
| `/dailyrewards reload` | Validate and reload root/tier configuration |
| `/dailyrewards save` | Compact the claim log into an atomic snapshot |

## Permissions

| Permission | Default |
|---|---|
| `plexondailyrewards.use` | Everyone |
| `plexondailyrewards.status` | Everyone |
| `plexondailyrewards.info` | Everyone |
| `plexondailyrewards.admin` | Operators |
| `plexondailyrewards.admin-gui` | Operators |
| `plexondailyrewards.preview` | Operators |
| `plexondailyrewards.forceclaim` | Operators |
| `plexondailyrewards.reset` | Operators |
| `plexondailyrewards.reload` | Operators |
| `plexondailyrewards.save` | Operators |
| `plexondailyrewards.bypass-tier` | Operators |

`plexondailyrewards.admin` grants all administrative child permissions.

## Reward commands and placeholders

Commands run as console unless prefixed with `[player]`. `[console]` can be used
for clarity.

```yaml
commands:
  - "[console] eco give {player} 500"
  - "[player] spawn"
```

Supported command placeholders are `{player}`, `{uuid}`, `{tier}`, and `{day}`;
the `%player%` style is accepted too. GUI text and messages use MiniMessage.

## Persistence and operational notes

Claims are keyed by player UUID and tier ID. The storage thread appends each
change to `data/claims.csv`; with `fsync-each-claim: true`, it forces the write
before the main thread grants the reward. Superseded rows are periodically
compacted through a temporary file and atomic move.

- Do not edit `claims.csv` while the server is running.
- Keep `storage.file` inside the plugin folder.
- Changing `storage.file` requires a restart; ordinary settings and tier files
  can be reloaded.
- The default `DROP` overflow policy drops items safely at the player's feet.
  Use `CANCEL` to refuse claims that do not fit in the inventory.
- A disabled built-in tier should use `enabled: false`; deleting a bundled tier
  file causes the default example to be regenerated on the next startup.

## Developer API

Listen to:

- `DailyRewardClaimEvent` — synchronous and cancellable, before persistence
- `DailyRewardClaimedEvent` — synchronous, after persistence and delivery

Both expose the player, tier ID, reward day, and whether the claim was forced.

## Plexon family

Plexon DailyRewards is a new standalone project inspired by the configuration,
GUI, and performance-minded style of:

- [PlexonChats](https://www.spigotmc.org/resources/plexonchats.134032/)
- [PlexonBackpacks](https://www.spigotmc.org/resources/plexonbackpacks.137353/)
- [GhostBlocks](https://www.spigotmc.org/resources/ghostblocks.127100/)

## License

MIT © 2026 [ZpkDxGames](https://github.com/ZpkDxGames)
