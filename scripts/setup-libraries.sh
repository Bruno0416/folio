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
checkout fluent-icons-compose 720d98d1bfe17ac754f929d78dec08dd10b77a95
checkout expressive-motion-compose 218c36f54e834add4e05be9d6347e82a591023c5
