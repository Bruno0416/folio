#!/usr/bin/env bash
# Reproduce Folio's GitHub workflows on this machine while GitHub Actions stays disabled.
#
# The workflow YAML remains the single source of truth. Every job is read from
# .github/workflows in the commit under test and every `run:` block is executed verbatim
# with the shell flags GitHub uses (bash --noprofile --norc -eo pipefail). Only services
# that exist on GitHub are replaced, each by an explicit local equivalent:
#   actions/checkout          -> clean `git clone --shared` of the commit in a private workspace
#   actions/upload-artifact   -> immutable copy under build/ci-local/runs/<id>/artifacts/<name>
#   gh (run list/download/api)-> shim that serves only local run records and refuses anything else
#   sdkmanager                -> shim that verifies packages are installed and never installs
#   emulator boot             -> refusal unless ANDROID_SERIAL is the named disposable AVD
#   production secrets        -> a disposable key generated per run and deleted on exit
# Nothing is pushed, tagged on a remote or published. Publication commands are only printed.
# See docs/release/local-ci.md for the equivalence matrix.
set -euo pipefail
umask 022

ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
REAL_GIT=$(command -v git)
STATE=${CI_LOCAL_STATE:-$ROOT/build/ci-local}
export ANDROID_HOME=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
export ANDROID_SDK_ROOT=$ANDROID_HOME
ACTIONLINT_VERSION=1.7.12
ACTIONLINT_SHA256=8aca8db96f1b94770f1b0d72b6dddcb1ebb8123cb3712530b08cc387b349a3d8
GITHUB_TOKEN_PLACEHOLDER=ci-local-placeholder-not-a-token

usage() {
    cat <<'EOF'
Usage: scripts/ci-local.sh PHASE [options]

Phases (each runnable on its own):
  quality                 quality.yml/validate on a clean checkout of --commit
  candidate               candidate.yml/validate on a clean checkout of --commit (needs --avd)
  promotion --dry-run     promotion.yml/validate on a simulated PR merge of --candidate into --main
  release --dry-run       release.yml/validate + sign (disposable key) + release assets
  all --dry-run           quality, candidate, promotion and release for --commit

Utilities (used by the phases and by scripts/test-promotion-negatives.sh):
  lint-workflows          pinned actionlint, check-workflows.py, bash -n and shellcheck if present
  fetch-candidate SHA --dest DIR
                          scripts/fetch-candidate.sh against the local run store
  sign --inputs DIR --out DIR [--cert-out FILE] [--commit REV]
                          release.yml/sign with a disposable key on a prepared release-inputs dir
  release-assets --signed DIR --cert SHA256 --tag vX.Y.Z --notes FILE --image FILE --out DIR
                 [--pem FILE] [--source FILE]
                          build the user-facing layout (Folio.apk, optional public certificate
                          folio-release.pem and complete source archive) and verify it from a
                          clean directory
  verify-release-assets DIR --cert SHA256 --tag vX.Y.Z

Options:
  --commit REV        commit to validate (default HEAD; uncommitted changes are never included)
  --main REF          stable branch the promotion targets (default main)
  --candidate SHA     candidate commit for promotion/release (all: the --commit just validated)
  --tag-commit REV    release: existing commit on --main to tag instead of a simulated merge
  --tag vX.Y.Z        release tag (default v<versionName of the candidate>)
  --notes FILE        RELEASE_NOTES.md source (default docs/release/RELEASE_NOTES-<tag>.md if present)
  --image FILE        release-<tag>.png source; release assets are skipped without it
  --avd NAME          disposable AVD that ANDROID_SERIAL must be running (or CI_LOCAL_AVD)
  --repo OWNER/NAME   value for GITHUB_REPOSITORY (default: parsed from the origin URL)
  --keep-work         keep the temporary workspaces after a successful run
  --dry-run           required by promotion, release and all: never publish anything

Environment: ANDROID_HOME (default ~/Android/Sdk), ANDROID_SERIAL, CI_LOCAL_AVD,
CI_LOCAL_STATE (default build/ci-local), CI_LOCAL_WORK (workspace parent, default
build/ci-local/work), JAVA_HOME_21_X64 (default: detected from java on PATH).
EOF
}

log() { printf '[ci-local] %s\n' "$*" >&2; }
die() { printf '[ci-local] ERROR: %s\n' "$*" >&2; exit 1; }

# ---------------------------------------------------------------------------------------------
# Option parsing
# ---------------------------------------------------------------------------------------------
PHASE=${1:-}
[[ -n $PHASE ]] || { usage >&2; exit 2; }
shift
COMMIT=HEAD MAIN_REF=main CANDIDATE='' TAG_COMMIT='' TAG='' NOTES='' IMAGE='' AVD_NAME=${CI_LOCAL_AVD:-}
SLUG='' KEEP_WORK=false DRY_RUN=false DEST='' INPUTS='' OUT='' CERT_OUT='' SIGNED='' CERT='' LABEL=''
POSITIONAL=()
while (($#)); do
    case $1 in
        --commit) COMMIT=${2:?}; shift ;;
        --main) MAIN_REF=${2:?}; shift ;;
        --candidate) CANDIDATE=${2:?}; shift ;;
        --tag-commit) TAG_COMMIT=${2:?}; shift ;;
        --tag) TAG=${2:?}; shift ;;
        --notes) NOTES=${2:?}; shift ;;
        --image) IMAGE=${2:?}; shift ;;
        --avd) AVD_NAME=${2:?}; shift ;;
        --repo) SLUG=${2:?}; shift ;;
        --dest) DEST=${2:?}; shift ;;
        --inputs) INPUTS=${2:?}; shift ;;
        --out) OUT=${2:?}; shift ;;
        --cert-out) CERT_OUT=${2:?}; shift ;;
        --signed) SIGNED=${2:?}; shift ;;
        --cert) CERT=${2:?}; shift ;;
        --label) LABEL=${2:?}; shift ;;
        --pem) PEM=${2:?}; shift ;;
        --source) SOURCE_ARCHIVE=${2:?}; shift ;;
        --keep-work) KEEP_WORK=true ;;
        --dry-run) DRY_RUN=true ;;
        -h|--help) usage; exit 0 ;;
        -*) die "unknown option $1" ;;
        *) POSITIONAL+=("$1") ;;
    esac
    shift
done

if [[ -z $SLUG ]]; then
    origin=$("$REAL_GIT" -C "$ROOT" remote get-url origin 2>/dev/null || true)
    if [[ $origin =~ github\.com[:/]([^/]+/[^/]+)$ ]]; then SLUG=${BASH_REMATCH[1]%.git}; else SLUG=local/folio; fi
fi
[[ $SLUG =~ ^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$ ]] || die "invalid --repo $SLUG"

# ---------------------------------------------------------------------------------------------
# Run bookkeeping, logging and cleanup
# ---------------------------------------------------------------------------------------------
exec 3>&1 4>&2
RUN_ID='' RUN_DIR='' RUN_FINALIZED=true SHIM_DIR=''
# WORK_PATHS are kept after a failure for inspection; SECRET_PATHS (keys, scratch) are always removed.
WORK_PATHS=() SECRET_PATHS=()

cleanup() {
    local rc=$?
    set +e
    if [[ -n $RUN_DIR && $RUN_FINALIZED == false ]]; then finalize_run failure; fi
    for path in "${SECRET_PATHS[@]}"; do rm -rf "$path"; done
    if ((rc == 0)) && [[ $KEEP_WORK != true ]]; then
        for path in "${WORK_PATHS[@]}"; do rm -rf "$path"; done
    elif ((${#WORK_PATHS[@]})); then
        log "workspaces kept for inspection: ${WORK_PATHS[*]}"
    fi
    exec 1>&3 2>&4
    return "$rc"
}
trap cleanup EXIT

deviate() {
    log "LOCAL DEVIATION: $*"
    [[ -z $RUN_DIR ]] || printf '%s\n' "$*" >> "$RUN_DIR/deviations.txt"
}

record_step() { # job name kind status seconds
    [[ -n $RUN_DIR ]] || return 0
    jq -nc --arg job "$1" --arg name "$2" --arg kind "$3" --arg status "$4" --argjson seconds "$5" \
        '{job:$job, name:$name, kind:$kind, status:$status, seconds:$seconds}' >> "$RUN_DIR/steps.jsonl"
}

write_run_json() { # status conclusion
    local deviations='[]' steps='[]'
    [[ -f $RUN_DIR/deviations.txt ]] && deviations=$(jq -Rsc 'split("\n") | map(select(length > 0))' "$RUN_DIR/deviations.txt")
    [[ -f $RUN_DIR/steps.jsonl ]] && steps=$(jq -sc . "$RUN_DIR/steps.jsonl")
    jq -n --argjson id "$RUN_ID" --arg workflow "$RUN_WORKFLOW" --arg event "$RUN_EVENT" \
        --arg branch "$RUN_BRANCH" --arg sha "$RUN_SHA" --arg ref "$RUN_REF" --arg repo "$SLUG" \
        --arg status "$1" --arg conclusion "$2" --arg started "$RUN_STARTED" \
        --arg finished "$(date -u +%Y-%m-%dT%H:%M:%SZ)" --arg tree "${RUN_TREE:-}" \
        --arg java "$(java -version 2>&1 | head -1)" --arg git "$("$REAL_GIT" --version)" \
        --argjson deviations "$deviations" --argjson steps "$steps" '{
            id:$id, workflow:$workflow, event:$event, branch:$branch, sha:$sha, ref:$ref,
            repository:$repo, status:$status, conclusion:$conclusion, startedAt:$started,
            finishedAt:(if $status == "completed" then $finished else null end), tree:$tree,
            localOnly:true, tools:{java:$java, git:$git, androidBuildTools:"37.0.0"},
            deviations:$deviations, steps:$steps}' > "$RUN_DIR/run.json.tmp"
    mv -f "$RUN_DIR/run.json.tmp" "$RUN_DIR/run.json"
}

begin_run() { # workflow event branch sha ref
    if [[ -n $RUN_DIR && $RUN_FINALIZED == false ]]; then die "previous run $RUN_ID is still open"; fi
    RUN_WORKFLOW=$1 RUN_EVENT=$2 RUN_BRANCH=$3 RUN_SHA=$4 RUN_REF=$5 RUN_TREE=
    RUN_STARTED=$(date -u +%Y-%m-%dT%H:%M:%SZ)
    mkdir -p "$STATE/runs" "$STATE/locks"
    while :; do
        RUN_ID=$(date +%s%3N)
        mkdir "$STATE/runs/$RUN_ID" 2>/dev/null && break
        sleep 0.01
    done
    RUN_DIR=$STATE/runs/$RUN_ID RUN_FINALIZED=false
    mkdir -p "$RUN_DIR/artifacts" "$RUN_DIR/jobs"
    exec 1> >(tee -a "$RUN_DIR/log.txt" >&3) 2>&1
    # concurrency: group <workflow>-<ref>, cancel-in-progress: false -> queue behind earlier runs.
    exec 9> "$STATE/locks/${RUN_WORKFLOW%.yml}-${RUN_REF//\//_}.lock"
    flock 9
    SHIM_DIR=$RUN_DIR/shims
    write_shims "$SHIM_DIR"
    write_run_json in_progress ""
    log "run $RUN_ID: $RUN_WORKFLOW ($RUN_EVENT, $RUN_REF, $RUN_SHA) -> $RUN_DIR"
}

finalize_run() { # success|failure
    write_run_json completed "$1"
    RUN_FINALIZED=true
    log "run $RUN_ID finished: $1 (record: $RUN_DIR/run.json, log: $RUN_DIR/log.txt)"
    if [[ -f $RUN_DIR/steps.jsonl ]]; then
        jq -r '"  \(.status | ascii_upcase)\t\(.seconds)s\t\(.job): \(.name) [\(.kind)]"' "$RUN_DIR/steps.jsonl" >&2
    fi
}

# ---------------------------------------------------------------------------------------------
# Local stand-ins for GitHub-hosted services
# ---------------------------------------------------------------------------------------------
write_shims() {
    local dir=$1
    mkdir -p "$dir"
    cat > "$dir/gh" <<'SHIM'
#!/usr/bin/env bash
# ci-local stand-in for the GitHub CLI: serves local run records only and refuses everything else.
set -euo pipefail
state=${CI_LOCAL_STATE:?}
all=("$@")
refuse() { printf 'ci-local gh: refused "gh %s": no remote GitHub access during local CI\n' "${all[*]}" >&2; exit 97; }
case "${1:-}/${2:-}" in
    auth/setup-git)
        echo 'ci-local gh: auth setup-git skipped; pinned libraries come from local checkouts' >&2 ;;
    run/list)
        shift 2
        repo='' workflow='' branch='' event='' commit='' status='' limit=20 json='' jqexpr=''
        while (($#)); do
            (($# >= 2)) || refuse
            case $1 in
                --repo|-R) repo=$2 ;; --workflow|-w) workflow=$2 ;; --branch|-b) branch=$2 ;;
                --event|-e) event=$2 ;; --commit|-c) commit=$2 ;; --status|-s) status=$2 ;;
                --limit|-L) limit=$2 ;; --json) json=$2 ;; --jq|-q) jqexpr=$2 ;; *) refuse ;;
            esac
            shift 2
        done
        [[ $json == databaseId && $limit =~ ^[0-9]+$ ]] || refuse
        records=$(find "$state/runs" -mindepth 2 -maxdepth 2 -name run.json -print0 2>/dev/null | xargs -0r cat)
        result=$(jq -cs --arg repo "$repo" --arg wf "$workflow" --arg br "$branch" --arg ev "$event" \
            --arg sha "$commit" --arg st "$status" --argjson limit "$limit" '
            [.[] | select(($repo == "" or .repository == $repo) and ($wf == "" or .workflow == $wf)
                and ($br == "" or .branch == $br) and ($ev == "" or .event == $ev)
                and ($sha == "" or .sha == $sha) and ($st == "" or .status == $st or .conclusion == $st))]
            | sort_by(.id) | reverse | .[:$limit] | map({databaseId: .id})' <<< "$records")
        if [[ -n $jqexpr ]]; then jq -r "$jqexpr" <<< "$result"; else printf '%s\n' "$result"; fi ;;
    run/download)
        shift 2
        id=${1:-}; shift || true
        name='' dir=. repo=''
        while (($#)); do
            (($# >= 2)) || refuse
            case $1 in --repo|-R) repo=$2 ;; --name|-n) name=$2 ;; --dir|-D) dir=$2 ;; *) refuse ;; esac
            shift 2
        done
        [[ $id =~ ^[0-9]+$ && -n $name ]] || refuse
        run=$state/runs/$id
        [[ -f $run/run.json ]] || { echo "ci-local gh: no local run $id" >&2; exit 1; }
        jq -e --arg repo "$repo" '$repo == "" or .repository == $repo' "$run/run.json" >/dev/null || {
            echo "ci-local gh: run $id does not belong to $repo" >&2; exit 1; }
        [[ -d $run/artifacts/$name ]] || { echo "ci-local gh: no artifact $name in local run $id" >&2; exit 1; }
        mkdir -p "$dir"
        cp -a "$run/artifacts/$name/." "$dir/"
        chmod -R u+w "$dir" ;;
    api/*)
        shift
        (($# == 1)) || refuse
        [[ $1 =~ ^repos/[^/]+/[^/]+/commits/([0-9a-f]{40})/pulls$ ]] || refuse
        sha=${BASH_REMATCH[1]}
        if [[ -f ${CI_LOCAL_PULLS:-} ]]; then
            jq --arg sha "$sha" '[.[] | select(.merge_commit_sha == $sha or .head.sha == $sha)]' "$CI_LOCAL_PULLS"
        else
            echo '[]'
        fi ;;
    *) refuse ;;
esac
SHIM
    cat > "$dir/sdkmanager" <<'SHIM'
#!/usr/bin/env bash
# ci-local stand-in for sdkmanager: verifies that packages exist and never installs anything.
set -euo pipefail
: "${ANDROID_HOME:?}"
missing=0
for spec in "$@"; do
    [[ $spec != -* ]] || { echo "ci-local sdkmanager: option $spec is not supported" >&2; exit 97; }
    if [[ -e $ANDROID_HOME/${spec//;//} ]]; then
        echo "ci-local sdkmanager: $spec present"
    else
        echo "ci-local sdkmanager: $spec missing in $ANDROID_HOME. Install it yourself; local CI never installs packages." >&2
        missing=1
    fi
done
exit "$missing"
SHIM
    cat > "$dir/git" <<'SHIM'
#!/usr/bin/env bash
# ci-local guard: forwards to git but refuses commands that write to remotes.
real=${CI_LOCAL_REAL_GIT:?}
i=1
while ((i <= $#)); do
    case ${!i} in
        -C|-c|--git-dir|--work-tree|--namespace|--exec-path|--config-env) i=$((i + 2)) ;;
        -*) i=$((i + 1)) ;;
        *) break ;;
    esac
done
case ${!i:-} in
    push|send-pack|request-pull)
        echo "ci-local git: refused 'git $*': no remote writes during local CI" >&2
        exit 97 ;;
esac
exec "$real" "$@"
SHIM
    chmod 755 "$dir/gh" "$dir/sdkmanager" "$dir/git"
}

yaml_python() {
    local candidate
    for candidate in python3 python /usr/bin/python3; do
        if command -v "$candidate" >/dev/null && "$candidate" -c 'import yaml' 2>/dev/null; then
            "$candidate" "$@"
            return
        fi
    done
    die "no Python interpreter with PyYAML found (needed to read workflows; check.sh uses the same)"
}

detect_java21() {
    if [[ -n ${JAVA_HOME_21_X64:-} ]]; then printf '%s\n' "$JAVA_HOME_21_X64"; return; fi
    local props home spec
    props=$(java -XshowSettings:properties -version 2>&1) || die "java not found; set JAVA_HOME_21_X64"
    home=$(sed -nE 's/^ +java\.home = //p' <<< "$props")
    spec=$(sed -nE 's/^ +java\.specification\.version = //p' <<< "$props")
    [[ $spec == 21 ]] || die "java on PATH is $spec; set JAVA_HOME_21_X64 to a JDK 21 (AGENTS.md)"
    printf '%s\n' "$home"
}

# context_file FILE key value [key value ...] -> JSON map used to evaluate ${{ expressions }}
context_file() {
    local file=$1
    shift
    jq -n '$ARGS.positional as $p | reduce range(0; $p | length; 2) as $i ({}; .[$p[$i]] = $p[$i + 1])' \
        --args "$@" > "$file"
}

resolve_commit() {
    "$REAL_GIT" -C "${2:-$ROOT}" rev-parse --verify --quiet "$1^{commit}" || die "unknown commit $1"
}

WS=''
new_workspace() { # name -> sets WS (not a subshell, so cleanup sees the path)
    local parent=${CI_LOCAL_WORK:-$STATE/work}
    mkdir -p "$parent"
    WS=$(mktemp -d "$parent/$1.XXXXXX")
    WORK_PATHS+=("$WS")
    rmdir "$WS"
}

wsgit() { local ws=$1; shift; "$REAL_GIT" -C "$ws" -c core.hooksPath=/dev/null -c commit.gpgsign=false "$@"; }

# actions/checkout with fetch-depth 0 and persist-credentials false, emulated by a clean clone.
prepare_workspace() { # source_repo dest sha
    local src=$1 ws=$2 sha=$3 ref
    "$REAL_GIT" clone --quiet --no-checkout --shared "$src" "$ws"
    wsgit "$ws" checkout --quiet --detach "$sha"
    while IFS= read -r ref; do
        wsgit "$ws" update-ref --no-deref -d "$ref"
    done < <(wsgit "$ws" for-each-ref --format='%(refname)' refs/heads refs/remotes)
    wsgit "$ws" remote set-url --push origin "file:///dev/null/ci-local-push-disabled"
    [[ -z $(wsgit "$ws" status --porcelain) ]] || die "workspace $ws is not clean"
    [[ $(wsgit "$ws" rev-parse HEAD) == "$sha" ]] || die "workspace HEAD is not $sha"
}

set_refs() { # ws ref sha [ref sha ...]
    local ws=$1
    shift
    while (($#)); do wsgit "$ws" update-ref "$1" "$2"; shift 2; done
}

# Pinned private libraries: copy the pinned revisions from this checkout's third_party clones so
# the private repositories are not fetched again. setup-libraries.sh still verifies them.
seed_workspace() {
    local ws=$1 name revision jar
    while read -r name revision; do
        local src=$ROOT/third_party/$name dest=$ws/third_party/$name
        if [[ -d $src/.git ]] && "$REAL_GIT" -C "$src" cat-file -e "$revision^{commit}" 2>/dev/null; then
            mkdir -p "$ws/third_party"
            "$REAL_GIT" clone --quiet --no-checkout --shared "$src" "$dest"
            "$REAL_GIT" -C "$dest" -c advice.detachedHead=false checkout --quiet --detach "$revision"
        else
            deviate "third_party/$name@$revision not available locally; setup-libraries.sh will clone it from GitHub"
        fi
    done < <(sed -nE 's/^checkout ([A-Za-z0-9._-]+) ([0-9a-f]{40})$/\1 \2/p' "$ws/scripts/setup-libraries.sh")
    for jar in "$ROOT"/build/tools/bundletool-all-*.jar; do
        [[ -f $jar ]] || continue
        mkdir -p "$ws/build/tools"
        cp "$jar" "$ws/build/tools/"
    done
}

ensure_actionlint() {
    if command -v actionlint >/dev/null; then command -v actionlint; return; fi
    local dir=$ROOT/build/tools/actionlint-$ACTIONLINT_VERSION archive
    if [[ ! -x $dir/actionlint ]]; then
        mkdir -p "$dir"
        archive=$dir/actionlint.tar.gz
        if ! curl --fail --location --silent --show-error --output "$archive" \
            "https://github.com/rhysd/actionlint/releases/download/v$ACTIONLINT_VERSION/actionlint_${ACTIONLINT_VERSION}_linux_amd64.tar.gz"; then
            rm -f "$archive"
            return 1
        fi
        echo "$ACTIONLINT_SHA256  $archive" | sha256sum -c - >&2 || { rm -f "$archive"; return 1; }
        tar -xzf "$archive" -C "$dir" actionlint
        rm -f "$archive"
    fi
    printf '%s\n' "$dir/actionlint"
}

ACTIONLINT_PATH=
add_actionlint_to_path() {
    local bin
    if bin=$(ensure_actionlint); then
        ACTIONLINT_PATH=$(dirname "$bin"):
        deviate "actionlint $("$bin" -version | head -1) is on PATH, so check.sh lints workflows (ubuntu-24.04 runners do not ship actionlint)"
    else
        log "actionlint unavailable; check.sh skips it exactly as on a GitHub runner"
    fi
}

ANDROID_SERIAL_LOCAL=
require_disposable_avd() {
    [[ -n $AVD_NAME ]] || die "pass --avd NAME (or CI_LOCAL_AVD) naming the disposable AVD that may be wiped by instrumentation"
    [[ $AVD_NAME =~ ^[A-Za-z0-9._-]+$ ]] || die "invalid AVD name $AVD_NAME"
    local serial=${ANDROID_SERIAL:-} adb=$ANDROID_HOME/platform-tools/adb running
    [[ -n $serial ]] || die "set ANDROID_SERIAL to the emulator running AVD $AVD_NAME"
    [[ $serial =~ ^emulator-[0-9]+$ ]] || die "refusing ANDROID_SERIAL=$serial: only emulator serials are allowed"
    [[ $("$adb" -s "$serial" get-state 2>/dev/null) == device ]] || die "$serial is not an attached device"
    running=$("$adb" -s "$serial" emu avd name 2>/dev/null | head -1 | tr -d '\r')
    [[ $running == "$AVD_NAME" ]] || die "refusing $serial: it runs AVD '$running', not the named disposable AVD '$AVD_NAME'"
    [[ $("$adb" -s "$serial" shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || die "$serial is not an emulator"
    [[ $("$adb" -s "$serial" shell getprop sys.boot_completed | tr -d '\r') == 1 ]] || die "$serial has not finished booting"
    ANDROID_SERIAL_LOCAL=$serial
}

local_emulator_gate() {
    require_disposable_avd
    deviate "emulator boot replaced: using running disposable AVD '$AVD_NAME' on $ANDROID_SERIAL_LOCAL instead of creating folio-ci (android-35 google_apis x86_64)"
}

step_override() { # workflow job step-name -> local function or empty
    case "$1|$2|$3" in
        "candidate.yml|validate|Boot disposable Android emulator") echo local_emulator_gate ;;
    esac
}

# actions/upload-artifact: follows symlinks, skips hidden files (v4 default), immutable per run.
local_upload() { # name path if-no-files-found workspace
    local name=$1 path=$2 policy=$3 ws=$4 src dest
    [[ $name =~ ^[A-Za-z0-9._-]+$ ]] || die "artifact name $name is not supported locally"
    src=$ws/${path%/}
    dest=$RUN_DIR/artifacts/$name
    [[ ! -e $dest ]] || die "artifact $name already exists in run $RUN_ID"
    if [[ ! -e $src ]] || [[ -z $(cd "$src" 2>/dev/null && find -L . -type f -not -path '*/.*' -print -quit) ]]; then
        [[ $policy == error ]] && die "upload-artifact $name: no files found at $path"
        log "upload-artifact $name: no files found at $path"
        return 0
    fi
    mkdir -p "$dest"
    if [[ -d $src ]]; then
        (cd "$src" && find -L . -type f -not -path '*/.*' -print0 | xargs -0 cp -L --parents -t "$dest")
    else
        cp -L "$src" "$dest/"
    fi
    find "$dest" -type f -exec chmod a-w {} +
    log "uploaded artifact $name -> $dest"
}

# run_job WORKFLOW JOB WORKSPACE CONTEXT_FILE [extra KEY=VALUE environment ...]
run_job() {
    local workflow=$1 job=$2 ws=$3 ctx=$4
    shift 4
    local -a extra_env=("$@")
    local spec
    spec=$(yaml_python - "$ws/.github/workflows/$workflow" "$job" "$ctx" <<'PYTHON'
import json
import re
import sys

import yaml

workflow, job, context_path = sys.argv[1:4]
context = json.load(open(context_path))
data = yaml.load(open(workflow).read(), Loader=yaml.BaseLoader)
spec = data["jobs"][job]
expression = re.compile(r"\$\{\{\s*(.*?)\s*\}\}")


def evaluate(text):
    def substitute(match):
        key = match.group(1)
        if key not in context:
            raise SystemExit(f"ci-local: no local value for ${{{{ {key} }}}} in {workflow}:{job}")
        return context[key]
    return expression.sub(substitute, text)


unsupported_job = set(spec) - {"if", "needs", "runs-on", "permissions", "timeout-minutes", "environment", "steps", "env"}
if unsupported_job:
    raise SystemExit(f"ci-local: unsupported job keys {sorted(unsupported_job)} in {workflow}:{job}")
steps = []
for index, step in enumerate(spec.get("steps", []), 1):
    unsupported = set(step) - {"name", "uses", "run", "env", "with"}
    if unsupported:
        raise SystemExit(f"ci-local: unsupported step keys {sorted(unsupported)} in {workflow}:{job} step {index}")
    run = step.get("run", "")
    if "${{" in run:
        raise SystemExit(f"ci-local: expressions inside run blocks are not evaluated ({workflow}:{job} step {index})")
    name = step.get("name") or step.get("uses") or run.strip().splitlines()[0]
    steps.append({"name": name, "uses": step.get("uses", ""), "run": run,
                  "env": {k: evaluate(v) for k, v in (step.get("env") or {}).items()},
                  "with": {k: evaluate(v) for k, v in (step.get("with") or {}).items()}})
needs = spec.get("needs", "")
print(json.dumps({"if": spec.get("if", ""), "needs": needs if isinstance(needs, str) else ",".join(needs),
                  "runs_on": spec.get("runs-on", ""), "timeout": int(spec.get("timeout-minutes", "360")),
                  "environment": spec.get("environment", ""),
                  "env": {k: evaluate(v) for k, v in (spec.get("env") or {}).items()}, "steps": steps}))
PYTHON
    ) || die "could not read $workflow:$job"

    local gate environment timeout deadline job_dir count i
    gate=$(jq -r .if <<< "$spec")
    environment=$(jq -r .environment <<< "$spec")
    timeout=$(jq -r .timeout <<< "$spec")
    deviate "$workflow/$job: gate '$gate' bypassed locally (Actions stays disabled; CI_ENABLED is not read or changed)"
    [[ -z $environment ]] || deviate "$workflow/$job: environment '$environment' protection rules and secrets are not available locally"
    log "job $workflow/$job on $(jq -r .runs_on <<< "$spec") (local), timeout ${timeout}m, needs '$(jq -r .needs <<< "$spec")'"
    deadline=$((SECONDS + timeout * 60))
    job_dir=$RUN_DIR/jobs/${workflow%.yml}-$job
    mkdir -p "$job_dir/runner-temp"

    local -A job_env=()
    local path_prefix="" key value line
    while IFS=$'\t' read -r key value; do
        job_env[$key]=$(base64 -d <<< "$value")
    done < <(jq -r '.env | to_entries[] | "\(.key)\t\(.value | @base64)"' <<< "$spec")

    local java21
    java21=$(detect_java21)
    local -a base_env=(
        CI=true GITHUB_ACTIONS=true RUNNER_OS=Linux RUNNER_ARCH=X64
        "GITHUB_REPOSITORY=$SLUG" "GITHUB_WORKFLOW=${workflow%.yml}" "GITHUB_JOB=$job"
        "GITHUB_RUN_ID=$RUN_ID" GITHUB_RUN_ATTEMPT=1 "GITHUB_EVENT_NAME=$RUN_EVENT"
        "GITHUB_SHA=$(wsgit "$ws" rev-parse HEAD)" "GITHUB_REF=$RUN_REF" "GITHUB_REF_NAME=${RUN_REF#refs/*/}"
        "GITHUB_WORKSPACE=$ws" "RUNNER_TEMP=$job_dir/runner-temp" "JAVA_HOME_21_X64=$java21"
        "CI_LOCAL_STATE=$STATE" "CI_LOCAL_REAL_GIT=$REAL_GIT"
    )
    [[ $RUN_EVENT != pull_request ]] || base_env+=(GITHUB_HEAD_REF=candidate "GITHUB_BASE_REF=main")

    count=$(jq '.steps | length' <<< "$spec")
    for ((i = 0; i < count; i++)); do
        local step name uses override started rc=0 kind
        step=$(jq -c ".steps[$i]" <<< "$spec")
        name=$(jq -r .name <<< "$step")
        uses=$(jq -r .uses <<< "$step")
        started=$SECONDS
        log "---- $workflow/$job step $((i + 1))/$count: $name"
        if [[ -n $uses ]]; then
            kind=action
            case $uses in
                actions/checkout@*)
                    log "actions/checkout: clean clone at $(wsgit "$ws" rev-parse HEAD) (tree $(wsgit "$ws" rev-parse 'HEAD^{tree}'))" ;;
                actions/upload-artifact@*)
                    local_upload "$(jq -r '.with.name' <<< "$step")" "$(jq -r '.with.path' <<< "$step")" \
                        "$(jq -r '.with["if-no-files-found"] // "warn"' <<< "$step")" "$ws" ;;
                *) record_step "$job" "$name" action failure 0; die "no local equivalent for $uses" ;;
            esac
        elif override=$(step_override "$workflow" "$job" "$name") && [[ -n $override ]]; then
            kind=local-replacement
            "$override"
        else
            kind=run
            local script=$job_dir/step-$((i + 1)).sh remaining
            local -a envs=()
            jq -r .run <<< "$step" > "$script"
            for key in "${!job_env[@]}"; do envs+=("$key=${job_env[$key]}"); done
            while IFS=$'\t' read -r key value; do
                value=$(base64 -d <<< "$value")
                if [[ $key == ANDROID_SERIAL && -n $ANDROID_SERIAL_LOCAL && $value != "$ANDROID_SERIAL_LOCAL" ]]; then
                    deviate "ANDROID_SERIAL $value replaced by verified disposable emulator $ANDROID_SERIAL_LOCAL"
                    value=$ANDROID_SERIAL_LOCAL
                fi
                envs+=("$key=$value")
            done < <(jq -r '.env | to_entries[] | "\(.key)\t\(.value | @base64)"' <<< "$step")
            : > "$job_dir/github_env"
            : > "$job_dir/github_path"
            remaining=$((deadline - SECONDS))
            ((remaining > 0)) || { record_step "$job" "$name" run timeout 0; die "job exceeded timeout-minutes $timeout"; }
            set +e
            (cd "$ws" && env "${base_env[@]}" "${extra_env[@]}" "${envs[@]}" \
                "GITHUB_ENV=$job_dir/github_env" "GITHUB_PATH=$job_dir/github_path" \
                "PATH=$path_prefix$SHIM_DIR:$ACTIONLINT_PATH$ANDROID_HOME/platform-tools:$PATH" \
                timeout -k 30 "$remaining" bash --noprofile --norc -eo pipefail "$script")
            rc=$?
            set -e
            while IFS= read -r line; do
                [[ -n $line ]] || continue
                [[ $line != *'<<'* ]] || die "multi-line GITHUB_ENV values are not supported locally"
                job_env[${line%%=*}]=${line#*=}
            done < "$job_dir/github_env"
            while IFS= read -r line; do
                [[ -z $line ]] || path_prefix="$line:$path_prefix"
            done < "$job_dir/github_path"
        fi
        if ((rc != 0)); then
            record_step "$job" "$name" "$kind" failure $((SECONDS - started))
            die "$workflow/$job step '$name' failed with exit $rc"
        fi
        record_step "$job" "$name" "$kind" success $((SECONDS - started))
    done
    rm -rf "$job_dir/runner-temp"
}

DK_DIR='' DK_ALIAS=folio-disposable-local-ci DK_FINGERPRINT=''
make_disposable_key() {
    DK_DIR=$(mktemp -d "${TMPDIR:-/tmp}/folio-disposable-key.XXXXXX")
    SECRET_PATHS+=("$DK_DIR")
    chmod 700 "$DK_DIR"
    (
        umask 077
        openssl rand -hex 24 > "$DK_DIR/password"
        keytool -genkeypair -storetype PKCS12 -alias "$DK_ALIAS" \
            -dname 'CN=Folio DISPOSABLE local CI key - not for distribution' \
            -keyalg RSA -keysize 3072 -validity 2 -keystore "$DK_DIR/key.p12" \
            -storepass:file "$DK_DIR/password" >/dev/null 2>&1
    )
    DK_FINGERPRINT=$(keytool -exportcert -alias "$DK_ALIAS" -keystore "$DK_DIR/key.p12" \
        -storepass:file "$DK_DIR/password" | sha256sum | cut -d' ' -f1)
    deviate "signing uses a disposable key generated for run ${RUN_ID:-n/a} (certificate SHA-256 $DK_FINGERPRINT), deleted on exit; never the production upload key or the persistent review key"
}

sign_context() { # ctx-file sha ref
    context_file "$1" github.sha "$2" github.ref "$3" \
        github.token "$GITHUB_TOKEN_PLACEHOLDER" \
        secrets.FOLIO_UPLOAD_KEYSTORE_B64 "$(base64 -w0 "$DK_DIR/key.p12")" \
        secrets.FOLIO_STORE_PASSWORD "$(cat "$DK_DIR/password")" \
        secrets.FOLIO_KEY_PASSWORD "$(cat "$DK_DIR/password")" \
        secrets.FOLIO_KEY_ALIAS "$DK_ALIAS" \
        vars.FOLIO_UPLOAD_CERT_SHA256 "$DK_FINGERPRINT"
}

simulate_pr_merge() { # ws main candidate -> merge sha
    local ws=$1 main=$2 candidate=$3
    wsgit "$ws" checkout --quiet --detach "$main"
    GIT_AUTHOR_NAME=ci-local GIT_AUTHOR_EMAIL=ci-local@localhost \
        GIT_COMMITTER_NAME=ci-local GIT_COMMITTER_EMAIL=ci-local@localhost \
        wsgit "$ws" merge --quiet --no-ff --no-edit \
        -m "Merge pull request #0 from $SLUG/candidate" -m "Local simulation of the promotion merge ref" \
        "$candidate" >&2 || die "candidate $candidate does not merge cleanly into $main; GitHub would not create a merge ref"
    [[ $(wsgit "$ws" rev-parse HEAD) != "$main" ]] || die "candidate adds nothing to $main"
    wsgit "$ws" rev-parse HEAD
}

version_at() { # sha -> versionName in app/build.gradle.kts
    "$REAL_GIT" -C "$ROOT" show "$1:app/build.gradle.kts" | sed -nE 's/^ +versionName = "([^"]+)".*/\1/p'
}

require_dry_run() {
    [[ $DRY_RUN == true ]] || die "$PHASE publishes on GitHub; only '$PHASE --dry-run' exists locally. Publication needs separate explicit authorization."
}

warn_dirty_root() {
    if [[ -n $("$REAL_GIT" -C "$ROOT" status --porcelain --untracked-files=no) ]]; then
        log "note: uncommitted changes in $ROOT are not part of the validated commit"
    fi
}

# ---------------------------------------------------------------------------------------------
# Release assets
# ---------------------------------------------------------------------------------------------
is_png() { [[ -f $1 && $(head -c 8 "$1" | od -An -tx1 | tr -d ' \n') == 89504e470d0a1a0a ]]; }

check_tag() { # tag version
    [[ $1 =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "tag $1 does not match ^v[0-9]+.[0-9]+.[0-9]+$ (release.yml)"
    [[ $1 == "v$2" ]] || die "tag $1 does not match versionName $2"
}

checksums_cover_exactly() { # dir expected-file...
    local dir=$1 listed present
    shift
    listed=$(cut -c67- "$dir/SHA256SUMS" | LC_ALL=C sort)
    present=$(cd "$dir" && find . -mindepth 1 -maxdepth 1 ! -name SHA256SUMS -printf '%f\n' | LC_ALL=C sort)
    [[ $listed == "$present" ]] || die "$dir: SHA256SUMS does not list exactly the files present"
    [[ $listed == "$(printf '%s\n' "$@" | LC_ALL=C sort)" ]] || die "$dir: unexpected file set: $(tr '\n' ' ' <<< "$present")"
}

verify_release_assets() { # dir cert tag
    local dir=$1 cert=$2 tag=$3 clean version code apk aab image name source extras=()
    [[ $cert =~ ^[0-9a-f]{64}$ ]] || die "certificate must be 64 lowercase hex characters"
    [[ -f $dir/dist/manifest.json ]] || die "$dir/dist/manifest.json is missing"
    version=$(jq -er .versionName "$dir/dist/manifest.json")
    code=$(jq -er .versionCode "$dir/dist/manifest.json")
    check_tag "$tag" "$version"
    [[ $(jq -er .tag "$dir/dist/manifest.json") == "$tag" ]] || die "manifest tag differs from $tag"
    [[ $(jq -er .certificateSha256 "$dir/dist/manifest.json") == "$cert" ]] || die "manifest certificate differs from the expected certificate"
    apk=Folio.apk aab=folio-$version.aab image=release-$tag.png source=Folio-$version-source.tar.gz
    clean=$(mktemp -d "${TMPDIR:-/tmp}/folio-assets-check.XXXXXX")
    SECRET_PATHS+=("$clean")
    mkdir "$clean/dist" "$clean/play"
    cp -a "$dir/dist/." "$clean/dist/"
    cp -a "$dir/play/." "$clean/play/"
    (cd "$clean/dist" && sha256sum --strict -c SHA256SUMS) || die "dist/SHA256SUMS does not verify from a clean directory"
    (cd "$clean/play" && sha256sum --strict -c SHA256SUMS) || die "play/SHA256SUMS does not verify from a clean directory"
    [[ ! -e $clean/dist/folio-release.pem ]] || extras+=(folio-release.pem)
    [[ ! -e $clean/dist/$source ]] || extras+=("$source")
    checksums_cover_exactly "$clean/dist" "$apk" RELEASE_NOTES.md "$image" manifest.json "${extras[@]}"
    checksums_cover_exactly "$clean/play" "$aab"
    if [[ -e $clean/dist/folio-release.pem ]]; then
        [[ $(openssl x509 -in "$clean/dist/folio-release.pem" -outform DER | sha256sum | cut -d' ' -f1) == "$cert" ]] \
            || die "folio-release.pem is not the certificate $cert"
    fi
    if [[ -e $clean/dist/$source ]]; then
        tar -tzf "$clean/dist/$source" | grep -qx "folio-$version/app/build.gradle.kts" \
            || die "$source is not a complete folio-$version source archive"
    fi
    for name in "$apk" RELEASE_NOTES.md "$image" "${extras[@]}"; do
        jq -e --arg name "$name" --arg sha "$(sha256sum "$clean/dist/$name" | cut -d' ' -f1)" \
            --argjson bytes "$(stat -c %s "$clean/dist/$name")" \
            '.files[$name] | .sha256 == $sha and .bytes == $bytes' "$clean/dist/manifest.json" >/dev/null \
            || die "manifest.json does not describe dist/$name"
    done
    jq -e --arg name "play/$aab" --arg sha "$(sha256sum "$clean/play/$aab" | cut -d' ' -f1)" \
        --argjson bytes "$(stat -c %s "$clean/play/$aab")" \
        '.separate[$name] | .sha256 == $sha and .bytes == $bytes' "$clean/dist/manifest.json" >/dev/null \
        || die "manifest.json does not describe play/$aab"
    jq -e '.files | has("SHA256SUMS") or has("manifest.json") | not' "$clean/dist/manifest.json" >/dev/null \
        || die "manifest.json must not reference itself or SHA256SUMS"
    is_png "$clean/dist/$image" || die "$image is not a PNG"
    [[ -s $clean/dist/RELEASE_NOTES.md ]] || die "RELEASE_NOTES.md is empty"
    (cd "$ROOT" && scripts/verify-apk.sh "$clean/dist/$apk" "$version" "$code" "$cert" \
        "$(jq -er --arg n "$apk" '.files[$n].sha256' "$clean/dist/manifest.json")" false) || die "verify-apk.sh rejected $apk"
    (cd "$ROOT" && scripts/verify-aab.sh "$clean/play/$aab" "$version" "$code" "$cert" \
        "$(jq -er --arg n "play/$aab" '.separate[$n].sha256' "$clean/dist/manifest.json")") || die "verify-aab.sh rejected $aab"
    log "release assets verified from a clean directory: $dir"
}

platform_facts() { # apk signed-manifest -> JSON facts read from the APK and the source commit
    local apk=$1 manifest=$2 badging commit
    badging=$("$ANDROID_HOME/build-tools/37.0.0/aapt2" dump badging "$apk")
    commit=$(jq -er .commit "$manifest")
    jq -n --arg min "$(sed -nE "s/^(min)?[sS]dkVersion:'([0-9]+)'.*/\\2/p" <<< "$badging" | head -1)" \
        --arg target "$(sed -nE "s/^targetSdkVersion:'([0-9]+)'.*/\\1/p" <<< "$badging")" \
        --arg time "$("$REAL_GIT" -C "$ROOT" show -s --format=%cI "$commit" 2>/dev/null || echo unknown)" \
        --arg repo "https://github.com/$SLUG" --arg commit "$commit" \
        --argjson abis "$(jq -c '.artifacts["Folio.apk"].abis // []' "$manifest")" \
        --argjson libs "$({ "$REAL_GIT" -C "$ROOT" show "$commit:scripts/setup-libraries.sh" 2>/dev/null || true; } \
            | sed -nE 's/^checkout ([a-z-]+) ([0-9a-f]{40})$/\1 \2/p' \
            | jq -Rn --arg owner "${SLUG%%/*}" '[inputs | split(" ") | {name:.[0], revision:.[1],
                url:("https://github.com/" + $owner + "/" + .[0])}]')" \
        '{minSdk:($min | tonumber), targetSdk:($target | tonumber), abis:$abis, buildType:"release",
          sourceCommitTime:$time, sourceUrl:($repo + "/tree/" + $commit), libraries:$libs,
          verification:["scripts/verify-apk.sh", "scripts/verify-aab.sh", "SHA256SUMS from a clean directory"]}'
}

build_release_assets() { # signed cert tag notes image out label [pem] [source]
    local signed=$1 cert=$2 tag=$3 notes=$4 image=$5 out=$6 label=$7 pem=${8:-} source=${9:-}
    local version code apk_sha bundle_sha stage badging commit pins
    [[ $cert =~ ^[0-9a-f]{64}$ ]] || die "certificate must be 64 lowercase hex characters"
    local file
    for file in Folio.apk Folio.aab SHA256SUMS manifest.json; do
        [[ -f $signed/$file ]] || die "signed release is missing $file"
    done
    [[ ! -e $out ]] || die "refusing to overwrite $out"
    [[ -s $notes ]] || die "release notes $notes are missing or empty"
    is_png "$image" || die "release image $image is not a PNG"
    version=$(jq -er .versionName "$signed/manifest.json")
    code=$(jq -er .versionCode "$signed/manifest.json")
    check_tag "$tag" "$version"
    (cd "$signed" && sha256sum --strict -c SHA256SUMS) || die "signed SHA256SUMS does not verify"
    apk_sha=$(jq -er '.artifacts["Folio.apk"].sha256' "$signed/manifest.json")
    bundle_sha=$(jq -er '.artifacts["Folio.aab"].sha256' "$signed/manifest.json")
    grep -qx "$apk_sha  Folio.apk" "$signed/SHA256SUMS" || die "signed manifest APK digest differs from SHA256SUMS"
    grep -qx "$bundle_sha  Folio.aab" "$signed/SHA256SUMS" || die "signed manifest AAB digest differs from SHA256SUMS"
    (cd "$ROOT" && scripts/verify-artifacts.sh "$signed" "$version" "$code" "$cert" "$cert" "$apk_sha" "$bundle_sha") \
        || die "verify-artifacts.sh rejected the signed release"
    mkdir -p "$(dirname "$out")"
    stage=$(mktemp -d "$(dirname "$out")/.assets.XXXXXX")
    SECRET_PATHS+=("$stage")
    mkdir "$stage/dist" "$stage/play"
    local apk=Folio.apk aab=folio-$version.aab img=release-$tag.png src=Folio-$version-source.tar.gz extra='{}'
    cp "$signed/Folio.apk" "$stage/dist/$apk"
    cp "$signed/Folio.aab" "$stage/play/$aab"
    cp "$notes" "$stage/dist/RELEASE_NOTES.md"
    cp "$image" "$stage/dist/$img"
    [[ -z $pem ]] || cp "$pem" "$stage/dist/folio-release.pem"
    [[ -z $source ]] || cp "$source" "$stage/dist/$src"
    describe() { jq -n --arg sha "$(sha256sum "$1" | cut -d' ' -f1)" --argjson bytes "$(stat -c %s "$1")" --arg role "$2" \
        '{sha256:$sha, bytes:$bytes, role:$role}'; }
    jq -n --arg tag "$tag" --arg label "${label:-$(jq -r .signing "$signed/manifest.json")}" --arg cert "$cert" \
        --slurpfile signed "$signed/manifest.json" \
        --argjson apk "$(describe "$stage/dist/$apk" "Android package for direct installation")" \
        --argjson notes "$(describe "$stage/dist/RELEASE_NOTES.md" "Release notes")" \
        --argjson image "$(describe "$stage/dist/$img" "Release image")" \
        --argjson aab "$(describe "$stage/play/$aab" "Play upload bundle, not user-facing")" \
        --argjson extra "$({
            [[ -z $pem ]] || describe "$stage/dist/folio-release.pem" "Public production signing certificate (PEM)" \
                | jq '{"folio-release.pem": .}'
            [[ -z $source ]] || describe "$stage/dist/$src" "Complete corresponding source, Folio and pinned libraries" \
                | jq --arg n "$src" '{($n): .}'
            echo '{}'; } | jq -cs add)" \
        --argjson platform "$(platform_facts "$stage/dist/$apk" "$signed/manifest.json")" \
        --arg apkName "$apk" --arg imgName "$img" --arg aabName "play/$aab" '
        $signed[0] as $s | {
            name:"Folio", applicationId:$s.applicationId, tag:$tag, versionName:$s.versionName,
            versionCode:$s.versionCode, sourceCommit:$s.commit, sourceTree:$s.tree,
            signing:$label, certificateSha256:$cert,
            distributable:($label | test("disposable") | not),
            platform:$platform,
            files:({($apkName):$apk, "RELEASE_NOTES.md":$notes, ($imgName):$image} + $extra),
            separate:{($aabName):$aab},
            checksums:"SHA256SUMS lists every file in this directory, manifest.json included. manifest.json lists neither itself nor SHA256SUMS."
        }' > "$stage/dist/manifest.json"
    (cd "$stage/dist" && sha256sum "$apk" RELEASE_NOTES.md "$img" manifest.json \
        $([[ -z $pem ]] || echo folio-release.pem) $([[ -z $source ]] || echo "$src") > SHA256SUMS)
    (cd "$stage/play" && sha256sum "$aab" > SHA256SUMS)
    mv -T "$stage" "$out"
    verify_release_assets "$out" "$cert" "$tag"
}

# ---------------------------------------------------------------------------------------------
# Phases
# ---------------------------------------------------------------------------------------------
CANDIDATE_SHA=

phase_quality() {
    local commit main ws ctx branch
    commit=$(resolve_commit "$COMMIT")
    main=$(resolve_commit "$MAIN_REF")
    branch=$("$REAL_GIT" -C "$ROOT" symbolic-ref --quiet --short HEAD || true)
    [[ $branch == feature/* || $branch == fix/* ]] || branch=feature/ci-local
    warn_dirty_root
    begin_run quality.yml push "$branch" "$commit" "refs/heads/$branch"
    [[ $branch != feature/ci-local ]] || deviate "quality.yml triggers on feature/** and fix/** pushes; the commit is validated as refs/heads/feature/ci-local"
    new_workspace quality
    ws=$WS
    prepare_workspace "$ROOT" "$ws" "$commit"
    set_refs "$ws" "refs/heads/$branch" "$commit" "refs/remotes/origin/$branch" "$commit" \
        refs/heads/main "$main" refs/remotes/origin/main "$main"
    RUN_TREE=$(wsgit "$ws" rev-parse 'HEAD^{tree}')
    seed_workspace "$ws"
    add_actionlint_to_path
    ctx=$RUN_DIR/context.json
    context_file "$ctx" github.sha "$commit" github.ref "refs/heads/$branch" \
        github.token "$GITHUB_TOKEN_PLACEHOLDER" secrets.FOLIO_LIBRARIES_READ_TOKEN ""
    run_job quality.yml validate "$ws" "$ctx"
    finalize_run success
}

phase_candidate() {
    local commit main ws ctx
    require_disposable_avd
    commit=$(resolve_commit "$COMMIT")
    main=$(resolve_commit "$MAIN_REF")
    warn_dirty_root
    begin_run candidate.yml push candidate "$commit" refs/heads/candidate
    deviate "candidate.yml triggers on a push to candidate; refs/heads/candidate and origin/candidate point at $commit only inside the workspace"
    new_workspace candidate
    ws=$WS
    prepare_workspace "$ROOT" "$ws" "$commit"
    set_refs "$ws" refs/heads/candidate "$commit" refs/remotes/origin/candidate "$commit" \
        refs/heads/main "$main" refs/remotes/origin/main "$main"
    RUN_TREE=$(wsgit "$ws" rev-parse 'HEAD^{tree}')
    log "clean checkout verified: commit $commit tree $RUN_TREE"
    seed_workspace "$ws"
    [[ -z $(wsgit "$ws" status --porcelain) ]] || die "workspace is not clean after seeding"
    ctx=$RUN_DIR/context.json
    context_file "$ctx" github.sha "$commit" github.ref refs/heads/candidate \
        github.token "$GITHUB_TOKEN_PLACEHOLDER" secrets.FOLIO_LIBRARIES_READ_TOKEN ""
    run_job candidate.yml validate "$ws" "$ctx"
    [[ $(wsgit "$ws" rev-parse HEAD) == "$commit" ]] || die "workspace HEAD moved during the job"
    [[ -z $(wsgit "$ws" status --porcelain) ]] || die "the job left tracked or unignored changes"
    local artifact=$RUN_DIR/artifacts/candidate-$commit
    [[ $(cat "$artifact/commit") == "$commit" && $(cat "$artifact/tree") == "$RUN_TREE" ]] \
        || die "candidate artifact does not record commit $commit and tree $RUN_TREE"
    finalize_run success
    CANDIDATE_SHA=$commit
    log "candidate artifact: $artifact"
}

phase_promotion() {
    require_dry_run
    local candidate main ws merge ctx
    candidate=$(resolve_commit "${CANDIDATE:?pass --candidate SHA (a commit validated by the candidate phase)}")
    main=$(resolve_commit "$MAIN_REF")
    begin_run promotion.yml pull_request candidate "$candidate" refs/pull/0/merge
    new_workspace promotion
    ws=$WS
    prepare_workspace "$ROOT" "$ws" "$main"
    set_refs "$ws" refs/heads/candidate "$candidate" refs/remotes/origin/candidate "$candidate" \
        refs/heads/main "$main" refs/remotes/origin/main "$main"
    merge=$(simulate_pr_merge "$ws" "$main" "$candidate")
    RUN_SHA=$merge RUN_TREE=$(wsgit "$ws" rev-parse 'HEAD^{tree}')
    deviate "pull_request merge ref simulated locally: $merge merges candidate $candidate into $MAIN_REF ($main)"
    ctx=$RUN_DIR/context.json
    context_file "$ctx" github.sha "$merge" github.ref refs/pull/0/merge github.token "$GITHUB_TOKEN_PLACEHOLDER" \
        github.event.pull_request.head.sha "$candidate" github.head_ref candidate \
        github.event.pull_request.head.repo.full_name "$SLUG"
    run_job promotion.yml validate "$ws" "$ctx"
    finalize_run success
    cat >&2 <<EOF
[ci-local] DRY RUN: promotion verified locally. Nothing was pushed or merged. With explicit authorization,
[ci-local] and with Actions enabled, the real promotion would be:
WOULD RUN: git push origin $candidate:refs/heads/candidate
WOULD RUN: gh pr create --repo $SLUG --base main --head candidate --title "Promote ${candidate:0:12} to main"
WOULD RUN: gh pr merge --repo $SLUG candidate --merge --match-head-commit $candidate
EOF
}

phase_release() {
    require_dry_run
    local candidate main ws ws_sign tag_commit tag ctx notes image pulls signed
    candidate=$(resolve_commit "${CANDIDATE:?pass --candidate SHA (a commit validated by the candidate phase)}")
    main=$(resolve_commit "$MAIN_REF")
    tag=${TAG:-v$(version_at "$candidate")}
    begin_run release.yml push "$tag" "$candidate" "refs/tags/$tag"
    new_workspace release
    ws=$WS
    prepare_workspace "$ROOT" "$ws" "$main"
    set_refs "$ws" refs/heads/candidate "$candidate" refs/remotes/origin/candidate "$candidate"
    if [[ -n $TAG_COMMIT ]]; then
        tag_commit=$(resolve_commit "$TAG_COMMIT")
        wsgit "$ws" checkout --quiet --detach "$tag_commit"
        set_refs "$ws" refs/heads/main "$main" refs/remotes/origin/main "$main"
    else
        tag_commit=$(simulate_pr_merge "$ws" "$main" "$candidate")
        set_refs "$ws" refs/heads/main "$tag_commit" refs/remotes/origin/main "$tag_commit"
        deviate "tag commit $tag_commit is a locally simulated merge of candidate into $MAIN_REF; origin/main points at it only inside the workspace"
    fi
    RUN_SHA=$tag_commit RUN_TREE=$(wsgit "$ws" rev-parse 'HEAD^{tree}')
    pulls=$RUN_DIR/pulls.json
    jq -n --arg merge "$tag_commit" --arg head "$candidate" --arg repo "$SLUG" \
        '[{number:0, merged_at:(now | todate), merge_commit_sha:$merge,
           base:{ref:"main", repo:{full_name:$repo}}, head:{ref:"candidate", sha:$head, repo:{full_name:$repo}}}]' > "$pulls"
    deviate "GitHub API lookup of the merged candidate PR answered from the explicit --candidate $candidate"
    ctx=$RUN_DIR/context.json
    context_file "$ctx" github.sha "$tag_commit" github.ref "refs/tags/$tag" github.token "$GITHUB_TOKEN_PLACEHOLDER"
    run_job release.yml validate "$ws" "$ctx" "CI_LOCAL_PULLS=$pulls"

    make_disposable_key
    deviate "release.yml/sign gate vars.RELEASE_SIGNING_ENABLED is not read; the job runs with the disposable key only"
    new_workspace release-sign
    ws_sign=$WS
    prepare_workspace "$ws" "$ws_sign" "$tag_commit"
    sign_context "$DK_DIR/context.json" "$tag_commit" "refs/tags/$tag"
    run_job release.yml sign "$ws_sign" "$DK_DIR/context.json"
    signed=$RUN_DIR/artifacts/signed-release-$tag_commit

    notes=${NOTES:-}
    if [[ -z $notes && -f $ROOT/docs/release/RELEASE_NOTES-$tag.md ]]; then notes=$ROOT/docs/release/RELEASE_NOTES-$tag.md; fi
    image=${IMAGE:-}
    if [[ -n $notes && -n $image ]]; then
        local started=$SECONDS
        build_release_assets "$signed" "$DK_FINGERPRINT" "$tag" "$notes" "$image" "$RUN_DIR/release-assets" \
            "disposable-local-ci (not for distribution)"
        record_step release-assets "folio-${tag#v} distribution layout" local success $((SECONDS - started))
    else
        record_step release-assets "distribution layout (needs --notes and --image)" local skipped 0
        log "SKIPPED release assets: pass --notes FILE and --image FILE"
    fi
    finalize_run success
    cat >&2 <<EOF
[ci-local] DRY RUN: release verified locally with a disposable key. Nothing was tagged, pushed or published.
[ci-local] With explicit authorization, Actions enabled and production signing in folio-production, the real release would be:
WOULD RUN: git tag -s $tag $tag_commit -m "Folio ${tag#v}"
WOULD RUN: git push origin refs/tags/$tag
WOULD RUN: (GitHub) release.yml validate -> sign with FOLIO_UPLOAD_KEYSTORE_B64 after folio-production approval
WOULD RUN: gh run download <release run id> --repo $SLUG --name signed-release-$tag_commit --dir build/signed-release
WOULD RUN: scripts/ci-local.sh release-assets --signed build/signed-release --cert <FOLIO_UPLOAD_CERT_SHA256> --tag $tag --notes <notes> --image <png> --out build/release-$tag
WOULD RUN: gh release create $tag --repo $SLUG --verify-tag --title "Folio ${tag#v}" --notes-file build/release-$tag/dist/RELEASE_NOTES.md build/release-$tag/dist/folio-${tag#v}.apk build/release-$tag/dist/release-$tag.png build/release-$tag/dist/manifest.json build/release-$tag/dist/SHA256SUMS
EOF
    [[ ! -d $RUN_DIR/release-assets ]] || log "local release assets: $RUN_DIR/release-assets (dist/ user-facing, play/ separate)"
}

phase_lint_workflows() {
    local bin status=0 script
    bin=$(ensure_actionlint) || die "actionlint $ACTIONLINT_VERSION could not be installed"
    "$bin" -version | head -1
    (cd "$ROOT" && "$bin" .github/workflows/*.yml) && echo "actionlint: no findings" || status=1
    (cd "$ROOT" && python scripts/check-workflows.py) || status=1
    for script in "$ROOT"/scripts/*.sh; do bash -n "$script" || status=1; done
    echo "bash -n: $(ls "$ROOT"/scripts/*.sh | wc -l) scripts parsed"
    if command -v shellcheck >/dev/null; then
        shellcheck -S warning "$ROOT"/scripts/ci-local.sh "$ROOT"/scripts/test-promotion-negatives.sh "$ROOT"/scripts/test-ci-local.sh && echo "shellcheck: no warnings" || status=1
    fi
    return "$status"
}

phase_fetch_candidate() {
    local sha=${POSITIONAL[0]:?fetch-candidate needs a candidate SHA} work
    [[ -n $DEST ]] || die "pass --dest DIR"
    [[ ! -e $DEST ]] || die "refusing to overwrite $DEST"
    work=$(mktemp -d "${TMPDIR:-/tmp}/folio-fetch.XXXXXX")
    SECRET_PATHS+=("$work")
    SHIM_DIR=$work/shims
    write_shims "$SHIM_DIR"
    (cd "$work" && env GITHUB_ACTIONS=true "GITHUB_REPOSITORY=$SLUG" "CI_LOCAL_STATE=$STATE" \
        "CI_LOCAL_REAL_GIT=$REAL_GIT" "PATH=$SHIM_DIR:$PATH" "$ROOT/scripts/fetch-candidate.sh" "$sha")
    mkdir -p "$(dirname "$DEST")"
    mv -T "$work/build/promote" "$DEST"
    log "fetched candidate-$sha -> $DEST"
}

phase_sign() {
    local commit ws ctx sha
    [[ -n $INPUTS && -n $OUT ]] || die "pass --inputs DIR and --out DIR"
    [[ ! -e $OUT ]] || die "refusing to overwrite $OUT"
    commit=$(resolve_commit "$COMMIT")
    begin_run release.yml push "${TAG:-v0.0.0}" "$commit" "refs/tags/${TAG:-v0.0.0}"
    new_workspace sign
    ws=$WS
    prepare_workspace "$ROOT" "$ws" "$commit"
    sha=$commit
    mkdir -p "$RUN_DIR/artifacts/release-inputs-$sha"
    cp -a "$INPUTS/." "$RUN_DIR/artifacts/release-inputs-$sha/"
    deviate "release-inputs-$sha provided from $INPUTS instead of release.yml/validate"
    make_disposable_key
    sign_context "$DK_DIR/context.json" "$sha" "refs/tags/${TAG:-v0.0.0}"
    run_job release.yml sign "$ws" "$DK_DIR/context.json"
    mkdir -p "$(dirname "$OUT")"
    cp -a "$RUN_DIR/artifacts/signed-release-$sha" "$OUT"
    chmod -R u+w "$OUT"
    [[ -z $CERT_OUT ]] || printf '%s\n' "$DK_FINGERPRINT" > "$CERT_OUT"
    finalize_run success
}

case $PHASE in
    quality) phase_quality ;;
    candidate) phase_candidate ;;
    promotion) phase_promotion ;;
    release) phase_release ;;
    all)
        require_dry_run
        require_disposable_avd
        phase_quality
        phase_candidate
        CANDIDATE=$CANDIDATE_SHA
        phase_promotion
        phase_release
        log "all phases passed for $CANDIDATE_SHA (dry run; nothing published)" ;;
    lint-workflows) phase_lint_workflows ;;
    fetch-candidate) phase_fetch_candidate ;;
    sign) phase_sign ;;
    release-assets)
        [[ -n $SIGNED && -n $CERT && -n $TAG && -n $NOTES && -n $IMAGE && -n $OUT ]] \
            || die "release-assets needs --signed --cert --tag --notes --image --out"
        build_release_assets "$SIGNED" "$CERT" "$TAG" "$NOTES" "$IMAGE" "$OUT" "$LABEL" "${PEM:-}" "${SOURCE_ARCHIVE:-}" ;;
    verify-release-assets)
        [[ -n ${POSITIONAL[0]:-} && -n $CERT && -n $TAG ]] || die "verify-release-assets DIR --cert SHA256 --tag vX.Y.Z"
        verify_release_assets "${POSITIONAL[0]}" "$CERT" "$TAG" ;;
    *) usage >&2; exit 2 ;;
esac
