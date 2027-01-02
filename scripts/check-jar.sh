#!/usr/bin/env bash
set -euo pipefail

jar=paper/target/Compoblocks.jar
entries=$(unzip -Z1 "$jar")
for required in plugin.yml com/compoblocks/paper/CompoblocksPlugin.class com/compoblocks/core/grid/StepResolver.class com/compoblocks/core/grid/Simulation.class \
    com/compoblocks/core/editor/Workshop.class com/compoblocks/paper/Sandbox.class com/compoblocks/paper/Palette.class \
    com/compoblocks/core/grid/MagneticField.class com/compoblocks/paper/MagnetEffects.class com/compoblocks/paper/MagneticRings.class \
    com/compoblocks/core/grid/Connections.class com/compoblocks/paper/ContactEffects.class \
    com/compoblocks/paper/TemplatePlacement.class com/compoblocks/paper/MarkerBatches.class com/compoblocks/paper/WorldEditSelection.class; do
    if ! grep -Fxq "$required" <<<"$entries"; then
        echo "Missing $required in $jar" >&2
        exit 1
    fi
done
if grep -Eq '^(org/bukkit/|io/papermc/|com/sk89q/|org/junit/|net/minecraft/)' <<<"$entries"; then
    echo "Unexpected server or test classes in $jar" >&2
    exit 1
fi
descriptor=$(unzip -p "$jar" plugin.yml)
grep -Fxq 'main: com.compoblocks.paper.CompoblocksPlugin' <<<"$descriptor"
grep -Eq "^version: '[0-9][^']*'" <<<"$descriptor"
grep -A2 '^  compoblocks.play:$' <<<"$descriptor" | grep -Eq '^    default: true$'
grep -A2 '^  compoblocks.editor:$' <<<"$descriptor" | grep -Eq '^    default: op$'
