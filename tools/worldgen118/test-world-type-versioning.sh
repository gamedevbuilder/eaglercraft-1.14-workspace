#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SRC="$ROOT/src/main/java/net/minecraft/world/WorldType.java"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

mkdir -p "$TMP/src/net/minecraftforge/api/distmarker" "$TMP/src/net/minecraft/world"
cat > "$TMP/src/net/minecraftforge/api/distmarker/Dist.java" <<'JAVA'
package net.minecraftforge.api.distmarker;
public enum Dist { CLIENT, DEDICATED_SERVER }
JAVA
cat > "$TMP/src/net/minecraftforge/api/distmarker/OnlyIn.java" <<'JAVA'
package net.minecraftforge.api.distmarker;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.FIELD})
public @interface OnlyIn { Dist value(); }
JAVA
cat > "$TMP/src/net/minecraft/world/WorldTypeVersioningTest.java" <<'JAVA'
package net.minecraft.world;

public final class WorldTypeVersioningTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static WorldType load(String serializedName, int version) {
        WorldType type = WorldType.byName(serializedName);
        check(type != null, "unknown serialized generator name: " + serializedName);
        return type.isVersioned() ? type.getWorldTypeForGeneratorVersion(version) : type;
    }

    public static void main(String[] args) {
        check(WorldType.DEFAULT.getVersion() == 2, "DEFAULT must be generator version 2");
        check(WorldType.AMPLIFIED.getVersion() == 2, "AMPLIFIED must be generator version 2");
        check(WorldType.DEFAULT.isVersioned(), "DEFAULT must use version mapping");
        check(WorldType.AMPLIFIED.isVersioned(), "AMPLIFIED must use version mapping");

        check(load("default", 0) == WorldType.DEFAULT_1_1, "default v0 must load as DEFAULT_1_1");
        check(load("default", 1) == WorldType.DEFAULT_LEGACY, "default v1 must load with legacy generator");
        check(load("default", 2) == WorldType.DEFAULT, "default v2 must load with 1.18 generator type");
        check(load("amplified", 0) == WorldType.AMPLIFIED_LEGACY, "amplified v0 must remain legacy");
        check(load("amplified", 1) == WorldType.AMPLIFIED_LEGACY, "amplified v1 must remain legacy");
        check(load("amplified", 2) == WorldType.AMPLIFIED, "amplified v2 must use 1.18 generator type");

        /* WorldInfo writes getSerialization()+getVersion(); loading that pair must round-trip. */
        WorldType defaultLegacy = load("default", 1);
        check("default".equals(defaultLegacy.getSerialization()), "legacy default must serialize as 'default'");
        check(defaultLegacy.getVersion() == 1, "legacy default must keep generatorVersion 1");
        check(load(defaultLegacy.getSerialization(), defaultLegacy.getVersion()) == defaultLegacy,
                "legacy default level.dat pair must round-trip");

        WorldType amplifiedLegacy = load("amplified", 0);
        check("amplified".equals(amplifiedLegacy.getSerialization()), "legacy amplified must serialize as 'amplified'");
        check(amplifiedLegacy.getVersion() == 0, "legacy amplified must keep generatorVersion 0");
        check(load(amplifiedLegacy.getSerialization(), amplifiedLegacy.getVersion()) == amplifiedLegacy,
                "legacy amplified level.dat pair must round-trip");

        check(!WorldType.DEFAULT_118.canBeCreated(), "default_118 must be hidden from create-world");
        check(!WorldType.AMPLIFIED_118.canBeCreated(), "amplified_118 must be hidden from create-world");
        check(!WorldType.DEFAULT_LEGACY.canBeCreated(), "legacy default must be hidden from create-world");
        check(!WorldType.AMPLIFIED_LEGACY.canBeCreated(), "legacy amplified must be hidden from create-world");
        check(!WorldType.DEFAULT_1_1.canBeCreated(), "default_1_1 must remain hidden");

        check(WorldType.FLAT.getId() == 1, "FLAT id changed");
        check(WorldType.LARGE_BIOMES.getId() == 2, "LARGE_BIOMES id changed");
        check(WorldType.AMPLIFIED.getId() == 3, "AMPLIFIED id changed");
        check(WorldType.BUFFET.getId() == 5, "BUFFET id changed");
        check(WorldType.DEBUG_ALL_BLOCK_STATES.getId() == 6, "DEBUG id changed");

        check(WorldType.byName("default") == WorldType.DEFAULT, "serialized default must resolve to canonical type before version mapping");
        check(WorldType.byName("amplified") == WorldType.AMPLIFIED, "serialized amplified must resolve to canonical type before version mapping");
        System.out.println("WorldType versioning tests passed.");
    }
}
JAVA

javac --release 11 -d "$TMP/classes" \
  "$TMP/src/net/minecraftforge/api/distmarker/Dist.java" \
  "$TMP/src/net/minecraftforge/api/distmarker/OnlyIn.java" \
  "$SRC" \
  "$TMP/src/net/minecraft/world/WorldTypeVersioningTest.java"
java -cp "$TMP/classes" net.minecraft.world.WorldTypeVersioningTest
