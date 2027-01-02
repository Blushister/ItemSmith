# Itemsmith

An in-game item editor for Minecraft 1.21.1 on NeoForge, built for handing out unique items
after events.

Edit an item's name, lore, stats and components from a graphical editor, give it an aura,
abilities and a tooltip of its own, save it to a library as a numbered limited edition, and
keep a journal of who received what. Everything is server-authoritative: the client draws the
screens, the server decides what may change.

## Requirements

| | |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.0 or newer |
| Java | 21 |
| LuckPerms | optional |

## Installing

Drop the jar in `mods/`. It is needed on the server and on every client that should see the
custom models, auras and tooltips.

Without LuckPerms, permissions fall back to op levels, and the level required is set in the
config.

## Commands

| Command | What it does |
|---|---|
| `/itemsmith edit` | Opens the editor on the item in your main hand |
| `/itemsmith journal` | Opens the journal of every edit and handout (`log` still works) |
| `/itemsmith trace` | Says in chat where the item in hand came from, without opening a screen |
| `/itemsmith apotheosis` | Says what Apotheosis makes of the item in hand, and which of its affixes it will ignore |
| `/itemsmith library` | Opens the library of saved items |
| `/itemsmith give <players> <id>` | Hands a library entry to players (`@a` for everyone), by its six-character id |

## Permissions

| Node | Grants |
|---|---|
| `itemsmith.edit` | Opening the editor, the journal, and moderation actions |
| `itemsmith.appearance` | Name, lore, colour, display options, 3D model |
| `itemsmith.stats` | Durability, attributes, enchantments |
| `itemsmith.components` | Food, potion, item rules |
| `itemsmith.abilities` | Composing and testing abilities |
| `itemsmith.visuals` | Auras, aura sounds, tooltips |
| `itemsmith.library` | Saving, giving, taking and deleting library entries |
| `itemsmith.apotheosis` | Apotheosis rarity, sockets and affixes, when Apotheosis is installed |
| `itemsmith.nbt` | The raw `custom_data` tab |

An edit is charged to every node it touches, so somebody with `appearance` alone can rename
an item and nothing else.

## Configuration

`config/itemsmith-common.toml`, in five sections.

- **permissions** — the op level used when LuckPerms is absent.
- **limits** — the largest attribute modifier, enchantment level and durability an editor may
  apply.
- **session** — how long an editor session survives unapplied.
- **features** — `library`, `handoutLog`, `abilities`, `auras`, `tooltips`, `auraSounds`,
  `apotheosis`, and `tooltipHost`. Each switches off one whole feature; `tooltipHost` says
  which mod draws the window around a tooltip (`AUTO`, `ITEMSMITH`, `SIMPLY_TOOLTIPS`,
  `LEGENDARY_TOOLTIPS`).
- **audit** — whether every applied edit and every refusal is written to the server log.

## What it does

**Editing.** Seven tabs: appearance, stats, components, abilities, aura, tooltip, raw NBT --
and an eighth, Apotheosis, on servers that run it.
Gradients on names and lore, a live preview of the aura drawn from the same formulas the world
uses, and a tooltip preview rendered through the game's own pipeline rather than imitated.

**Auras.** Seventeen patterns, custom particles, seven sound layers, and a choice of where the
effect shows: held, worn, or lying on the ground. All of it is drawn client-side and costs the
server nothing. Each of those three places can have a look of its own.

**Copying a look.** *Copy style* in the editor keeps an item's aura, tooltip and skin;
*Paste style* gives them to the next one, without touching its stats.

**Abilities.** Composed as a sentence — a trigger, a shape, actions and their tunings — with a
plain-language reading of the result underneath the form.

**Tooltips.** Nine ready-made panels and an editor that rearranges the rows they are built
from. A panel is drawn from rectangles and the item's own accent colour, so nothing is shipped
as a texture and any colour works.

**Skins.** Thirteen original weapon models, from a dagger to a lance, with a bright layer for the
parts that glow. The Blockbench sources of the first ten are in `art/blockbench/`. Every asset is original and
redistributable.

**Your own models.** Drop a `.bbmodel` with its texture saved inside it in
`config/itemsmith/models/` on the server, and run `/reload`: players receive it and find it in the
Appearance tab, with nothing to install. The file name is the model's id (`a-z`, `0-9`, `_`).
It keeps the size it was drawn at, 16 units a block; a group named `grip` says where the hand
closes. An optional `<name>_glowmask.png` beside it marks the parts that glow.

**Library and journal.** Save a finished item as a numbered edition, hand copies out by
command or from the screen, and read back who got which number. Revoking an edition removes it
from players who are online, from anyone else at their next login, and destroys any copy still
in a chest the next time it is opened.

## Performance

The rules the server-side code follows: no work on a tick, nothing proportional to the size of
the world, and an early exit for the case where nothing has been configured. A revoked item is
checked for when a player opens a container, which costs under a microsecond for a double
chest, and nothing at all when nothing is revoked.

## Other mods

Itemsmith has no hard dependency on any of these. Each is found at runtime, and an absent one
is a feature that quietly does not appear rather than a crash.

**Tooltip mods.** A tooltip window has exactly one owner, chosen **per item** in the Tooltip
tab. Itemsmith draws its own panel and its presets by default. Simply Tooltips can instead be
handed the whole description through its provider API and draw every part of it, so the item
gets that mod's borders and animation while keeping its own colours, tags and text, and the
editor offers its border list. Legendary Tooltips keeps its frame and is given the item's
colours for it, while Itemsmith still builds the rows inside. Only the mods actually installed
are offered; `tooltipHost` in the config is the default for items that do not choose.

An item that chose one owner is not drawn by the others: Legendary Tooltips has no interface
for opting out, so Itemsmith carries a single mixin into its frame lookup that says "not this
item" and nothing else. It is skipped outright when that mod is absent, and every item
Itemsmith has never touched is framed exactly as before. This is what stops an item's name
being drawn twice inside two nested frames on a pack that runs several of them.

**Apotheosis.** The editor can set an item's rarity band, its affixes and their strength, how
many sockets it carries and which gem sits in each at which purity, and a bonus to its
durability -- all charged to `itemsmith.apotheosis` and bounded by the same server-side
validator as everything else.

The rarity comes first and gates the rest, because Apotheosis ignores affixes on an item
without one. Nothing is offered that Apotheosis would then throw away: an affix appears only
when it says that affix applies to this item at this band, a gem only when it has a bonus for
this kind of item, and both are dropped when the band or the socket count changes underneath
them. `/itemsmith apotheosis` asks that mod directly what it makes of the item in hand, which
is the fastest way to find out why something is not showing.

Read and written through Apotheosis' own data components and codecs rather than its internals,
except for building a gem, which Apotheosis does itself from a gem and a purity.

**LuckPerms.** Used for permissions when present; otherwise every node falls back to the
configured op level.

## Licence

GNU Lesser General Public License, version 3 or later. The text is in
[COPYING.LESSER](COPYING.LESSER) and [COPYING](COPYING); [NOTICE.md](NOTICE.md) says what it
means in practice.

You may run it anywhere and change it freely. If you hand a modified Itemsmith to anyone, the
modifications travel with it under the same licence. Another mod may depend on Itemsmith and
keep whatever licence it likes.
