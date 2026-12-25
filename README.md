# Nibble assets

Pose stills of Nibble, the green caterpillar pet. The Nibble home screen widget loads these images.

Poses: content, happy, loved, hungry, eager, eating, drinking, sleeping.

## Nibble app

Nibble is an orange tabby with a real skeleton. Code computes each pose, so walking, eating, drinking and playing blend into each other.

- App: the live room. Stroke the cat, throw the yarn, tap a bowl, tap the floor, tap the window for bedtime.
- Live wallpaper: the same room behind your icons.
- Widget: clips rendered from the same rig. Android widgets only play frames and receive taps.

Install: open the latest release and download `nibble.apk`.

Source: `CatRig.kt` (skeleton and drawing), `CatWorld.kt` (actions and movement), `Room.kt`, `Stage.kt` (touch). The desktop tools in `tools/` compile with those files: `WidgetClips.kt` renders the widget clips and `Clips.kt`, `Check.kt` soak-tests the engine, `Preview.kt` makes sheets and a film.

Each push to `main` builds the app with GitHub Actions and updates the release.
