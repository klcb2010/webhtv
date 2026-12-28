#!/usr/bin/env bash
# Fengmi mod entry (FongMi/TV 5.8.9 base): applies every customisation that
# lives under mod/fengmi. Usage: bash mod/fengmi/apply.sh <REPO_ROOT>
set -euo pipefail

ROOT="${1:-$(pwd)}"
ROOT="$(cd "$ROOT" && pwd)"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

python3 "$HERE/hooks/apply_fengmi.py" "$ROOT"

for script in "$HERE"/hooks/*.py; do
  [ -f "$script" ] || continue
  base="$(basename "$script")"
  [ "$base" = "apply_fengmi.py" ] && continue
  echo "[fengmi] run hook $base"
  python3 "$script" "$ROOT"
done
