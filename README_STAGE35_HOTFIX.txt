Eaglercraft 1.14.4 — Stage 3.5 compile hotfix

Apply this on top of the already-extracted Stage 3.5 patch:

  unzip -o eaglercraft-1.14-worldgen118-stage35-compile-hotfix.zip -d .

Fixes:
- Adds the missing import net.minecraft.world.chunk.IChunk to
  Overworld118ChunkGenerator.java.
- Makes the Stage 3.5 diagnostic scripts check that the required game classes
  exist before compiling/running their standalone diagnostics.
- Adds the observed compile failure and correction to WORLDGEN_118_PORT_STATUS.md.

This hotfix does not assert that the compile has passed. Re-run the desktop
compile and report the result before running the diagnostics or TeaVM targets.
