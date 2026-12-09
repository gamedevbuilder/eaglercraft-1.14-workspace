Eaglercraft 1.14.4 — Stage 3.5 river field + wet shoreline shading

Apply this additive patch at the root of the already Stage-3-patched workspace:

  unzip -o eaglercraft-1.14-worldgen118-stage35-patch.zip -d .

Then follow the full verification commands in WORLDGEN_118_PORT_STATUS.md.

Important:
- This patch assumes Stage 1, Stage 2, Stage 2.1 and Stage 3 are already present.
- It is not a complete workspace archive and must not be extracted over an
  unmodified 1.14.4 source tree.
- It adds no block IDs, fluids, chunk/save/network fields or renderer shaders.
- Rivers are a deterministic local noise field, not a global watershed.
- Vanilla water does not gain custom boat/item/mob currents.
- Stage 3.5 client builds, automated full-block chunk order/leak tests, map
  inspection, and in-game acceptance are pending in the target Codespaces tree.
- No Streams Reflowing code/data/assets were accessed or copied.

The implementation and its explicit limitations are documented in
WORLDGEN_118_PORT_STATUS.md.
