#!/usr/bin/env bash
# Compiles and runs layout.c against the active ROS 2 install ($CONDA_PREFIX, as set by pixi).
#
#   pixi run layout            # print the measured layouts
#   pixi run layout --write    # also store them as the test resource for this rcl major.minor
#   pixi run layout --check    # fail if they differ from the stored resource (ignoring the patch version)
#
# Needs a C compiler (cc) on PATH.
set -euo pipefail

cd "$(dirname "$0")/../../.."
prefix="${CONDA_PREFIX:?run this through pixi (pixi run layout), or set CONDA_PREFIX to a ROS 2 install}"

# ROS packages install headers as include/<pkg>/<pkg>/..., so add include/<pkg> for each; adding every folder
# under include/ would let some (e.g. Cyclone's idl/string.h) shadow system headers.
flags=()
for dir in "$prefix"/include/*/; do
  name="$(basename "$dir")"
  [ -d "$dir$name" ] && flags+=("-I$dir")
done

mkdir -p target/layout
cc -std=c11 "${flags[@]}" src/test/c/layout.c -o target/layout/layout
output="$(target/layout/layout)"
echo "$output"

version="$(echo "$output" | sed -n '1s/^rcl \([0-9]*\.[0-9]*\)\..*/\1/p')"
file="src/test/resources/com/github/jinahya/rclj/internal/layout-rcl-$version.txt"
case "${1:-}" in
  --write)
    mkdir -p "$(dirname "$file")"
    echo "$output" > "$file"
    echo "wrote $file" >&2
    ;;
  --check)
    if ! diff <(echo "$output" | tail -n +2) <(tail -n +2 "$file") >&2; then
      echo "layouts differ from $file" >&2
      exit 1
    fi
    echo "layouts match $file" >&2
    ;;
esac
