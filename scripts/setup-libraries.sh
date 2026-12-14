#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p third_party
checkout() {
    local name=$1 revision=$2 dir=third_party/$1
    if [[ ! -e $dir ]]; then
        git clone --no-checkout "https://github.com/Bruno0416/$name.git" "$dir"
        git -C "$dir" checkout --detach "$revision"
    fi
    [[ $(git -C "$dir" rev-parse HEAD) == "$revision" && -z $(git -C "$dir" status --porcelain) ]] || {
        echo "Expected clean $name at $revision" >&2
        exit 1
    }
}
checkout fluent-icons-compose d8c76bc94d1cead82d5b5deef7fb4eb7bbcd2a9a
checkout expressive-motion-compose 5e7fdf2b913660a3719ca5eb87e1bffcdaa087d6
