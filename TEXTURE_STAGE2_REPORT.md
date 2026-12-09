# Stage 2 texture update report

Source archive: `textures_from_new_jar(1).zip` (26.3 client textures).
- PNG entries applied: **1453** before compatibility reverts.
- Intentionally skipped size/layout files from `REPORT.txt`: **20**.
- Paths absent in the new JAR and therefore left as 1.14 versions: **427**.
- Additional compatibility reverts after UV review: **11** horse base sheets.
- Included-file dimension mismatches against original 1.14 assets: **0**.

## Backup and packaging

- Original texture tree copied to sibling folder: `desktopRuntime/resources/assets/minecraft/textures.backup-stage2`.
- Archive paths were overlaid only under `desktopRuntime/resources/assets/minecraft/textures/`; no file was renamed or moved.
- `target_teavm_wasm_gc/build.gradle.kts` sets `epkSources` to `../desktopRuntime/resources` and writes `javascript/assets.epk`; the WASM main bundle consumes that EPK. The desktop resource root is the same `desktopRuntime/resources` tree.
- Therefore the updated paths are included by the normal EPK rebuild (`makeMainWasmClientBundle`) as well as desktop resource loading.

## Reverted after UV review

The 1.14 horse model uses overlay geometry for saddle/bridle regions. The 26.3 base horse sheets alter those UV regions; keeping them would paint the wrong anatomy/overlays in the 1.14 model. Each of the following files was restored byte-for-byte from the original backup:

- `assets/minecraft/textures/entity/horse/donkey.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.
- `assets/minecraft/textures/entity/horse/horse_black.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.
- `assets/minecraft/textures/entity/horse/horse_brown.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.
- `assets/minecraft/textures/entity/horse/horse_chestnut.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.
- `assets/minecraft/textures/entity/horse/horse_creamy.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.
- `assets/minecraft/textures/entity/horse/horse_darkbrown.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.
- `assets/minecraft/textures/entity/horse/horse_gray.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.
- `assets/minecraft/textures/entity/horse/horse_skeleton.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.
- `assets/minecraft/textures/entity/horse/horse_white.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.
- `assets/minecraft/textures/entity/horse/horse_zombie.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.
- `assets/minecraft/textures/entity/horse/mule.png` — incompatible 26.3 base-sheet UV layout for the 1.14 horse/saddle/bridle model.

The four horse marking overlays (`horse_markings_blackdots.png`, `horse_markings_white.png`, `horse_markings_whitedots.png`, `horse_markings_whitefield.png`) were not reverted; their UV layout appeared compatible in the static comparison.

## Intentionally skipped 20 layout changes

- `gui/title/edition.png 1.14=[128, 16] new=[512, 64]`
- `gui/title/minecraft.png 1.14=[256, 256] new=[1024, 256]`
- `gui/title/background/panorama_0.png 1.14=[1024, 1024] new=[1, 1]`
- `gui/title/background/panorama_2.png 1.14=[1024, 1024] new=[1, 1]`
- `gui/title/background/panorama_overlay.png 1.14=[16, 128] new=[1, 1]`
- `gui/title/background/panorama_1.png 1.14=[1024, 1024] new=[1, 1]`
- `gui/title/background/panorama_5.png 1.14=[1024, 1024] new=[1, 1]`
- `gui/title/background/panorama_4.png 1.14=[1024, 1024] new=[1, 1]`
- `gui/title/background/panorama_3.png 1.14=[1024, 1024] new=[1, 1]`
- `font/nonlatin_european.png 1.14=[128, 304] new=[128, 536]`
- `font/accented.png 1.14=[144, 312] new=[144, 900]`
- `entity/ghast/ghast_shooting.png 1.14=[64, 32] new=[128, 64]`
- `entity/ghast/ghast.png 1.14=[64, 32] new=[128, 64]`
- `entity/illager/vex.png 1.14=[64, 64] new=[32, 32]`
- `entity/illager/vex_charging.png 1.14=[64, 64] new=[32, 32]`
- `entity/conduit/open_eye.png 1.14=[8, 8] new=[16, 16]`
- `entity/conduit/closed_eye.png 1.14=[8, 8] new=[16, 16]`
- `entity/conduit/wind.png 1.14=[64, 1024] new=[64, 704]`
- `entity/conduit/wind_vertical.png 1.14=[64, 1024] new=[64, 704]`
- `entity/slime/magmacube.png 1.14=[64, 32] new=[64, 64]`

## 427 paths absent from the new JAR

All 427 report entries remain untouched in their original 1.14 locations. No rename or move was applied.

## Verification limits

- All included PNG paths had corresponding 1.14 files and matching image dimensions before overlay; no size mismatches were found.
- Static texture-sheet review covered the updated zombie, skeleton, creeper, sheep, villager, enderman, spider, slime, and boat textures. Horse base textures were reverted as above.
- Player, pig, cow, bat, iron golem, and minecart paths were absent from the new archive and remain 1.14 textures.
- In-game visual verification of inventory/crafting/furnace/chest GUI, particles, sun/moon/clouds, and the full mob list was not available in this environment. This remains a runtime acceptance check.
