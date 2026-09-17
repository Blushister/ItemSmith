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
| `/itemsmith library` | Opens the library of saved items |
| `/itemsmith give <player> <id>` | Hands a library entry to a player, by its six-character id |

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
| `itemsmith.nbt` | The raw `custom_data` tab |

An edit is charged to every node it touches, so somebody with `appearance` alone can rename
an item and nothing else.

## Configuration

`config/itemsmith-common.toml`, in five sections.

- **permissions** — the op level used when LuckPerms is absent.
- **limits** — the largest attribute modifier, enchantment level and durability an editor may
  apply.
- **session** — how long an editor session survives unapplied.
- **features** — `library`, `handoutLog`, `abilities`, `auras`, `tooltips`, `auraSounds`.
  Each switches off one whole feature.
- **audit** — whether every applied edit and every refusal is written to the server log.

## What it does

**Editing.** Seven tabs: appearance, stats, components, abilities, aura, tooltip, raw NBT.
Gradients on names and lore, a live preview of the aura drawn from the same formulas the world
uses, and a tooltip preview rendered through the game's own pipeline rather than imitated.

**Auras.** Seventeen patterns, custom particles, seven sound layers, and a choice of where the
effect shows: held, worn, or lying on the ground. All of it is drawn client-side and costs the
server nothing.

**Abilities.** Composed as a sentence — a trigger, a shape, actions and their tunings — with a
plain-language reading of the result underneath the form.

**Tooltips.** Nine ready-made panels and an editor that rearranges the rows they are built
from. A panel is drawn from rectangles and the item's own accent colour, so nothing is shipped
as a texture and any colour works.

**Skins.** Ten original weapon models, each a stack of boxes following a drawn silhouette, with
an animated layer for the glow and the ornaments. Every asset is original and redistributable.

**Library and journal.** Save a finished item as a numbered edition, hand copies out by
command or from the screen, and read back who got which number. Revoking an edition removes it
from players who are online, from anyone else at their next login, and destroys any copy still
in a chest the next time it is opened.

## Performance

The rules the server-side code follows: no work on a tick, nothing proportional to the size of
the world, and an early exit for the case where nothing has been configured. A revoked item is
checked for when a player opens a container, which costs under a microsecond for a double
chest, and nothing at all when nothing is revoked.

## Licence

GNU Lesser General Public License, version 3 or later. The text is in
[COPYING.LESSER](COPYING.LESSER) and [COPYING](COPYING); [NOTICE.md](NOTICE.md) says what it
means in practice.

You may run it anywhere and change it freely. If you hand a modified Itemsmith to anyone, the
modifications travel with it under the same licence. Another mod may depend on Itemsmith and
keep whatever licence it likes.
