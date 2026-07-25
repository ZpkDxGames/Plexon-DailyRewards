# Placeholder and MiniMessage reference

Plexon DailyRewards uses Adventure MiniMessage for every chat message, inventory
title, item name/lore, tier display, and reward claim message.

## Rendering rules

| Source | Syntax | Handling |
|---|---|---|
| MiniMessage standard tag | `<gradient:...>`, `<click:...>`, etc. | Parsed |
| Global custom tag | `<server_name>` | Parsed, trusted config |
| Tier custom tag | `<track_name>` | Parsed, trusted tier config |
| Runtime value | `<player>`, `<world>`, `<tier>`, etc. | Inserted unparsed |
| Player display name | `<player_display_name>` | Inserted as an Adventure Component |
| External PlaceholderAPI value | `%vault_rank%`, `%player_ping%`, etc. | Component-aware replacement |

Runtime values are deliberately unparsed, preventing player names, world names,
and similar data from injecting MiniMessage tags.

`text.placeholderapi.parse-output-as-minimessage: true` treats values returned by
other PlaceholderAPI expansions as trusted MiniMessage. Set it to `false` if
third-party values should remain literal.

The shared parser exposes MiniMessage's full standard preset. Formatting
reference:
<https://docs.papermc.io/adventure/minimessage/format/>

## Built-in MiniMessage tags

Availability depends on context. Unknown tags remain literal in normal lenient
mode.

| Tag | Meaning |
|---|---|
| `<plugin>` | `Plexon DailyRewards` |
| `<version>` | Plugin version |
| `<author>` | `ZpkDxGames` |
| `<github>` | Creator GitHub URL |
| `<player>`, `<player_name>` | Player name |
| `<player_display_name>` | Adventure display-name Component |
| `<uuid>`, `<player_uuid>` | Player UUID |
| `<world>` | Current world |
| `<group>` | Resolved primary group |
| `<online_players>`, `<max_players>` | Server population |
| `<tier>`, `<tier_id>` | Tier folder ID |
| `<tier_name>`, `<tier_display>` | Plain/formatted tier display name |
| `<eligible_tiers>` | Matching tier IDs |
| `<available_tiers>` | Matching tier IDs claimable now |
| `<day>`, `<next_day>` | Current next reward day |
| `<cycle_days>` | Number of reward days |
| `<last_claimed_day>` | Most recently claimed day number |
| `<streak>` | Consecutive claim streak |
| `<total_claims>` | Lifetime claims for this tier |
| `<claimed_today>` | Configured yes/no text |
| `<available>` | Whether a claim is available now |
| `<availability>` | Whether monthly/world/tier availability permits claims |
| `<availability_reason>` | `open`, `world_denied`, `outside_monthly_window`, etc. |
| `<world_claims>` | Whether claims are enabled in the current world |
| `<tier_availability>` | Whether the tier itself is enabled |
| `<month_day>`, `<month_days>` | Reward-calendar day and actual days in this month |
| `<monthly_claims>` | Claims made for this player/tier in the current month |
| `<monthly_claim_limit>` | Effective limit (`0` means unlimited) |
| `<monthly_claims_left>` | Remaining claims under the effective limit |
| `<window_enabled>` | Whether the effective monthly window is active |
| `<window_start>`, `<window_end>` | Effective claim window, clamped to the month |
| `<pending>` | Whether a durable write is in progress |
| `<status>` | `available`, `claimed`, `pending`, `complete`, or `ineligible` |
| `<timezone>` | Tier calendar ZoneId |
| `<reset_hour>` | Tier reset hour |
| `<reset_time>` | Next formatted reset |
| `<time_until_reset>` | Formatted remaining duration |
| `<records>` | Loaded claim-record count |
| `<page>`, `<pages>` | Current/total GUI pages |

Menu-specific contexts also expose values such as `<priority>`, `<days>`,
`<groups>`, and `<worlds>`.

## Global custom tags

Define reusable parsed fragments in the root config:

```yaml
text:
  custom-placeholders:
    server_name: "<gradient:#46d3ff:#8b5cf6><bold>Plexon Network</bold></gradient>"
    website: "<click:open_url:'https://example.com'><aqua>example.com</aqua></click>"
    welcome: "<gray>Welcome to <server_name>, <white><player></white>!"
```

Use them anywhere MiniMessage is accepted:

```yaml
messages:
  joined-available: "<prefix><welcome> Your reward is ready."
```

Names must use lowercase letters, numbers, `_`, or `-`. Standard MiniMessage
names and Plexon's runtime names are reserved. A direct or indirect custom-tag
cycle makes reload fail while the previous valid configuration remains active.

## Per-tier custom tags

Each tier may define its own parsed fragments:

```yaml
placeholders:
  track_name: "<gradient:#fff176:#f59e0b><bold>Premium</bold></gradient>"
  track_badge: "<yellow>★</yellow>"

gui:
  title: "<dark_gray>Rewards <gray>• <track_badge> <track_name>"
```

Tier values override equally named global values only while that tier is the
active rendering context.

## PlaceholderAPI input

When PlaceholderAPI is installed and `text.placeholderapi.enabled` is true,
percent and bracket placeholders from other expansions work in:

- messages and message lists;
- inventory titles;
- GUI and reward item names/lore;
- tier display/custom tags;
- reward claim messages;
- console/player reward commands.

Example:

```yaml
lore:
  - "<gray>Rank: <white>%luckperms_primary_group_name%"
  - "<gray>Balance: <green>%vault_eco_balance_formatted%"
commands:
  - "[console] say %player_name% has %vault_eco_balance% before the reward"
```

## PlaceholderAPI output

Plexon registers an internal, persistent expansion. It requires no separate
eCloud download.

Global:

```text
%plexondailyrewards_version%
%plexondailyrewards_records%
```

Player values use the names from the built-in tag table:

```text
%plexondailyrewards_player%
%plexondailyrewards_group%
%plexondailyrewards_tier%
%plexondailyrewards_next_day%
%plexondailyrewards_streak%
%plexondailyrewards_claimed_today%
%plexondailyrewards_available%
%plexondailyrewards_availability%
%plexondailyrewards_availability_reason%
%plexondailyrewards_world_claims%
%plexondailyrewards_tier_availability%
%plexondailyrewards_month_day%
%plexondailyrewards_month_days%
%plexondailyrewards_monthly_claims%
%plexondailyrewards_monthly_claim_limit%
%plexondailyrewards_monthly_claims_left%
%plexondailyrewards_window_enabled%
%plexondailyrewards_window_start%
%plexondailyrewards_window_end%
%plexondailyrewards_status%
%plexondailyrewards_reset_time%
%plexondailyrewards_time_until_reset%
%plexondailyrewards_eligible_tiers%
%plexondailyrewards_available_tiers%
```

Append a tier ID to request an explicit track:

```text
%plexondailyrewards_streak_vip%
%plexondailyrewards_next_day_premium%
%plexondailyrewards_available_default%
%plexondailyrewards_time_until_reset_vip%
```

Global custom tags are exported as plain text:

```text
%plexondailyrewards_custom_server_name%
```

Tier tags use the player's highest tier when no suffix is supplied, or an
explicit tier suffix:

```text
%plexondailyrewards_custom_track_name%
%plexondailyrewards_custom_track_name_premium%
```

Placeholder values are cached per player/tier for
`text.placeholderapi.cache-milliseconds` (default 500 ms, bounded to 5000 ms).
Claims, resets, world changes, joins, quits, and reloads invalidate relevant
entries immediately. Live settings changes clear the cache immediately as well.

## Reward-command placeholders

Reward commands accept either `{name}` or `%name%` for Plexon values. External
PlaceholderAPI values retain their normal `%identifier%` or `{identifier}`
syntax.

```yaml
commands:
  - "[console] eco give {player} 500"
  - "[console] broadcast {player} claimed {tier} Day {day}"
  - "[player] warp rewards"
```

Commands default to console. Prefix with `[player]` to execute as the claimant.

## Testing and diagnostics

- `/dailyrewards placeholders [tier]` previews resolved Plexon values.
- `/dailyrewards parse <message>` parses a live MiniMessage string.
- `/dailyrewards diagnostics` reports versions, integration status, loaded
  tiers/records, pending claims, and selection settings.
