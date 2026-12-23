# Battle Shouts

*(Previously called Spec Shouts.)*

Your character shouts a random phrase you picked when you use a weapon's special attack, cast Vengeance,
Lunar or Arceuus spells, or die.
You see it above your own head, and so does anyone in your RuneLite party who also has the plugin.
Nobody else sees anything.

## Vengeance shouts

The side panel has a **Vengeance** section with three cards:

- **When you cast Vengeance**
- **When you cast Vengeance Other**
- **When your Vengeance triggers**: replaces the normal "Taste vengeance!" above your head, for you and your party

In the settings text box, use these in place of a weapon name:

```
[Vengeance] : cyan:Come at me!
[Vengeance Other] : Go get 'em
[Vengeance trigger] : red:shake:Taste THAT!
```

## Lunar spell shouts

The side panel's **Lunar spells** section has cards for **Cure Me**, **Heal Other**, **Cure Other** and **Humidify**.
In the settings text box, use `[Cure Me]`, `[Heal Other]`, `[Cure Other]` or `[Humidify]` in place of a weapon.

- Humidify is spotted by its own casting animation, so it works anywhere you cast it.
- Cure Me, Heal Other and Cure Other share a casting animation, so the plugin remembers which one you clicked
  and shouts when the Magic XP for it arrives (within 10 ticks, to allow walking to a party member).
  A cast that fails, like Cure Me when you're not poisoned, gives no XP and doesn't shout.

## Arceuus spell shouts

The side panel's **Arceuus spells** section has cards for summoning a **thrall** (any of the nine Resurrect spells),
**Death Charge** and **Mark of Darkness**. In the settings text box, use `[Thrall]`, `[Death Charge]` or `[Mark of Darkness]`.

## Death shouts

The side panel's **Death** section has a **When you die** card. One of its shouts is picked when you die,
and your party sees it too. In the settings text box, use `[Death] : phrase | phrase`.

## Chat effects

Shouts use the same colour and effect prefixes as in-game chat, colour first then effect:

```
red:wave:Stab stab!
flash1:For Armadyl!
glow2:shake:Big number incoming
```

- **Colours:** yellow (default), red, green, cyan, purple, white, flash1, flash2, flash3, glow1, glow2, glow3, rainbow
- **Effects:** wave, wave2, shake, scroll, slide

## The side panel

Click the orange speech-bubble icon in the RuneLite sidebar.

- **Equipped** shows the weapon you're holding and how many shouts it has. Its card gets an orange bar.
- **Add equipped weapon** adds whatever you're holding, so you don't have to type its exact name.
- Or type a weapon name / item ID and press **Add**. It asks for the first shout.
- Type in a card's box and press Enter (or **+**) to add a shout. **✕** removes a shout or a weapon.
- Click a shout to preview it above your head without using a spec.

Click a section header (Weapons, Vengeance, Lunar spells, Arceuus spells, Death) to fold it up, or use **Expand all / Collapse all**.
Each header shows how many shouts are inside, and the plugin remembers which sections you folded.

The panel and the settings box edit the same list, so changes in one show up in the other.
(Saving from the panel rewrites the settings box, so any `#` comment lines you added there are dropped.)

## Setting up shouts by text

You can also type the list directly. In the plugin's settings, put one weapon per line in **Weapon shouts**:

```
# Weapon : phrase | phrase | phrase
Dragon dagger* : Stab stab! | Double trouble!
Armadyl godsword : For Armadyl! | Big number incoming
11802 : This line uses an item ID
* : Any other weapon says this
```

- **Weapon** can be the exact item name (not case sensitive), an item ID, or a name ending in `*`
  to match every variant (`Dragon dagger*` matches `Dragon dagger(p++)` too).
- A line that's just `*` matches any weapon. The first matching line wins, so put it last.
- Separate phrases with `|`. One is picked at random each spec, and it won't repeat the last one if there's another choice.
- Lines starting with `#` are ignored. Phrases are capped at 80 characters.

Other settings: **Display time** (in ticks), **Share with party**, **Show party shouts**.

## How it works

- A spec is detected when your special attack energy drops. The weapon in your weapon slot at that moment picks the line.
- The Soulreaper axe (and its (o) version) uses soul stacks instead of spec energy, so its Behead special is spotted by its animation instead.
- The text is drawn by the plugin on your own screen only (so it can do the chat effects), so other players never see it.
- If you're in a party (core **Party** plugin), the chosen phrase is sent to party members. Their client shows it
  above your head if you're on the same world and in view. Everyone sees the same phrase.

## Running it

Open the folder in IntelliJ, then run the `run` Gradle task (or `SpecShoutsPluginTest.main`).
That starts RuneLite in developer mode with the plugin loaded.

To test the party part, both people need the plugin (sideloaded, or once it's on the Plugin Hub).
