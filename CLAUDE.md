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
