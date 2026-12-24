# Ground Zero

Real nuclear weapons for Minecraft at true scale: one block is one metre, the weapons are their
real size, and the fireball, heat flash, shockwave, crater and buoyant mushroom cloud follow the
published weapons-effects scaling laws (Glasstone & Dolan).

Two versions are built from this one tree, and stay in step:

| folder | loader | Minecraft |
|---|---|---|
| `neoforge-26.4/` | NeoForge | 26.4 / 26.4.1 |
| `forge-1.20.1/` | Forge | 1.20.1 |
| `common/` | shared by both | weapon data, blast and cloud physics, models, textures, sounds, language |

Anything that does not touch Minecraft's API goes in `common/` so both versions get it at once.
`tools/make_assets.py` writes the shared assets and each version's data. CI builds and
screenshot-tests both versions on every push.
