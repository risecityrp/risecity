# Rise City — v1.3.1 recovery candidate
- Launcher baseline: v1.3.0, package com.risecity.mobile.
- Version name 1.3.1; Android version code 135 (permits install over version codes 131–134 with same signature).
- Native code rebuilt for arm64-v8a and armeabi-v7a. Restore the original animation loader for the upstream native source; use merged ANP3 blocks without modifying native animation tables.
- Restore v1.3.0 streaming behavior; remove experimental world request calls introduced in the later attempt. Preserve IMG directory physical sequence when repacking.
- Verify the complete existing mod ZIP by SHA-256; handle ignored ranges by restarting from zero, validate each selected resource by CRC, and stage normalized paths before activation. Do not execute external scripts or overwrite collision data.
- Canonical model-ID mappings have priority, otherwise use exact name in its own IMG. Mod animations override same names, originals supply missing names. Separate validated texture banks and force actual DXT format when available.
- Fresh journal marker isolates v1.3.1 recovery from the old 1.3.1–1.3.4 state and restores originals first.
- Graphics: frame-rate update on render thread and Android display mode request; full-size default, render scale configured at surface creation.
- Native decoder and GPU behavior require testing on a physical Android client; no device was attached. Do not publish as stable before testing. Do not delete the old releases until the new candidate is verified.
- This patch contains helper/source changes only, no game assets, music, game packages or credentials. Native delta for the old recovery attempt is included; build inputs remain in the original local project. The patch is not a standalone Android source tree.

## Tests

```text
PASS: files_texdb_gta3.img.dir: 13562 unique directory entries
PASS: files_texdb_gta_int.img.dir: 1967 unique directory entries
PASS: files_texdb_player.img.dir: 152 unique directory entries
PASS: files_texdb_samp.img.dir: 1462 unique directory entries
PASS: base_texdb_gta3.img.dir: 13557 unique directory entries
PASS: base_texdb_gta_int.img.dir: 1967 unique directory entries
PASS: base_texdb_player.img.dir: 152 unique directory entries
PASS: base_texdb_samp.img.dir: 1462 unique directory entries
PASS: mod animation priority + base fallback; model ID mapping; visuals replaced / collision preserved; content allowlist.
base_anim_ped.ifp ANP3 ped 294
mod_files_anim_ped.ifp ANP3 ped 330
mod_files_SAMP_ped.ifp ANP3 ped 294
ped clips replaced 294
IFPs successfully merged 133, failures 0
IMG merge 133
PASS: old mod rollback, mandatory migration, 20 real texture indexes, 1 malformed rejected
```
f10d5ccea647f468590963327ea3c054ad1fe88fb792cadfc126aee0c9c3f213  release/Rise_City.apk
