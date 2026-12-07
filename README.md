# Spec Shouts

Your character shouts a random phrase you picked when you use a weapon's special attack.
You see it above your own head, and so does anyone in your RuneLite party who also has the plugin.
Nobody else sees anything.

## The side panel

Click the orange speech-bubble icon in the RuneLite sidebar.

- **Equipped** shows the weapon you're holding and how many shouts it has. Its card gets an orange bar.
- **Add equipped weapon** adds whatever you're holding, so you don't have to type its exact name.
- Or type a weapon name / item ID and press **Add**. It asks for the first shout.
- Type in a card's box and press Enter (or **+**) to add a shout. **✕** removes a shout or a weapon.
- Click a shout to preview it above your head without using a spec.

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
- The text is set only on your own client, so other players never see it.
- If you're in a party (core **Party** plugin), the chosen phrase is sent to party members. Their client shows it
  above your head if you're on the same world and in view. Everyone sees the same phrase.

## Running it

Open the folder in IntelliJ, then run the `run` Gradle task (or `SpecShoutsPluginTest.main`).
That starts RuneLite in developer mode with the plugin loaded.

To test the party part, both people need the plugin (sideloaded, or once it's on the Plugin Hub).
