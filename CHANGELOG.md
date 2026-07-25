# Changelog

## 1.1.0

- Added one shared, configurable MiniMessage pipeline with the complete standard
  tag preset for messages, menus, item names/lore, and reward feedback.
- Added safe unparsed runtime tags and Component-aware player display names.
- Added validated global and per-tier custom parsed tags, including cycle and
  reserved-name detection.
- Added optional two-way PlaceholderAPI 2.12.3 integration:
  - external placeholders in Components and reward commands;
  - persistent `%plexondailyrewards_*%` expansion with tier suffixes;
  - configurable parsing of formatted expansion output.
- Added bounded per-player/tier placeholder caching and event-driven invalidation.
- Added claim-all and GUI refresh controls.
- Added placeholder preview, MiniMessage test, and diagnostics commands.
- Added next-reset and time-until-reset values.
- Kept version-1 root configs loadable with safe defaults for new settings.
- Expanded reset-boundary tests and documentation.

## 1.0.0

- Initial Paper 26.2 release.
- Per-calendar-day, sequential reward cycles with configurable time zones and reset hours.
- Independent `tiers/<id>/config.yml` files.
- Group, permission, world, group-or-world, and group-and-world tier resolution.
- Optional Vault and LuckPerms primary-group discovery without hard dependencies.
- Player reward GUI, tier preview/admin GUI, and author information page.
- URL, texture-hash, and base64 custom player-head support.
- Commands, items, experience, sounds, and MiniMessage reward feedback.
- Asynchronous append-only CSV claim storage with atomic compaction.
- Reset, force-claim, preview, reload, and save/compact administration commands.
