# Tier configuration

Every enabled subfolder under `plugins/PlexonDailyRewards/tiers/` is one reward
track. Its folder name is the tier ID and its `config.yml` defines eligibility,
calendar behavior, GUI presentation, and rewards.

## Complete world-based example

This two-day example is active only in worlds whose names start with
`survival_`. Save it as:

`plugins/PlexonDailyRewards/tiers/survival/config.yml`

```yaml
enabled: true
priority: 50
display-name: "<gradient:#55ff55:#00aaaa><bold>Survival Rewards</bold></gradient>"

eligibility:
  groups: []
  worlds: [survival_*]
  # Optional additional permission gate; blank means no extra gate.
  permission: ""

availability:
  enabled: true
  monthly-window:
    # INHERIT, ENABLED, or DISABLED.
    mode: INHERIT
    # -1 inherits the root/effective value.
    start-day: -1
    end-day: -1
  # -1 inherits, 0 is unlimited, 1-31 is the per-player monthly cap.
  monthly-claim-limit: -1

calendar:
  # Empty values inherit settings.timezone and settings.reset-hour.
  timezone: "America/Sao_Paulo"
  reset-hour: 4
  reset-on-missed-day: true
  cycle-after-last-day: true

# Trusted MiniMessage fragments available while this tier is rendered.
placeholders:
  track_name: "<gradient:#55ff55:#00aaaa><bold>Survival</bold></gradient>"

gui:
  title: "<dark_gray>Daily Rewards <gray>• <track_name>"
  menu-icon:
    material: PLAYER_HEAD
    texture: "7ba3be83ed47502fb1a141d3a785ff96f2856ef3862233854405dbf8dabe427"
    name: "<green><bold>Survival Rewards</bold>"
    lore:
      - "<gray>Rewards for the survival worlds."

rewards:
  1:
    icon:
      material: PLAYER_HEAD
      texture: "a03bd00421729cd635cd3b48243430ad47cf707018a5916ff59549d5ecd6f879"
      name: "<green><bold>Day <day></bold> <gray>• Explorer Kit"
      lore:
        - "<gray>16 Golden Carrots"
        - "<gray>8 Torches"
    items:
      - material: GOLDEN_CARROT
        amount: 16
      - material: TORCH
        amount: 8
    experience:
      points: 50
      levels: 0
    commands:
      - "[console] say {player} claimed {tier} day {day}"
    claim-message: "<prefix><green>Your explorer kit is ready!"
    sound: "entity.player.levelup"

  2:
    icon:
      material: PLAYER_HEAD
      # Full texture URL and base64 values are supported too.
      texture: "98c8f82ccf8d2acb79008e17834002e8dc56e732ea89cc1db3bde4206658ef7d"
      name: "<aqua><bold>Day <day></bold> <gray>• Finale"
      lore: ["<gray>2 Diamonds", "<gray>3 Experience Levels"]
      glow: true
    items:
      - material: DIAMOND
        amount: 2
        name: "<aqua>Survival Diamond"
        lore: ["<gray>Earned by <player> on Day <day>"]
        custom-model-data: 1001
        glow: true
    experience: {points: 0, levels: 3}
    commands: []
    claim-message: "<prefix><aqua>You completed the Survival cycle!"
    sound: "ui.toast.challenge_complete"
```

Set `tier-selection.mode: "WORLD"` in the root `config.yml` for this example.
Use `GROUP_OR_WORLD` or `GROUP_AND_WORLD` if the same track should also consider
`eligibility.groups`.

## General fields

| Path | Meaning |
|---|---|
| `enabled` | Whether the tier is loaded |
| `priority` | Selection order; larger numbers win |
| `display-name` | MiniMessage display text |
| `eligibility.groups` | Group names or wildcard patterns |
| `eligibility.worlds` | World names or wildcard patterns |
| `eligibility.permission` | Optional additional permission gate |
| `availability.enabled` | Baseline availability for this tier |
| `availability.monthly-window.mode` | `INHERIT`, `ENABLED`, or `DISABLED` |
| `availability.monthly-window.start-day` | First claim day, or `-1` to inherit |
| `availability.monthly-window.end-day` | Last claim day, or `-1` to inherit |
| `availability.monthly-claim-limit` | `-1` inherit, `0` unlimited, or `1`–`31` |
| `calendar.timezone` | Java `ZoneId`, or empty to inherit |
| `calendar.reset-hour` | Hour `0`–`23`, or `-1` to inherit |
| `calendar.reset-on-missed-day` | Return to Day 1 after skipping a calendar day |
| `calendar.cycle-after-last-day` | Repeat at Day 1 after the final reward |
| `placeholders.<name>` | Tier-scoped trusted MiniMessage fragment |
| `gui.title` | Reward inventory title; supports tier tags |
| `gui.menu-icon` | Icon used by the admin tier browser |

If `cycle-after-last-day` is `false`, the track remains completed after its last
claim until an administrator resets it.

## Reward fields

Reward keys must be sequential positive integers. A tier may contain as many days
as needed; the GUI paginates them using `gui.day-slots` from the root config.

| Path | Meaning |
|---|---|
| `icon` | Calendar presentation; it is not granted |
| `items` | Zero or more item definitions |
| `experience.points` | Raw experience points |
| `experience.levels` | Whole experience levels |
| `commands` | Console/player commands executed after persistence |
| `claim-message` | Optional MiniMessage sent after delivery |
| `sound` | Namespaced Bukkit sound, with `minecraft:` optional |

## Item and icon fields

| Field | Meaning |
|---|---|
| `material` | Paper/Bukkit material name |
| `amount` | Stack amount; large rewards are split safely |
| `name` | MiniMessage display name |
| `lore` | MiniMessage lore list |
| `texture` | Player-head texture hash, URL, or base64 texture value |
| `profile-name` | Player name used when `texture` is empty |
| `custom-model-data` | Positive custom model data float value |
| `glow` | Force enchantment glint without adding an enchantment |

`texture` is applied only when `material: PLAYER_HEAD`. The configured texture
takes precedence over `profile-name`.

`profile-name` supports runtime MiniMessage placeholders. For example,
`profile-name: "<player>"` displays the current viewer's skin on a GUI profile
card.

## Live tier overrides

Staff with `plexondailyrewards.settings.tier` can edit a tier from the control
center. Left-clicking a tier cycles its state, right-click opens its detailed
editor, middle-click restores inheritance, and shift-click changes numeric
values by five.

These edits are written to root-level `runtime-settings.yml`; they do not rewrite
the tier file. Effective precedence is root config → live global override → tier
config → live tier override.

## MiniMessage and placeholders

Tier GUI text, reward icons/items, claim messages, sounds, and commands receive
the current player, tier, reward day, streak, totals, calendar, group, world, and
reset context.

MiniMessage text uses angle-bracket tags:

```yaml
name: "<track_name> <gold>Day <day>"
lore:
  - "<gray>Claimant: <white><player>"
  - "<gray>Streak: <white><streak>"
  - "<gray>Reset: <white><time_until_reset>"
```

Reward commands use `{name}` or `%name%`:

```yaml
commands:
  - "[console] say {player} claimed {tier} Day {day}"
  - "[console] eco give %player% 500"
```

Installed PlaceholderAPI expansions may also be used in both formatted text and
commands. The full list, tier-scoped custom-tag rules, and
`%plexondailyrewards_*%` output API are documented in
[Placeholder and MiniMessage reference](PLACEHOLDERS.md).
