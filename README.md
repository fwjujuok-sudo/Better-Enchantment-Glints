# Glint Forge (Fabric, Minecraft 1.21.11)

Press **Z** in game to open the menu. Press Z again (or Esc) to close it.

## What is in the menu

- **Save** button at the top left. Edits are a live preview; closing without saving discards them.
- Item grid with enchantment glint previews. Each tile has an animated frame in its glint color.
- **Mode: All items / Per item** toggle.
- Glint types: **Solid**, **Gradient** (2 to 6 stops, add and remove), **Rainbow**, **Paint**.
- RGB color wheel plus a brightness slider, and 10 quick presets (white, red, orange, yellow, green, cyan, blue, purple, pink, gold).
- Speed slider and a Pulse toggle. Every type is animated.
- **Paint**: a 16x16 canvas for your own glint pattern (left click paints, right click erases). It tiles across the glint texture.
- **Reset** returns the current target to the vanilla glint.

Settings are saved to `config/glintforge.json`.

## How it works

The mod replaces the vanilla glint textures (`enchanted_glint_item.png` and `enchanted_glint_entity.png`) with dynamic textures that are regenerated every tick. The vanilla pattern is used as a brightness mask, so tinted glints keep the familiar shimmer.

## Known gaps (read this)

This was written without being able to compile or launch Minecraft, so expect to fix a few compile errors on the first build. Most likely spots:

1. **Input signatures** in `GlintMenuScreen` (`Click`, `KeyInput`, `mouseClicked(Click, boolean)`) follow the 1.21.9+ API.
2. **Texture setup** in `GlintTextures.update`: `NativeImageBackedTexture` constructor, `setFilter`, `setClamp`. The glint must repeat (not clamp) or it will look wrong.
3. **Yarn build number** in `gradle.properties`. Check https://fabricmc.net/develop for the exact one.

**Per-item colors are saved and shown in the menu, but are not applied in the world yet.** Minecraft 1.21.6+ defers item drawing, so by the time the glint is drawn the game no longer knows which item it belongs to. Right now every item uses the "All items" look. Finishing this needs a mixin into the glint layer selection that carries an item id through to draw time. Run `./gradlew genSources` and look at how `ItemRenderState` submits glint to find the hook point.

The menu layout is sized for a 427x240 scaled window (GUI scale 2 on 854x480) or larger. Smaller scaled windows will clip.

## Build

```
./gradlew build
```

The jar is in `build/libs/`. Needs Java 21.
