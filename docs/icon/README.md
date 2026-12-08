# SpawnCommands icon

## The icon

`docs/icon/icon.png` is the current icon. Its SHA-256 is `808b6a3ca5f9fea93dbb4910321324edaf8077af2b88944b622e9f8bfb6e0297`.

## Making the icon

The icon is a deterministic Pillow rescale of the shipped capture frame. Its regeneration reads only native_scale.py and frames/spawncommands-spawn-wide-full.png. The committed output scene or metadata is kept when the render writes one. Files for rejected candidates, earlier icons, capture harnesses, verification runs and duplicate round-3 copies were removed because this render does not read them.

## Regenerating

```sh
cd docs/icon/provenance && python3 native_scale.py
```

Compare the regenerated pixels with the committed icon. Blender renders in this repository were run headless on CPU.
