# Slopmatica

A ground-up Litematica replacement for Minecraft 26.2, 26.3 and 26.4 (Fabric, client-side).

**NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.**

Loads `.litematic` files from the game's `schematics` folder and shows them as a hologram:
vanilla-textured, slightly see-through ghost blocks with outlines traced from each block's
actual model:

- **blue**: missing
- **green**: correct
- **yellow**: right block, wrong orientation or variant (including look-alikes such as waxed vs
  unwaxed copper); outlines the shape the schematic wants
- **red**: a different block; outlines the block that is there

## Use

- **M** opens the menu: load schematics (with search across subfolders), manage placements,
  options.
- **J** opens the Quick Menu (a hotbar or a wheel of actions), **K** the build view (free camera,
  move/select/crop tools; **V** saves the selection there), **B** sets a selection corner.
- Every keybind lives in vanilla Options > Controls > Key Binds > Slopmatica (or the menu's
  Options > Key Binds...).
- The local-only edition (`slopmatica-local-<version>.jar`) has no online features at all.
- `/slopmatica` has commands for load, move, nudge, rotate, mirror, show/hide and opacity.

Requires Fabric API and Fabric Loader 0.19.5+ (0.20.1+ on 26.4).

## Build

    ./gradlew build        # jar in build/libs, for 26.3
    ./gradlew build -Pmc=26.4
    ./gradlew test

One source tree builds every version. The code on disk is 26.3's; for other versions the build
copies it into build/generated/mc/<version> and rewrites it there:

- `//#if MC >= 26.4` / `//#else` / `//#endif` blocks pick code per version (lines for other
  versions are kept as `//$ ` comments; `checkBaseSources` checks the files stay in 26.3 form),
- `versions/<version>.replace` lists plain or regex renames (packages, changed signatures),
- `src/mc/<version>/java` holds whole files that differ too much to share (helpers in `mc/Mc.java`).

Each version's dependencies live in `versions/<version>.properties`.
