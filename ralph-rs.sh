#!/usr/bin/env bash
# ralph.sh: Ralph loop over beads. Each iteration claims one ready bead and
# runs a fresh `claude -p` on it. If the bead is not closed afterwards (claude
# crashed, or the agent left the bead in progress), the attempt counts as failed
# and claude is relaunched on the same bead with the next model in MODELS.
# If the agent exited cleanly and released the bead, or set it to blocked or
# deferred, the loop does not escalate. Epic beads (issue type "epic", or the label "epic" as a
# manual opt-out) and beads that already have an assignee are never claimed,
# and each bead is tried at most once per run.
# When the bead is closed, or every model has been tried, the loop moves on.
# If the script itself gets SIGINT, SIGTERM or SIGHUP, it stops the running
# claude and every process its agents started (builds, forked JVMs, dev servers),
# and releases the current bead: it is unclaimed with reason "process stopped", or
# only loses its assignee if the agent had set it to blocked or deferred.
# If claude itself cannot run (expired login, usage limit, no network, invalid
# CLAUDE_ARGS, ...), every attempt on every bead fails. So the loop counts the
# beads in a row whose attempts all exited non-zero without closing the bead, and
# aborts with exit code 3 when the count reaches MAX_CONSECUTIVE_FAILURES. An
# attempt that exits 0, or a closed bead, resets the count.
# Agents cannot commit or discard changes, so a bead that is not closed can leave
# partial edits that the next agent would start from. When that happens the loop
# keeps the edits, lists the changed files and aborts with exit code 4: review
# them, then start the loop again. Changes made before the bead started do not
# count. Edits made in the same checkout by anyone else while the bead runs do.
#
# Stopping cleanly (a worker always finishes its current bead first):
#   touch .ralph-stop             stops every worker. No worker deletes the file,
#                                 so remove it before the next start.
#   touch .ralph-stop.<ASSIGNEE>  stops only that worker, which deletes the file
#                                 when it exits.
# The loop refuses to start while either file is left over from an earlier run.
#
# Usage (from the repo root):
#   bash ralph.sh
#   ASSIGNEE=worker-1 MAX_ITER=10 bash ralph.sh
#   MODELS="sonnet opus" bash ralph.sh
#
# Env vars:
#   ASSIGNEE   name recorded on claimed beads   (default: ralph-<pid>)
#   MAX_ITER   maximum number of iterations      (default: 50)
#   LOG_DIR    where per-bead claude logs go     (default: .ralph-logs)
#   STOP_FILE  file that stops every worker      (default: .ralph-stop)
#              $STOP_FILE.$ASSIGNEE stops only this worker
#   MODELS     models tried in order per bead, space-separated
#              (default: "haiku sonnet opus")
#   SHUTDOWN_GRACE whole seconds that processes get to exit before they are killed
#              with SIGKILL (default: 10): claude and what it started after a stop
#              signal, and what an agent left running after each claude attempt
#   MAX_CONSECUTIVE_FAILURES abort after this many beads in a row on which every
#              claude attempt exited non-zero (default: 2)
#   CLAUDE_ARGS replaces the default claude args (DEFAULT_CLAUDE_ARGS below),
#               split on whitespace; set it to "" to run claude with no extra args
#
# Exit codes:
#   0    no untried ready beads left, stop file found, or MAX_ITER reached
#   1    setup error (missing command, invalid variable, old stop file) or
#        bd ready failed
#   3    aborted after MAX_CONSECUTIVE_FAILURES: claude probably cannot run
#   4    aborted because a bead that was not closed left changes in the tree
#   129, 130, 143  stopped by SIGHUP, SIGINT, SIGTERM

# set -x

set -uo pipefail

ASSIGNEE="${ASSIGNEE:-ralph-$$}"
MAX_ITER="${MAX_ITER:-50}"
LOG_DIR="${LOG_DIR:-.ralph-logs}"
STOP_FILE="${STOP_FILE:-.ralph-stop}"
WORKER_STOP_FILE="$STOP_FILE.$ASSIGNEE"
MODELS="${MODELS:-haiku sonnet opus}"
SHUTDOWN_GRACE="${SHUTDOWN_GRACE:-10}"
# Checked here because an arithmetic error in the signal handler would skip the unclaim.
if [[ ! "$SHUTDOWN_GRACE" =~ ^(0|[1-9][0-9]*)$ ]]; then
  echo "ralph: SHUTDOWN_GRACE must be a whole number of seconds: $SHUTDOWN_GRACE" >&2
  exit 1
fi
MAX_CONSECUTIVE_FAILURES="${MAX_CONSECUTIVE_FAILURES:-2}"
if [[ ! "$MAX_CONSECUTIVE_FAILURES" =~ ^[1-9][0-9]*$ ]]; then
  echo "ralph: MAX_CONSECUTIVE_FAILURES must be a positive whole number: $MAX_CONSECUTIVE_FAILURES" >&2
  exit 1
fi
read -r -a MODEL_LIST <<<"$MODELS"
if (( ${#MODEL_LIST[@]} == 0 )); then
  echo "ralph: MODELS is empty" >&2
  exit 1
fi
# Every bd call made by this script (and by the claude agents it starts)
# records ASSIGNEE as the actor, so claims are attributed to this worker.
export BEADS_ACTOR="$ASSIGNEE"
# Default permissions for the headless agents: edit files without prompting,
# run `bd` (show/close/unclaim) and the build tools (mvn, java, pnpm), and look
# things up on the web (some beads need current facts, e.g. licence terms), and
# drive a browser with Playwright (`npx playwright ...`, `npx @playwright/test ...`)
# for UI beads. An array, so every rule stays one argument even when it contains
# a space such as "Bash(git push:*)".
# The frontend (spark-event-ui) is managed with pnpm (pnpm-lock.yaml, packageManager
# in angular.json). pnpm must be on PATH: install it first (e.g. `npm i -g pnpm`
# or `corepack enable`). npm is deliberately not allowed: `npm install` ignores
# pnpm-lock.yaml and creates a stray package-lock.json.
# Headless frontend test: `pnpm test --watch=false --browsers=ChromeHeadless`
# (the default Karma watch mode never exits). Requires a Chrome/Chromium binary.
# git is allowed (some beads build fixture repositories), but the plain forms that
# would commit, push or discard uncommitted work in this repo are denied. Rules
# match the command prefix, so `git -C <dir> commit` still works for fixture
# repositories; it is a guard against mistakes, not a sandbox.
DEFAULT_CLAUDE_ARGS=(
  --permission-mode acceptEdits
  --allowedTools 'Bash(bd:*)' 'Bash(git:*)' 'Bash(mvn:*)'
                 'Bash(export JAVA_HOME=*)' 'Bash(JAVA_HOME=*)' 'Bash(java:*)'
                 'Bash(pnpm:*)'
                 'Bash(npx playwright:*)' 'Bash(npx @playwright/test:*)'
                 WebSearch WebFetch
  --disallowedTools 'Bash(git commit:*)' 'Bash(git push:*)' 'Bash(git reset:*)'
                    'Bash(git clean:*)' 'Bash(git checkout:*)' 'Bash(git switch:*)'
                    'Bash(git restore:*)' 'Bash(git stash:*)'
)
# A CLAUDE_ARGS env var replaces the defaults. It is split on whitespace, so it
# only suits flags whose values contain no spaces; CLAUDE_ARGS="" means no extra args.
if [[ -n "${CLAUDE_ARGS+x}" ]]; then
  read -r -a CLAUDE_ARGS_LIST <<<"$CLAUDE_ARGS"
else
  CLAUDE_ARGS_LIST=("${DEFAULT_CLAUDE_ARGS[@]}")
fi

# Opt in to the v2 JSON envelope early (silences bd's v2.0 NOTE). With it,
# --json output is {"data": [...], "schema_version": ...}, so read .data[0].
export BD_JSON_ENVELOPE=1

for cmd in bd claude git jq setsid; do
  command -v "$cmd" >/dev/null 2>&1 || { echo "ralph: missing command: $cmd" >&2; exit 1; }
done

REPO_ROOT=$(git rev-parse --show-toplevel) || { echo "ralph: not in a git working tree" >&2; exit 1; }

# A stop file that exists already is left over from an earlier run. Stopping for it
# would look like a normal end of the run, so fail before anything is claimed.
for path in "$STOP_FILE" "$WORKER_STOP_FILE"; do
  if [[ -e "$path" ]]; then
    echo "ralph: not starting: stop file $path already exists. Remove it, then start again: rm '$path'" >&2
    exit 1
  fi
done
# From here on this worker owns its own stop file, whatever makes it exit.
trap 'rm -f -- "$WORKER_STOP_FILE"' EXIT

mkdir -p "$LOG_DIR"

# Files written by the loop and by bd, not by the agents: tree_snapshot skips them.
# A path outside the repository needs no exclusion (git would reject it).
SNAPSHOT_PATHS=(. ':(exclude,glob).beads/*.jsonl')
for path in "$LOG_DIR" "$STOP_FILE"; do
  path=$(realpath -m --relative-to="$REPO_ROOT" -- "$path")
  [[ "$path" == . || "$path" == .. || "$path" == ../* ]] || SNAPSHOT_PATHS+=(":(exclude,literal)$path")
done
# The stop files of all workers ($path is still STOP_FILE).
[[ "$path" == ../* ]] || SNAPSHOT_PATHS+=(":(exclude,glob)$path.*")

# Claim a bead for $ASSIGNEE. --claim is atomic: it sets the assignee to us and
# status to in_progress. Verify the assignee afterwards: a claim can report
# success without changing the owner when another worker holds a live claim.
# If the verification read fails (bd show or jq error), the claim may be ours
# and would otherwise be leaked, so retry the read once and, if it still fails,
# release it with a compare-and-swap unclaim (a no-op when another worker holds it).
claim_bead() {
  local id=$1 owner="" try
  if ! bd update "$id" --claim >/dev/null; then
    echo "ralph: bd update --claim failed for $id." >&2
    return 1
  fi
  for try in 1 2; do
    if owner=$(read_assignee "$id"); then
      if [[ "$owner" == "$ASSIGNEE" ]]; then
        return 0
      fi
      echo "ralph: $id is held by '${owner:-nobody}', not $ASSIGNEE." >&2
      return 1
    fi
    (( try == 1 )) && sleep 1
  done
  echo "ralph: could not read $id to verify the claim; releasing it if still ours." >&2
  if ! bd unclaim "$id" --reason "claim could not be verified" --if-assignee "$ASSIGNEE" >&2; then
    echo "ralph: did not unclaim $id; if $ASSIGNEE still holds it, run: bd unclaim $id --if-assignee $ASSIGNEE" >&2
  fi
  return 1
}

# Print the assignee of a bead. Returns non-zero when the bead cannot be read, which
# is different from an empty assignee (the bead exists but nobody holds it).
read_assignee() {
  local json
  json=$(bd show "$1" --json 2>/dev/null) || return 1
  # -e also fails when there is no output: an empty or unexpected answer is not a read.
  jq -er '.data[0] | select(.id) | .assignee // ""' <<<"$json" 2>/dev/null
}

# Print one field (status, assignee, ...) of a bead. `bd show --json` returns
# the issues in .data, so the field is at .data[0].<field>.
bead_field() {
  bd show "$1" --json 2>/dev/null | jq -r --arg f "$2" '.data[0][$f] // empty'
}

# Release a bead this worker still holds after no attempt closed it. An
# in_progress bead goes back to open with bd unclaim. A bead the agent set to
# blocked or deferred keeps its status (bd unclaim does not accept it, bd 1.4.0),
# so only its assignee is cleared. Both forms are compare-and-swap on $ASSIGNEE,
# so a claim now held by another worker is never clobbered. The optional second
# argument is the reason recorded by bd unclaim.
release_bead() {
  local id=$1 reason=${2:-} status assignee
  if assignee=$(read_assignee "$id") && status=$(bead_field "$id" status) && [[ -n "$status" ]]; then
    [[ "$assignee" == "$ASSIGNEE" ]] || return 0
  else
    echo "ralph: could not read $id, trying to unclaim it anyway." >&2
    status=in_progress
  fi
  case "$status" in
    in_progress)
      echo "ralph: $id still in_progress, unclaiming${reason:+ ($reason)}."
      if ! bd unclaim "$id" ${reason:+--reason "$reason"} --if-assignee "$ASSIGNEE" >&2; then
        echo "ralph: did not unclaim $id; if $ASSIGNEE still holds it, run: bd unclaim $id --if-assignee $ASSIGNEE" >&2
      fi
      ;;
    open|blocked|deferred)
      echo "ralph: $id is $status, clearing assignee $ASSIGNEE."
      if ! bd update "$id" --if-assignee "$ASSIGNEE" --assignee "" >&2; then
        echo "ralph: could not clear the assignee of $id; if $ASSIGNEE still holds it, run: bd update $id --if-assignee $ASSIGNEE --assignee \"\"" >&2
      fi
      ;;
  esac
}

# Print the state of the working tree: the HEAD commit, then "<mode>:<hash><TAB><path>"
# for each file that differs from HEAD or is untracked (not ignored). The content
# is hashed because a file that was already changed can be changed further, which
# `git status` does not show. Returns non-zero when git fails.
tree_snapshot() {
  local head base file state
  head=$(git -C "$REPO_ROOT" rev-parse -q --verify HEAD) || head=""
  base=${head:-$(git -C "$REPO_ROOT" hash-object -t tree /dev/null)}   # no commit yet: empty tree
  printf '%s\t%s\n' "$base" "(HEAD commit)"
  {
    git -C "$REPO_ROOT" --no-optional-locks diff --name-only --no-renames -z "$base" -- "${SNAPSHOT_PATHS[@]}" &&
    git -C "$REPO_ROOT" ls-files --others --exclude-standard -z -- "${SNAPSHOT_PATHS[@]}"
  } | sort -zu | while IFS= read -r -d '' file; do
    if [[ -L "$REPO_ROOT/$file" ]]; then
      state="link:$(readlink -- "$REPO_ROOT/$file")"
    elif [[ -f "$REPO_ROOT/$file" ]]; then
      state="$(stat -c %a -- "$REPO_ROOT/$file"):$(sha256sum <"$REPO_ROOT/$file")"
    elif [[ -d "$REPO_ROOT/$file" ]]; then
      state="directory"   # a nested git repository: its content is not compared
    else
      state="deleted"
    fi
    printf '%s\t%s\n' "$state" "$file"
  done
}

# Print the paths whose state differs between two snapshots, one per line.
changed_paths() {
  diff <(printf '%s\n' "$1") <(printf '%s\n' "$2") | sed -n 's/^[<>] [^\t]*\t//p' | sort -u
}

# Tree state before the current bead, read by the signal handler too.
TREE_BEFORE=""

# Bead and claude process currently in flight, read by the signal handler.
# CURRENT_ID is set before the claim, so the bead may not be ours (yet).
CURRENT_ID=""
CLAUDE_PID=""

# Set as RALPH_RUN_ID in the environment of every claude started by this run, and
# so inherited by everything the agents start. It identifies those processes even
# when they left claude's process tree. It is unique, and not exported here, so
# the script's own commands and other workers never carry it.
RUN_ID=$(</proc/sys/kernel/random/uuid) || { echo "ralph: could not create a run id" >&2; exit 1; }

# Set PROC_START to the start time of a process, which together with the PID
# identifies it even if the PID is reused. Returns non-zero if it is gone or a zombie.
proc_start() {
  local stat fields
  { stat=$(<"/proc/$1/stat"); } 2>/dev/null || return 1
  # The command name (field 2) is in parentheses and may contain anything.
  read -r -a fields <<<"${stat##*) }"
  [[ "${fields[0]:-Z}" != [ZX] ]] || return 1
  PROC_START=${fields[19]}
}

# Print the PIDs of the processes given as arguments, of all processes tagged with
# RUN_ID, and of all their descendants. The tag finds processes that were
# re-parented; the descendants include those that changed their environment.
agent_pids() {
  local tagged
  tagged=$(grep -lzxF -- "RALPH_RUN_ID=$RUN_ID" /proc/[0-9]*/environ 2>/dev/null | cut -d/ -f3)
  ps -eo pid=,ppid= | awk -v roots="$* ${tagged//$'\n'/ }" '
    { children[$2] = children[$2] " " $1 }
    END {
      n = split(roots, queue, " ")
      for (i = 1; i <= n; i++) {
        if (queue[i] in done) continue
        done[queue[i]] = 1
        print queue[i]
        m = split(children[queue[i]], kids, " ")
        for (k = 1; k <= m; k++) queue[++n] = kids[k]
      }
    }'
}

# Stop claude and every process the agents of this run started: SIGTERM, then
# SIGKILL for those left after SHUTDOWN_GRACE. Claude Code runs each tool command
# in its own session, so signalling claude's children or process group is not
# enough. The search is repeated because processes can start others meanwhile.
stop_agent_processes() {
  local -A found=()   # PID -> start time of the agent processes still alive
  local pid claude_job fresh deadline=$((SECONDS + SHUTDOWN_GRACE)) killing=0
  while true; do
    for pid in "${!found[@]}"; do
      proc_start "$pid" && [[ "$PROC_START" == "${found[$pid]}" ]] || unset "found[$pid]"
    done
    fresh=()
    # `jobs` also lists a claude whose PID is not stored in CLAUDE_PID yet.
    claude_job=$(jobs -pr)
    for pid in $(agent_pids $claude_job "${!found[@]}"); do
      proc_start "$pid" || continue
      [[ -n "${found[$pid]:-}" ]] || fresh+=("$pid")
      found[$pid]=$PROC_START
    done
    (( ${#found[@]} )) || return 0
    (( ${#fresh[@]} )) && kill -TERM "${fresh[@]}" 2>/dev/null
    if (( SECONDS >= deadline )); then
      if (( killing )); then
        echo "ralph: could not stop these agent processes: ${!found[*]}" >&2
        return 1
      fi
      echo "ralph: ${#found[@]} agent process(es) did not stop within ${SHUTDOWN_GRACE}s, killing them." >&2
      killing=1
      deadline=$((SECONDS + 5))
    fi
    (( killing )) && kill -KILL "${!found[@]}" 2>/dev/null
    sleep 0.2
  done
}

# On SIGINT/SIGTERM/SIGHUP: stop the running claude agent, release the bead we
# hold (see release_bead) with reason "process stopped", then exit.
on_signal() {
  local sig=$1 owner changed
  # Ignore repeated signals while cleaning up. `trap -` would restore the default
  # action, so a second signal would end the script before the bead is released.
  trap '' INT TERM HUP
  # bd installs its own signal handlers, so it does not inherit the ignored
  # signals. setsid keeps every bd call made from here on, including those in
  # release_bead, out of reach of a Ctrl-C typed in the terminal.
  bd() { setsid --wait bd "$@"; }
  echo "ralph: caught SIG$sig, stopping." >&2
  # Also without a running claude: an earlier agent may have left a process behind.
  if stop_agent_processes && [[ -n "$CLAUDE_PID" ]]; then
    wait "$CLAUDE_PID" 2>/dev/null
  fi
  if [[ -n "$CURRENT_ID" ]]; then
    # The signal may have arrived before the claim was stored, or during a refused
    # claim: then there is nothing to release. If the bead cannot be read (pipefail
    # makes bead_field fail), let release_bead try anyway.
    if owner=$(bead_field "$CURRENT_ID" assignee) && [[ "$owner" != "$ASSIGNEE" ]]; then
      echo "ralph: $CURRENT_ID is not claimed by $ASSIGNEE, nothing to release." >&2
      CURRENT_ID=""
    fi
  fi
  if [[ -n "$CURRENT_ID" ]]; then
    release_bead "$CURRENT_ID" "process stopped" >&2
    changed=$(changed_paths "$TREE_BEFORE" "$(tree_snapshot)")
    if [[ -n "$changed" ]]; then
      echo "ralph: $CURRENT_ID left unfinished changes in the tree, review them before the next run:" >&2
      sed 's/^/  /' <<<"$changed" >&2
    fi
  fi
  case "$sig" in INT) exit 130 ;; TERM) exit 143 ;; HUP) exit 129 ;; esac
}
trap 'on_signal INT' INT
trap 'on_signal TERM' TERM
trap 'on_signal HUP' HUP

# Run one claude attempt on $id with $model. Attempt 1 gets the normal prompt;
# later attempts are told that an earlier attempt failed. claude runs in the
# background and is waited on, so a signal reaches the trap while it runs.
run_claude() {
  local id=$1 model=$2 attempt=$3 retry_note=""
  if (( attempt > 1 )); then
    retry_note=" A previous attempt at this bead failed and you are the stronger model taking over: run 'bd show $id --include-comments' first to see what was tried, and do not repeat a failed approach blindly."
  fi
  local prompt="Work on bead $id. You ($ASSIGNEE) have already claimed it: the assignee shown by bd show is you, so this is not another worker's claim. Run 'bd show $id' for the details. Implement it and run the relevant tests. Do not commit, push or discard changes in this repository. If the bead needs throwaway fixture repositories, always run git on them as 'git -C <dir> ...' (plain git commit, push, reset, clean, checkout, switch, restore and stash are denied). When it is done: run 'git status --short' to list the files you modified; run: bd comments add $id '<summary of the work, then the list of modified files>'; then run: bd close $id --reason '<one-line summary>'. If you cannot finish it, run: bd comments add $id '<why it could not be finished>', then run: bd unclaim $id and stop.$retry_note"
  local log="$LOG_DIR/$id.$model.log" rc=0

  RALPH_RUN_ID="$RUN_ID" claude -p "$prompt" --model "$model" "${CLAUDE_ARGS_LIST[@]}" --output-format text > "$log" 2>&1 &
  CLAUDE_PID=$!
  wait "$CLAUDE_PID" || rc=$?
  CLAUDE_PID=""
  # claude can exit while processes it started (detached dev servers, daemons)
  # are still running. They would hold ports or write to target/ during the next
  # attempt, so stop them now, whatever the exit status.
  if ! stop_agent_processes; then
    echo "ralph: processes started by the $model attempt on $id are still running." >&2
  fi
  return "$rc"
}

# Beads already tried in this run (claim refused, released as blocked, or every
# model failed), as a JSON array. They can still be listed by `bd ready`, so they
# are excluded explicitly: otherwise the first one would be picked forever.
TRIED='[]'
# Beads in a row whose claude attempts all exited non-zero.
CONSECUTIVE_FAILURES=0

for ((i = 1; i <= MAX_ITER; i++)); do
  if [[ -e "$STOP_FILE" ]]; then
    echo "ralph: stop file $STOP_FILE found, stopping. It is kept so that every worker stops: remove it before the next start."
    exit 0
  fi
  if [[ -e "$WORKER_STOP_FILE" ]]; then
    echo "ralph: stop file $WORKER_STOP_FILE found, stopping this worker."
    exit 0
  fi

  # `bd ready --json` returns {"data": [...]}; take the first ready issue that
  # is not an epic. Epics are umbrella beads that one agent cannot close in one
  # session, so they are never claimed. bd stores an epic as issue_type "epic"
  # (no label), so --exclude-type drops them in bd itself; the jq label check
  # also drops beads labelled "epic" as a manual opt-out. --unassigned leaves
  # out open beads that still have an assignee: --claim would refuse them.
  ready=$(bd ready --unassigned --exclude-type epic --limit 0 --json) || { echo "ralph: bd ready failed" >&2; exit 1; }
  id=$(jq -r --argjson tried "$TRIED" '
    [.data[]
     | select((.labels // []) | index("epic") | not)
     | select(.id as $id | $tried | index($id) | not)][0].id // empty' <<<"$ready")
  if [[ -z "$id" ]]; then
    echo "ralph: no untried ready beads left after $((i - 1)) iterations."
    exit 0
  fi

  TRIED=$(jq -c --arg id "$id" '. + [$id]' <<<"$TRIED")

  TREE_BEFORE=$(tree_snapshot) || { echo "ralph: could not read the state of the git tree" >&2; exit 1; }

  # Set before the claim: a signal during claim_bead runs the trap as soon as the
  # current bd command ends, when the claim may already be stored.
  CURRENT_ID="$id"
  if ! claim_bead "$id"; then
    CURRENT_ID=""
    echo "ralph: could not claim $id for $ASSIGNEE (see reason above), skipping." >&2
    continue
  fi

  echo "== iteration $i/$MAX_ITER: $id"
  closed=0
  any_ok=0   # 1 once an attempt on this bead exits 0
  for ((a = 0; a < ${#MODEL_LIST[@]}; a++)); do
    model=${MODEL_LIST[a]}
    attempt=$((a + 1))
    if (( a > 0 )); then
      # A failed attempt may have released the claim: take it back before retrying.
      if [[ "$(bead_field "$id" assignee)" != "$ASSIGNEE" ]] && ! claim_bead "$id"; then
        echo "ralph: could not re-claim $id for retry, giving up on it." >&2
        break
      fi
    fi
    echo "   attempt $attempt/${#MODEL_LIST[@]}: model=$model"
    rc=0
    run_claude "$id" "$model" "$attempt" || rc=$?
    last_log="$LOG_DIR/$id.$model.log"
    if (( rc == 0 )); then
      any_ok=1
    else
      echo "ralph: claude exited non-zero on $id with $model (log: $last_log)" >&2
    fi

    if [[ "$(bead_field "$id" status)" == "closed" ]]; then
      closed=1
      break
    fi
    # A clean exit that released the bead (status open, or blocked/deferred by the
    # agent via bd update) means the agent deliberately stopped because it is
    # blocked, not that it failed. A stronger model would hit the same blocker,
    # so do not escalate.
    stopped_status=$(bead_field "$id" status)
    if (( rc == 0 )) && [[ "$stopped_status" == open || "$stopped_status" == blocked || "$stopped_status" == deferred ]]; then
      echo "ralph: $id stopped as $stopped_status by $model (see its comments); not escalating."
      break
    fi
    echo "ralph: $id not closed after attempt with $model."
  done

  # Safety net: if no attempt closed the bead, release it so it does not stay
  # stuck in in_progress or assigned to this worker after it is gone.
  if (( ! closed )); then
    release_bead "$id"
  fi
  CURRENT_ID=""

  # Report the outcome of this bead: its final status and latest comment.
  result=$(bd show "$id" --json --include-comments 2>/dev/null)
  final_status=$(jq -r '.data[0].status // "unknown"' <<<"$result")
  final_assignee=$(jq -r '.data[0].assignee // "none"' <<<"$result")
  last_comment=$(jq -r '(.data[0].comments // []) | last | (.text // .body // .content // empty)' <<<"$result")
  echo "== result $id: status=$final_status assignee=$final_assignee"
  if [[ -n "$last_comment" ]]; then
    echo "   last comment: $last_comment"
  else
    echo "   last comment: (none)"
  fi

  # Do not start another bead on top of partial edits. final_status is checked too,
  # in case reading the status failed right after the attempt that closed the bead.
  if (( ! closed )) && [[ "$final_status" != closed ]]; then
    changed=$(changed_paths "$TREE_BEFORE" "$(tree_snapshot)")
    if [[ -n "$changed" ]]; then
      echo "ralph: aborting: $id was not closed and left changes in the tree. Review them, then start the loop again:" >&2
      sed 's/^/  /' <<<"$changed" >&2
      exit 4
    fi
  fi

  # The first attempt always runs, so any_ok=0 means every attempt failed. The
  # bead was already released above, so aborting here leaves nothing claimed.
  if (( closed || any_ok )); then
    CONSECUTIVE_FAILURES=0
  elif (( ++CONSECUTIVE_FAILURES >= MAX_CONSECUTIVE_FAILURES )); then
    echo "ralph: aborting: every claude attempt failed on $CONSECUTIVE_FAILURES bead(s) in a row; claude probably cannot run (login, usage limit, network, CLAUDE_ARGS?)." >&2
    echo "ralph: last lines of $last_log:" >&2
    tail -n 20 "$last_log" >&2
    exit 3
  fi
done

echo "ralph: reached MAX_ITER=$MAX_ITER."
