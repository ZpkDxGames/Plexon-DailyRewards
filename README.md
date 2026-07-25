# Plexon DailyRewards

A standalone, production-oriented daily rewards plugin for Paper 26.2, created by
[ZpkDxGames](https://github.com/ZpkDxGames).

Each reward track lives in
`plugins/PlexonDailyRewards/tiers/<tier-id>/config.yml`. Tracks can follow a
player's primary group, direct permission, current world, or a group/world
combination.

## Highlights

- One sequential claim per configured calendar day
- Configurable monthly claim windows and per-player/tier monthly claim caps
- Root, per-world, and per-tier availability with inheritable live overrides
- Per-tier time zones, reset hours, missed-day policy, and finite/repeating cycles
- `GROUP`, `PERMISSION`, `WORLD`, `GROUP_OR_WORLD`, and `GROUP_AND_WORLD`
- `HIGHEST_ONLY` or independently claimable `ALL_ELIGIBLE` tracks
- Full Adventure MiniMessage standard tag support in messages, menus, items, and
  reward feedback
- Global and per-tier custom MiniMessage tags with cycle/reserved-name validation
- Optional two-way PlaceholderAPI support:
  - use any installed expansion in Plexon text and reward commands;
  - expose cached `%plexondailyrewards_*%` values to other plugins.
- Configurable PlaceholderAPI output parsing and a short-lived value cache for
  scoreboards, tab lists, and holograms
- Texture hash, `textures.minecraft.net` URL, base64 value, or profile-name heads
- Items, experience, console/player commands, sounds, and formatted messages
- New player dashboard, enhanced reward calendar, claim-all/refresh controls,
  admin browser, live control center, and author/GitHub page
- Permission-aware in-game editing for global windows, loaded worlds, tier
  state, and independent tier windows/limits
- Async append-only CSV persistence, durable claim reservation, and atomic
  compaction
- No repeating scheduler, no per-tick scans, and no synchronous storage writes
- Public cancellable before-claim and after-claim Bukkit events

The bundled tracks are `default`, `vip`, and `premium`.

## Requirements

- Paper 26.2
- Java 25
- Optional: PlaceholderAPI 2.12.3+
- Optional: Vault and/or LuckPerms for primary-group lookup

The plugin declares `api-version: '26.2'`; older Paper versions will not load it.

## Installation

1. Stop the server.
2. Place `PlexonDailyRewards-1.2.0.jar` in `plugins/`.
3. Start once to generate the root and tier configuration.
4. Edit `plugins/PlexonDailyRewards/config.yml` and each desired tier.
5. Run `/dailyrewards reload` or restart.

Generated layout:

```text
plugins/PlexonDailyRewards/
├── config.yml
├── runtime-settings.yml
├── data/
│   └── claims.csv
└── tiers/
    ├── default/config.yml
    ├── vip/config.yml
    └── premium/config.yml
```

To create a track, add `tiers/<new-id>/config.yml`. IDs may contain lowercase
letters, numbers, `_`, and `-`; reward days must start at `1` and be contiguous.

Root config versions 1 and 2 remain loadable with safe defaults. Existing
ten-column claim files are read and atomically migrated to the monthly-count
format. The last known legacy claim seeds its calendar month with one claim;
older claims cannot be reconstructed from the compact legacy row. Copy the new
`availability`, `dashboard`, `settings-gui`, GUI information, and
`gui.status.unavailable` sections to use the complete 1.2 interface with an older
configuration.

## MiniMessage and placeholders

One shared MiniMessage parser handles every user-facing Component. All standard
tags—including gradients, rainbow, click, hover, translatable, keybind, font,
selector, score, NBT, shadow color, and sprite tags—are available. `strict` and
debug behavior are configurable under `text.minimessage`.

Runtime values such as player and world names are inserted as unparsed text, so
they cannot inject formatting. Configured custom tags are trusted parsed
fragments:

```yaml
text:
  custom-placeholders:
    server_name: "<gradient:#46d3ff:#8b5cf6><bold>Plexon Network</bold></gradient>"
    store: "<click:open_url:'https://example.com'><aqua>Store</aqua></click>"
```

Tier-local tags override global tags while that tier is rendered:

```yaml
placeholders:
  track_name: "<gradient:#fff176:#f59e0b><bold>Premium</bold></gradient>"

gui:
  title: "<dark_gray>Daily Rewards <gray>• <track_name>"
```

See [Placeholder and MiniMessage reference](docs/PLACEHOLDERS.md) for the full
runtime tag list, PlaceholderAPI identifiers, tier suffixes, parsing order, and
command syntax. See [Tier configuration](docs/TIER_CONFIGURATION.md) for every
tier/reward field.

## Tier selection

Set `tier-selection.mode` in the root `config.yml`.

| Mode | A tier matches when |
|---|---|
| `GROUP` | The resolved primary group matches `eligibility.groups` |
| `PERMISSION` | The player has the tier permission |
| `WORLD` | The current world matches `eligibility.worlds` |
| `GROUP_OR_WORLD` | The group or current world matches |
| `GROUP_AND_WORLD` | The group and current world both match |

World/group entries accept `*` or a trailing wildcard such as `survival_*`.
`eligibility.permission` is always an optional additional gate. In
`PERMISSION` mode, a blank value becomes
`plexondailyrewards.tier.<tier-id>`.

Group providers are tried in configured order: Vault, LuckPerms, group permission
nodes, then the fallback group. Provider results are cached briefly and
invalidated on joins, quits, world changes, and configuration reloads.

## Availability and live settings

Claim availability is independent from tier eligibility. Eligibility decides
which tracks a player owns; availability decides whether that track can be
claimed at the current date and in the current world.

Resolution order is:

1. root `availability` defaults;
2. global values saved from the in-game control center;
3. `availability` in `tiers/<id>/config.yml`;
4. live overrides for that tier.

Exact/trailing-wildcard world rules from `config.yml` resolve first, then a live
override for the player's exact loaded world is applied. The monthly window uses
the tier's timezone and reset hour. End day 31 clamps automatically to the real
length of the current month.

`runtime-settings.yml` contains only changes made in-game or with
`/dailyrewards settings ...`. `INHERIT` removes an override and returns control to
the YAML layer below it. Changes become active in memory immediately and are
saved on a dedicated worker using a forced temporary file and atomic move.

## Commands

Aliases: `/dailyreward`, `/drewards`, and `/rewards`.

| Command | Purpose |
|---|---|
| `/dailyrewards` | Open the player rewards dashboard |
| `/dailyrewards calendar [tier]` | Open a reward calendar |
| `/dailyrewards claim [tier]` | Claim the next reward |
| `/dailyrewards claimall` | Claim every available eligible track |
| `/dailyrewards status [tier]` | Show current progress |
| `/dailyrewards placeholders [tier]` | Preview live placeholder values |
| `/dailyrewards info` | Open the author/plugin page |
| `/dailyrewards settings` | Open the permission-aware live control center |
| `/dailyrewards settings availability <on\|off\|inherit>` | Override the master claim state |
| `/dailyrewards settings window <on\|off\|inherit>` | Override the global monthly window |
| `/dailyrewards settings start <1-31\|inherit>` | Override the first claim day |
| `/dailyrewards settings end <1-31\|inherit>` | Override the last claim day |
| `/dailyrewards settings limit <0-31\|inherit>` | Override monthly claims (`0` unlimited) |
| `/dailyrewards settings world <world> <allow\|deny\|inherit>` | Override a loaded world |
| `/dailyrewards settings tier <tier> ...` | Edit tier state/window/days/limit |
| `/dailyrewards admin` | Open the admin tier browser |
| `/dailyrewards preview <tier>` | Preview any tier |
| `/dailyrewards forceclaim <player> [tier] [day]` | Force a claim |
| `/dailyrewards reset <player> [tier\|all]` | Reset progress |
| `/dailyrewards reload` | Validate and atomically activate configuration |
| `/dailyrewards save` | Compact claim data |
| `/dailyrewards parse <message>` | Test MiniMessage and placeholders |
| `/dailyrewards diagnostics` | Show lightweight integration/performance status |

## Permissions

| Permission | Default |
|---|---|
| `plexondailyrewards.use` | Everyone |
| `plexondailyrewards.status` | Everyone |
| `plexondailyrewards.claim-all` | Everyone |
| `plexondailyrewards.placeholders` | Everyone |
| `plexondailyrewards.info` | Everyone |
| `plexondailyrewards.admin` | Operators |
| `plexondailyrewards.admin-gui` | Operators |
| `plexondailyrewards.settings` | Operators |
| `plexondailyrewards.settings.global` | Operators |
| `plexondailyrewards.settings.world` | Operators |
| `plexondailyrewards.settings.tier` | Operators |
| `plexondailyrewards.preview` | Operators |
| `plexondailyrewards.forceclaim` | Operators |
| `plexondailyrewards.reset` | Operators |
| `plexondailyrewards.reload` | Operators |
| `plexondailyrewards.save` | Operators |
| `plexondailyrewards.parse` | Operators |
| `plexondailyrewards.diagnostics` | Operators |
| `plexondailyrewards.bypass-tier` | Operators |
| `plexondailyrewards.bypass-availability` | Operators |

`plexondailyrewards.admin` grants every administrative child permission.

## Performance and persistence

Claims are keyed by player UUID and tier ID. The storage worker appends each
change to `data/claims.csv`; with `fsync-each-claim: true`, the reward is issued
only after the durable write completes. Superseded rows are compacted to a
temporary snapshot and moved atomically.

Monthly counters are stored alongside each progress record and reset logically
when the tier's reward calendar enters a new month; no cleanup scan is required.

- Claim mutation uses compare-and-set reservation and duplicate-click protection.
- Storage, fsync, and compaction stay off the server thread.
- Placeholder snapshots are cached for 500 ms by default and invalidated after
  claims, resets, world changes, quits, joins, and reloads.
- Tier/group lookups use bounded caches; menus are built only when opened or
  explicitly refreshed.
- Availability checks read immutable configuration and in-memory override maps;
  no file access occurs on the claim/menu hot path.
- There are no polling loops or repeating tasks.
- Keep `storage.file` inside the plugin folder and do not edit it while running.
- `DROP` puts overflow at the player's feet; `CANCEL` refuses a claim that will
  not fit.

## Developer API

Listen to:

- `DailyRewardClaimEvent` — synchronous and cancellable, before persistence
- `DailyRewardClaimedEvent` — synchronous, after persistence and delivery

Both expose the player, tier ID, reward day, and forced-claim flag.

## Building

```bash
mvn clean package
```

or:

```bash
gradle build
```

The project targets Java 25, Paper API `26.2.build.65-beta`, and uses
PlaceholderAPI only as a provided/compile-only dependency.

## Plexon family

- [PlexonChats](https://www.spigotmc.org/resources/plexonchats.134032/)
- [PlexonBackpacks](https://www.spigotmc.org/resources/plexonbackpacks.137353/)
- [GhostBlocks](https://www.spigotmc.org/resources/ghostblocks.127100/)

## License

MIT © 2026 [ZpkDxGames](https://github.com/ZpkDxGames)
