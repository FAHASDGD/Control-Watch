#!/usr/bin/env bash
# Run inside a dedicated west workspace with the pinned upstream checkout.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
cd "${1:?usage: bash watch/build.sh /path/to/healthypi_move}"
python3 "$here/apply.py" .
if [[ ! -f ../.west/config ]]; then
    west init -l .
fi
if [[ "$(realpath "$(west topdir)")" != "$(realpath ..)" || "$(west config manifest.path)" != "$(basename "$PWD")" ]]; then
    echo "Expected a dedicated west workspace with this repository as the manifest" >&2
    exit 1
fi

# Select only the modules used in the tested Move build, including imports.
names=$(cut -d' ' -f1 "$here/modules.lock" | paste -sd'|' -)
west config --local manifest.project-filter -- "-.*,+($names)"
if [[ ! -d ../zephyr/.git || ! -d ../nrf/.git || ${UPDATE_MODULES:-0} == 1 ]]; then
    west update -o=--depth=1 -n
fi
while read -r name path sha; do
    if [[ ! -d ../$path/.git || "$(git -C "../$path" rev-parse HEAD)" != "$sha" ]]; then
        echo "Missing or unexpected module: $name. Check local edits before retrying with UPDATE_MODULES=1." >&2
        exit 1
    fi
done < "$here/modules.lock"
west build app --board healthypi_move/nrf5340/cpuapp -- -DNCS_TOOLCHAIN_VERSION=NONE -DBOARD_ROOT=.
python3 "$here/package.py" .
