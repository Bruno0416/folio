#!/usr/bin/env bash
set -euo pipefail
commit=${1:?Candidate SHA}
[[ "$commit" =~ ^[0-9a-f]{40}$ ]]
run=$(gh run list --repo "${GITHUB_REPOSITORY:?}" --workflow candidate.yml --branch candidate --event push --commit "$commit" --status success --limit 1 --json databaseId --jq '.[0].databaseId // empty')
[[ "$run" =~ ^[0-9]+$ ]]
gh run download "$run" --repo "$GITHUB_REPOSITORY" --name "candidate-$commit" --dir build/promote
