#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC_DIR="$ROOT_DIR/docs/diagrams"
OUT_DIR="$ROOT_DIR/docs/assets/diagrams"

mkdir -p "$OUT_DIR"

for mmd in "$SRC_DIR"/*.mmd; do
  name="$(basename "$mmd" .mmd)"
  echo "Rendering $name (light + dark SVG)..."
  npx -y @mermaid-js/mermaid-cli -i "$mmd" -o "$OUT_DIR/${name}-light.svg" -t default -b white -w 1300
  npx -y @mermaid-js/mermaid-cli -i "$mmd" -o "$OUT_DIR/${name}-dark.svg" -t dark -b "#0d1117" -w 1300
done

echo "Done. Rendered SVGs written to $OUT_DIR"
