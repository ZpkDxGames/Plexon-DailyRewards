# Changelog

## 1.2.0

- Replaced the default command landing page with a configurable player dashboard
  containing profile, tier, progress, availability, monthly schedule, quick
  claim, claim-all, calendar, author, admin, and conditional settings controls.
- Added a permission-aware in-game control center with global monthly-window,
  start/end-day, monthly-limit, per-loaded-world, and detailed per-tier editors.
- Added inheritable root, live-global, tier-file, and live-tier availability
  layers plus exact/trailing-wildcard world gates.
- Added `runtime-settings.yml` with immediate in-memory activation and
  asynchronous forced temporary-file/atomic-move persistence.
- Added monthly claims per player/tier and backward-compatible automatic
  migration from the original ten-column CSV format.
- Added availability/month/window PlaceholderAPI values and MiniMessage tags.
- Added `/dailyrewards calendar` and the full `/dailyrewards settings ...`
  command surface with tab completion.
- Added an unavailable calendar state and changed tomorrow's status to a
  yellow clock player-head skin distinct from the green claimed head.
- Added viewer-profile heads through placeholder-aware `profile-name` values.
- Deferred GUI transitions from inventory click handlers to the next server
  tick for Paper 26.2 event safety.
- Expanded reward-date/month boundary and monthly-counter tests.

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
