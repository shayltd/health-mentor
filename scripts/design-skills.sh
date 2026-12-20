#!/usr/bin/env bash
# Installs the four design skills this project is reviewed against.
# They are not committed: they are large and they belong to their authors.
#   hallmark          Together AI, anti-slop gates + the sloplint linter
#   emil skills       Emil Kowalski, motion and UI polish
#   taste-skill       Leonxlnx, art direction + browser self-check
#   ui-ux-pro-max     nextlevelbuilder, design-system reasoning rules
set -euo pipefail
DEST="${1:-$HOME/.claude/skills}"
TMP="$(mktemp -d)"
mkdir -p "$DEST"
git clone --depth 1 -q https://github.com/Nutlope/hallmark.git "$TMP/hallmark"
git clone --depth 1 -q https://github.com/emilkowalski/skills.git "$TMP/emil"
git clone --depth 1 -q https://github.com/Leonxlnx/taste-skill.git "$TMP/taste"
git clone --depth 1 -q https://github.com/nextlevelbuilder/ui-ux-pro-max-skill.git "$TMP/uiux"
cp -R "$TMP/hallmark/skills/hallmark" "$DEST/hallmark"
cp -R "$TMP/uiux/.claude/skills/ui-ux-pro-max" "$DEST/ui-ux-pro-max"
cp -R "$TMP/taste/skills/taste-skill" "$DEST/taste-skill"
for s in emil-design-eng animate improve-animations apple-design break-ui review-animations; do
  cp -R "$TMP/emil/skills/$s" "$DEST/$s"
done
rm -rf "$TMP"
echo "installed in $DEST"
echo
echo "audit this app:"
echo "  node $DEST/hallmark/scripts/sloplint.mjs index.html --scope app"
