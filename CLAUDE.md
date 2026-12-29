# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What This Project Does

Spark Event Gateway is a web app for analyzing Apache Spark event logs. 
The Spring Boot backend reads Spark event log files from clusters(ex: a local directory, or remote) 
parses them, and exposes REST APIs. 

The Angular frontend visualizes clusters, apps, jobs, stages, SQL executions, and query plans.


### Backend (`spark-event-gateway-srv/`)

Package root: `fr.an.spark.gateway`

**`clusters/`** — cluster and app lifecycle management  
- `SparkClustersService`: central service that owns a map of clusters, refreshes with configurable TTL (default 60s)  
- `LocalSparkCluster` / `LocalSparkClusterApp`: file-system backed implementations that scan a directory for event log files  
- `SparkClusterApp`: holds parsed event data and computed summaries for one Spark application

**`eventTrackers/`** — stateful listeners called while replaying an event log  
Each tracker handles one concern: `JobTracker`, `StageTracker`, `TaskTracker`, `ExecutorTracker`, `SqlExecTracker`, `RDDTracker`, etc. All implement `SparkEventTrackerCallback`.

**`eventSummary/`** — aggregation layer above trackers  
- `SparkAppSummaryBuilder`: assembles all tracker outputs into a single `SparkAppSummaryDTO`  
- `LongestEventSummariesRetainBuilder`: keeps the top-N events by duration (configurable via `TopEventSummariesRetainConf`)

**`sql/`** — SQL plan parsing and analysis  
- `SparkPlanTree` / `SparkPlanNode`: structured representation of a Spark SQL execution plan  
- `NodeDuplicatesExecAnalyser`: detects reused subplans  
- `MetricDescriptionRegistry`: maps metric names to descriptions

**`rest/`** — REST controllers (Spring MVC)  
- `SparkAppsRestController`: main API — clusters, apps, summaries, SQL executions  
- `SparkEventRestController`: raw event access (legacy/testing)

**`dto/`** — API response objects; mapped from domain via Orika (`config/OrikaMapperFacadeConfiguration`)

**`eventlog/model/`** — 100+ domain classes mirroring Spark's internal event schema (jobs, stages, tasks, executors, RDDs, metrics, SQL plans)

**`config/`** — `SparkEventAppConfigurationProperties` (`@ConfigurationProperties(prefix = "app")`) and bean configuration

### Frontend (`spark-event-ui/`)

Modern Angular 20 with standalone components, signals, and OnPush change detection throughout.

**`src/app/rest/`** — auto-generated OpenAPI client (do not edit manually)

**`src/app/features/`** — lazy-loaded feature areas:
- `cluster/` — cluster list table
- `spark-events/` — raw event browser
- `job-timeline/` — Gantt-style job visualization
- `app-summary/` — metrics, job/stage/executor summaries
- `sql/` — SQL execution details and plan graph (uses Dagre for layout)

**`src/app/routes/shared/`** — `NavBarComponent` and other shared UI

Key libraries: AG-Grid (data tables), PrimeNG (panels/tabs/overlays), Bootstrap 5 (layout), Dagre (graph layout for SQL plans).

## Angular Code Conventions

From `spark-event-ui/.claude/CLAUDE.md`:

- **Standalone components only** — no NgModules; do NOT set `standalone: true` (it is the default)
- **Signals** for component state; `computed()` for derived values; never use `mutate()` — use `update()` or `set()`
- **`input()` / `output()` functions**, not `@Input`/`@Output` decorators
- **Native control flow** — `@if`, `@for`, `@switch` instead of `*ngIf`, `*ngFor`
- **`inject()`** instead of constructor injection

<!-- BEGIN BEADS INTEGRATION v:1 profile:minimal hash:cdcea925 -->
## Beads Issue Tracker

This project uses **bd (beads)** for issue tracking. Run `bd prime` to see full workflow context and commands.

### Quick Reference

```bash
bd ready              # Find available work
bd show <id>          # View issue details
bd update <id> --claim  # Claim work
bd close <id>         # Complete work
```

### Rules

- Use `bd` for ALL task tracking — do NOT use TodoWrite, TaskCreate, or markdown TODO lists
- Run `bd prime` for detailed command reference and session close protocol
- Use `bd remember` for durable project facts — not per-tool memory files, which fragment across accounts; keep per-operator preferences in your harness's own memory

**Architecture in one line:** issues live in a local Dolt DB; sync uses `refs/dolt/data` on your git remote; `.beads/issues.jsonl` is a passive export. See https://github.com/gastownhall/beads/blob/main/docs/core-concepts/sync-concepts.md for details and anti-patterns.

## Agent Context Profiles

The managed Beads block is task-tracking guidance, not permission to override repository, user, or orchestrator instructions.

- **Conservative (default)**: Use `bd` for task tracking. Do not run git commits, git pushes, or Dolt remote sync unless explicitly asked. At handoff, report changed files, validation, and suggested next commands.
- **Minimal**: Keep tool instruction files as pointers to `bd prime`; use the same conservative git policy unless active instructions say otherwise.
- **Team-maintainer**: Only when the repository explicitly opts in, agents may close beads, run quality gates, commit, and push as part of session close. A current "do not commit" or "do not push" instruction still wins.

## Session Completion

This protocol applies when ending a Beads implementation workflow. It is subordinate to explicit user, repository, and orchestrator instructions.

1. **File issues for remaining work** - Create beads for anything that needs follow-up
2. **Run quality gates** (if code changed) - Tests, linters, builds
3. **Update issue status** - Close finished work, update in-progress items
4. **Handle git/sync by active profile**:
   ```bash
   # Conservative/minimal/default: report status and proposed commands; wait for approval.
   git status

   # Team-maintainer opt-in only, unless current instructions forbid it:
   git pull --rebase
   bd dolt push
   git push
   git status
   ```
5. **Hand off** - Summarize changes, validation, issue status, and any blocked sync/commit/push step

**Critical rules:**
- Explicit user or orchestrator instructions override this Beads block.
- Do not commit or push without clear authority from the active profile or the current user request.
- If a required sync or push is blocked, stop and report the exact command and error.
<!-- END BEADS INTEGRATION -->

## Do not rerun `bd setup`

The hooks in `.claude/settings.json`, `.codex/hooks.json` and `.cursor/hooks.json` are guarded with `if command -v bd ...` so they do nothing when `bd` is not installed. With bd 1.4.0, `bd setup <recipe> --check` does not recognize the guarded commands and reports the hooks missing or stale. Ignore that: running `bd setup claude`, `codex` or `cursor` appends unguarded duplicates, which inject context twice and fail without `bd`.

If it was run anyway, remove the added unguarded entries from those three files (`git diff` shows them).
