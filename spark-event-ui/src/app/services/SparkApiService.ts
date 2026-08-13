import {Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {Observable, of} from 'rxjs';
import {map} from 'rxjs/operators';

import {
  K8sNodeFilterDTO, K8sNodeSummaryDTO,
  K8sPodEventFilterDTO, K8sPodEventSummaryDTO,
  K8sPodFilterDTO, K8sPodSummaryDTO,
  K8sScheduledSparkApplicationFilterDTO, K8sScheduledSparkApplicationSummaryDTO,
  NewCallSiteLongTemplateEventSummaryDTO,
  NewCallSiteShortTemplateEventSummaryDTO,
  NewPlanDescriptionTemplateEventSummaryDTO,
  NodeDuplicatesWithinSqlExecAnalysisDTO, SparkAppNamePatternDTO, SparkAppSummaryDTO, SparkClusterDTO, SparkEventSummaryDTO, SqlExecutionEventsDTO,
  SparkAppCommentDTO, SparkAppCommentCreateDTO,
  ExecutorThreadsDumpDTO,
  FlameGraphCreateDTO, FlameGraphDetailDTO, FlameGraphSummaryDTO,
  ThreadDumpClassificationCreateDTO, ThreadDumpClassificationRuleDTO, ThreadDumpClassificationMatchDTO,
  ThreadDumpDTO,
  SqlExecutionPatternCreateDTO, SqlExecutionPatternDTO, SqlExecutionMatchRequestDTO, SqlExecutionPatternMatchDTO,
  SqlExecutionOccurrenceDTO,
  K8sEventPatternCreateDTO, K8sEventPatternDTO, K8sEventMatchRequestDTO, K8sEventPatternMatchDTO
} from '../rest';
import {SparkEvent as SparkEventDTO} from '../rest';

import {SparkEvent} from '../model/sparkevents/SparkEvent';
import {SparkCtx} from '../model/trackers/SparkCtx';
import {SqlExecTracker} from '../model/trackers/SqlExecTracker';
import {SparkContextTracker} from '../model/trackers/SparkContextTracker';
import {SparkAppSummary} from '../model/summary/SparkAppSummary';
import {SparkCluster} from '../model/summary/SparkCluster';
import {EntryIdsToResolve, TemplateDictionariesRegistry} from '../model/templates/TemplateDictionariesRegistry';
import {SparkAppKey} from '../model/SparkAppKey';
import SparkSQLExecutionEventSummary, {
  NewCallSiteLongTemplateEventSummary,
  NewCallSiteShortTemplateEventSummary,
  NewPlanDescriptionTemplateEventSummary,
  SparkEventSummary
} from '../model/summary/SparkEventSummary';
import {SparkSqlExecKey} from '../model/SparkSqlExecKey';


@Injectable()
export class SparkApiService {

  /** singleton (anti-pattern..) : caching loaded events */
  sparkCtx = new SparkCtx();

  cachedSparkClusters: SparkCluster[] | undefined;

  constructor(private httpClient: HttpClient) {
  }

  loadCtx(): Observable<SparkCtx> {
    if (this.sparkCtx.events.length > 0) {
      return of(this.sparkCtx);
    }
    return this.httpClient.get<SparkEventDTO[]>('/api/spark-event/all').pipe(
        map(data => {
          let events = SparkEvent.fromDTOs(data);
          this.sparkCtx.addEvents(events);
          return this.sparkCtx;
        })
    );
  }

  // TODO Deprecated
  eventById(eventNum: number) : Observable<SparkEvent | undefined> {
    return this.loadCtx().pipe(
      map( ctx =>
        ctx.events.find( e => e.eventNum === eventNum)
      )
    );
  }

  // TODO Deprecated
  findLastSqlEventWithPlanInfoBySqlEventId(sqlId: number) : Observable<SparkEvent | undefined> {
    return this.loadCtx().pipe(
      map( ctx => {
        const events = ctx.events.filter(e => e.sqlExecIdOpt == sqlId && e.sparkPlanInfoOpt !== undefined);
        return events.length > 0 ? events[events.length - 1] : undefined;
      }));
  }



  // TODO Deprecated
  getEventById(eventNum: number): Observable<SparkEvent> {
    return this.httpClient.get<SparkEventDTO>('/api/spark-event/' + eventNum).pipe(
      map(data => {
        let event = SparkEvent.fromDTO(data);
        // const json = event.toSparkJson();
        // console.log('GET SparkEvent data, toSparkJson', data, json);
        return event;
      })
    );
  }

  sparkClusters$(): Observable<SparkCluster[]> {
    if (this.cachedSparkClusters) {
      return of(this.cachedSparkClusters);
    }
    return this.httpClient.get<SparkClusterDTO[]>('/api/spark-apps/clusters').pipe(
      map(data => {
        let res = SparkCluster.fromDTOs(data);
        // TODO cache?
        this.cachedSparkClusters = res;
        // console.log('GET SparkClusters data', data, res);
        return res;
      })
    );
  }

  sparkClusterByName$(clusterName: string): Observable<SparkCluster|undefined> {
    if (this.cachedSparkClusters) {
      let res = this.cachedSparkClusters.find(d => d.clusterName === clusterName);
      if (res) {
        return of(res);
      }
    }
    // return this.sparkClusters$().pipe(
    //   map(clusters => clusters.find(x => x.clusterName === clusterName))
    // );
    return this.httpClient.get<SparkClusterDTO>(`/api/spark-apps/cluster/${clusterName}`).pipe(
      map(data => {
        let res = SparkCluster.fromDTO(data);
        // TODO cache?
        if (!this.cachedSparkClusters) {
          this.cachedSparkClusters = [];
        }
        this.cachedSparkClusters.push(res);
        // console.log('GET SparkClusters data', data, res);
        return res;
      })
    );
  }

  cachedSparkClusterByNameOpt(clusterName: string): SparkCluster|undefined {
    return this.cachedSparkClusters?.find(x => x.clusterName === clusterName);
  }

  clusterSparkAppSummaries$(clusterName: string): Observable<SparkAppSummary[]> {
    const cachedCluster = this.cachedSparkClusterByNameOpt(clusterName);
    if (cachedCluster && cachedCluster.sparkAppSummaries !== undefined) {
      return of(cachedCluster.sparkAppSummaries);
    }
    return this.httpClient.get<SparkAppSummaryDTO[]>(`/api/spark-apps/cluster/${clusterName}/spark-apps`).pipe(
      map(data => {
        let res = data.map(x => SparkAppSummary.fromDTO(x));

        if (cachedCluster) {
          cachedCluster.sparkAppSummaries = res;
        }
        // TODO cache?
        // this.cachedSparkClusters = res;
        // console.log('GET SparkClusters data', data, res);
        return res;
      })
    );
  }

  clusterSparkAppNamePatternsInRange$(clusterName: string, fromDay: string, toDay: string): Observable<SparkAppNamePatternDTO[]> {
    const reqUrl = `/api/spark-apps/cluster/${clusterName}/spark-app-name-patterns?fromDay=${fromDay}&toDay=${toDay}`;
    return this.httpClient.get<SparkAppNamePatternDTO[]>(reqUrl);
  }

  clusterSparkAppSummariesByNamePattern$(clusterName: string, pattern: string, fromDay: string, toDay: string): Observable<SparkAppSummary[]> {
    const reqUrl = `/api/spark-apps/cluster/${clusterName}/spark-apps-by-name-pattern`
      + `?pattern=${encodeURIComponent(pattern)}&fromDay=${fromDay}&toDay=${toDay}`;
    return this.httpClient.get<SparkAppSummaryDTO[]>(reqUrl).pipe(
      map(data => data.map(x => SparkAppSummary.fromDTO(x)))
    );
  }

  searchK8sPodEvents$(sparkAppKey: SparkAppKey, filter: K8sPodEventFilterDTO): Observable<K8sPodEventSummaryDTO[]> {
    const reqUrl = this.sparkAppRequestUrl(sparkAppKey) + '/k8s-pod-events/search';
    return this.httpClient.post<K8sPodEventSummaryDTO[]>(reqUrl, filter);
  }

  searchK8sNodes$(filter: K8sNodeFilterDTO, clusterName?: string): Observable<K8sNodeSummaryDTO[]> {
    const reqUrl = clusterName
      ? `/api/spark-apps/k8s-nodes/search?clusterName=${encodeURIComponent(clusterName)}`
      : '/api/spark-apps/k8s-nodes/search';
    return this.httpClient.post<K8sNodeSummaryDTO[]>(reqUrl, filter);
  }

  searchK8sPods$(filter: K8sPodFilterDTO, clusterName?: string): Observable<K8sPodSummaryDTO[]> {
    const reqUrl = clusterName
      ? `/api/spark-apps/k8s-pods/search?clusterName=${encodeURIComponent(clusterName)}`
      : '/api/spark-apps/k8s-pods/search';
    return this.httpClient.post<K8sPodSummaryDTO[]>(reqUrl, filter);
  }

  searchClusterK8sPods$(clusterName: string, filter: K8sPodFilterDTO): Observable<K8sPodSummaryDTO[]> {
    const reqUrl = `/api/spark-apps/cluster/${encodeURIComponent(clusterName)}/pods/search`;
    return this.httpClient.post<K8sPodSummaryDTO[]>(reqUrl, filter);
  }

  searchClusterK8sNodes$(clusterName: string, filter: K8sNodeFilterDTO): Observable<K8sNodeSummaryDTO[]> {
    const reqUrl = `/api/spark-apps/cluster/${encodeURIComponent(clusterName)}/nodes/search`;
    return this.httpClient.post<K8sNodeSummaryDTO[]>(reqUrl, filter);
  }

  searchK8sScheduledSparkApplications$(filter: K8sScheduledSparkApplicationFilterDTO, clusterName?: string): Observable<K8sScheduledSparkApplicationSummaryDTO[]> {
    const reqUrl = clusterName
      ? `/api/spark-apps/k8s-scheduled-spark-applications/search?clusterName=${encodeURIComponent(clusterName)}`
      : '/api/spark-apps/k8s-scheduled-spark-applications/search';
    return this.httpClient.post<K8sScheduledSparkApplicationSummaryDTO[]>(reqUrl, filter);
  }

  searchClusterK8sScheduledSparkApplications$(clusterName: string, filter: K8sScheduledSparkApplicationFilterDTO): Observable<K8sScheduledSparkApplicationSummaryDTO[]> {
    const reqUrl = `/api/spark-apps/cluster/${encodeURIComponent(clusterName)}/scheduled-spark-applications/search`;
    return this.httpClient.post<K8sScheduledSparkApplicationSummaryDTO[]>(reqUrl, filter);
  }

  protected sparkAppRequestUrl(sparkAppKey: SparkAppKey): string {
    return `/api/spark-apps/cluster/${sparkAppKey.clusterName}/spark-app/${sparkAppKey.sparkAppName}`;
  }
  protected sqlExecRequestUrl(sqlExecKey: SparkSqlExecKey) {
    return this.sparkAppRequestUrl(sqlExecKey.sparkAppKey) + '/sql/' + sqlExecKey.execId;
  }

  sparkAppSummary$(sparkAppKey: SparkAppKey): Observable<SparkAppSummary|undefined> {
    const clusterName = sparkAppKey.clusterName;
    const sparkAppName = sparkAppKey.sparkAppName;
    const cachedCluster = this.cachedSparkClusterByNameOpt(clusterName);
    if (cachedCluster && cachedCluster.sparkAppSummaries !== undefined) {
      const found = cachedCluster.sparkAppSummaries.find(x => x.sparkAppName === sparkAppName);
      if (found) return of(found);
    }
    return this.clusterSparkAppSummaries$(clusterName).pipe(
      map(summaries => summaries.find(x => x.sparkAppName === sparkAppName))
    );
  }

  sparkAppEventSummaries$(sparkAppKey: SparkAppKey, from: number, limit: number): Observable<SparkEventSummary[]> {
    const reqUrl = this.sparkAppRequestUrl(sparkAppKey) + `/event-summaries?from=${from}&limit=${limit}`;
    return this.httpClient.get<SparkEventSummaryDTO[]>(reqUrl).pipe(
      map(dtos => {
        const dics = new TemplateDictionariesRegistry();
        return dtos.map(dto => SparkEventSummary.fromTypeDTO(dto, dics));
      })
    );
  }

  sparkAppSqlSummary$(sparkSqlKey: SparkSqlExecKey): Observable<SparkSQLExecutionEventSummary|undefined> {
    return this.sparkAppSummary$(sparkSqlKey.sparkAppKey).pipe(
      map(sparkAppSummary => {
        if (sparkSqlKey.execId && sparkAppSummary) {
          return sparkAppSummary.sqlExecSummaryById(sparkSqlKey.execId);
        } else {
          // TODO
          return undefined;
        }
      })
    );
  }

  sparkAppSqlEvents$(sqlExecKey: SparkSqlExecKey): Observable<SparkEvent[]> {
    const reqUrl = this.sqlExecRequestUrl(sqlExecKey) + `/events`;
    return this.httpClient.get<SqlExecutionEventsDTO>(reqUrl).pipe(
      map(data => {
        let events= [
          ...SparkEvent.fromDTOs(data.startAppEvents!),
          ...SparkEvent.fromDTOs(data.events!)
        ];
        // this.sparkCtx.addEvents(events);
        return events;
      })
    );
  }

  sparkAppSqlExecTracker$(sqlExecKey: SparkSqlExecKey, upToEventNumOpt: number|undefined): Observable<SqlExecTracker|undefined> {
    // if (this.sparkCtx.events.length > 0) {
    //   return of(this.replayEventsToSqlExecTracker(sqlExecKey, this.sparkCtx.events, upToEventNumOpt));
    // }
    return this.sparkAppSqlEvents$(sqlExecKey).pipe(
      map(events => this.replayEventsToSqlExecTracker(sqlExecKey.execId, events, upToEventNumOpt))
    );
  }

  replayEventsToSqlExecTracker(sqlId: number, events: SparkEvent[], upToEventNumOpt: number|undefined): SqlExecTracker|undefined {
    if (events.length === 0) {
      return undefined; // new SqlExecTracker(sqlId);
    }
    const replay = new SparkContextTracker();
    replay.retainSqlExecPredicate = (x: SqlExecTracker) => x.sqlId === sqlId;
    const replayEvents = (upToEventNumOpt)? events.filter(x => x.eventNum <= upToEventNumOpt) : events;
    replay.onEvents(replayEvents);
    return replay.findSqlExec(sqlId);
  }

  addComment$(sparkAppKey: SparkAppKey, req: SparkAppCommentCreateDTO): Observable<SparkAppCommentDTO> {
    const reqUrl = this.sparkAppRequestUrl(sparkAppKey) + '/comments';
    return this.httpClient.post<SparkAppCommentDTO>(reqUrl, req).pipe(
      map(comment => {
        this.sparkAppSummary$(sparkAppKey).subscribe(summary => summary?.comments.push(comment));
        return comment;
      })
    );
  }

  updateComment$(sparkAppKey: SparkAppKey, commentId: string, req: SparkAppCommentCreateDTO): Observable<SparkAppCommentDTO> {
    const reqUrl = this.sparkAppRequestUrl(sparkAppKey) + '/comments/' + commentId;
    return this.httpClient.put<SparkAppCommentDTO>(reqUrl, req).pipe(
      map(comment => {
        this.sparkAppSummary$(sparkAppKey).subscribe(summary => {
          if (!summary) return;
          const idx = summary.comments.findIndex(c => c.id === commentId);
          if (idx >= 0) summary.comments[idx] = comment;
        });
        return comment;
      })
    );
  }

  deleteComment$(sparkAppKey: SparkAppKey, commentId: string): Observable<void> {
    const reqUrl = this.sparkAppRequestUrl(sparkAppKey) + '/comments/' + commentId;
    return this.httpClient.delete<void>(reqUrl).pipe(
      map(res => {
        this.sparkAppSummary$(sparkAppKey).subscribe(summary => {
          if (!summary) return;
          summary.comments = summary.comments.filter(c => c.id !== commentId);
        });
        return res;
      })
    );
  }

  executorThreadsDump$(sparkAppKey: SparkAppKey, executorId: string): Observable<ExecutorThreadsDumpDTO> {
    const reqUrl = this.sparkAppRequestUrl(sparkAppKey) + `/executor/${encodeURIComponent(executorId)}/threads`;
    return this.httpClient.get<ExecutorThreadsDumpDTO>(reqUrl);
  }

  allExecutorsThreadsDump$(sparkAppKey: SparkAppKey): Observable<ExecutorThreadsDumpDTO[]> {
    const reqUrl = this.sparkAppRequestUrl(sparkAppKey) + '/executors/threads';
    return this.httpClient.get<ExecutorThreadsDumpDTO[]>(reqUrl);
  }

  createFlameGraph$(req: FlameGraphCreateDTO): Observable<FlameGraphSummaryDTO> {
    return this.httpClient.post<FlameGraphSummaryDTO>('/api/flame-graphs', req);
  }

  listFlameGraphs$(): Observable<FlameGraphSummaryDTO[]> {
    return this.httpClient.get<FlameGraphSummaryDTO[]>('/api/flame-graphs');
  }

  getFlameGraphDetail$(name: string): Observable<FlameGraphDetailDTO> {
    return this.httpClient.get<FlameGraphDetailDTO>(`/api/flame-graphs/${encodeURIComponent(name)}`);
  }

  startFlameGraph$(name: string): Observable<FlameGraphSummaryDTO> {
    return this.httpClient.post<FlameGraphSummaryDTO>(`/api/flame-graphs/${encodeURIComponent(name)}/start`, {});
  }

  suspendFlameGraph$(name: string): Observable<FlameGraphSummaryDTO> {
    return this.httpClient.post<FlameGraphSummaryDTO>(`/api/flame-graphs/${encodeURIComponent(name)}/suspend`, {});
  }

  deleteFlameGraph$(name: string): Observable<void> {
    return this.httpClient.delete<void>(`/api/flame-graphs/${encodeURIComponent(name)}`);
  }

  listThreadDumpClassifications$(): Observable<ThreadDumpClassificationRuleDTO[]> {
    return this.httpClient.get<ThreadDumpClassificationRuleDTO[]>('/api/thread-dump-classifications');
  }

  createThreadDumpClassification$(req: ThreadDumpClassificationCreateDTO): Observable<ThreadDumpClassificationRuleDTO> {
    return this.httpClient.post<ThreadDumpClassificationRuleDTO>('/api/thread-dump-classifications', req);
  }

  updateThreadDumpClassification$(id: string, req: ThreadDumpClassificationCreateDTO): Observable<ThreadDumpClassificationRuleDTO> {
    return this.httpClient.put<ThreadDumpClassificationRuleDTO>(`/api/thread-dump-classifications/${encodeURIComponent(id)}`, req);
  }

  deleteThreadDumpClassification$(id: string): Observable<void> {
    return this.httpClient.delete<void>(`/api/thread-dump-classifications/${encodeURIComponent(id)}`);
  }

  classifyThreadDumps$(threads: ThreadDumpDTO[]): Observable<ThreadDumpClassificationMatchDTO[]> {
    return this.httpClient.post<ThreadDumpClassificationMatchDTO[]>('/api/thread-dump-classifications/classify', threads);
  }

  listK8sEventPatterns$(): Observable<K8sEventPatternDTO[]> {
    return this.httpClient.get<K8sEventPatternDTO[]>('/api/k8s-event-patterns');
  }

  createK8sEventPattern$(req: K8sEventPatternCreateDTO): Observable<K8sEventPatternDTO> {
    return this.httpClient.post<K8sEventPatternDTO>('/api/k8s-event-patterns', req);
  }

  updateK8sEventPattern$(id: string, req: K8sEventPatternCreateDTO): Observable<K8sEventPatternDTO> {
    return this.httpClient.put<K8sEventPatternDTO>(`/api/k8s-event-patterns/${encodeURIComponent(id)}`, req);
  }

  deleteK8sEventPattern$(id: string): Observable<void> {
    return this.httpClient.delete<void>(`/api/k8s-event-patterns/${encodeURIComponent(id)}`);
  }

  classifyK8sEvents$(events: K8sEventMatchRequestDTO[]): Observable<K8sEventPatternMatchDTO[]> {
    return this.httpClient.post<K8sEventPatternMatchDTO[]>('/api/k8s-event-patterns/classify', events);
  }

  listSqlExecutionPatterns$(): Observable<SqlExecutionPatternDTO[]> {
    return this.httpClient.get<SqlExecutionPatternDTO[]>('/api/sql-execution-patterns');
  }

  createSqlExecutionPattern$(req: SqlExecutionPatternCreateDTO): Observable<SqlExecutionPatternDTO> {
    return this.httpClient.post<SqlExecutionPatternDTO>('/api/sql-execution-patterns', req);
  }

  updateSqlExecutionPattern$(id: string, req: SqlExecutionPatternCreateDTO): Observable<SqlExecutionPatternDTO> {
    return this.httpClient.put<SqlExecutionPatternDTO>(`/api/sql-execution-patterns/${encodeURIComponent(id)}`, req);
  }

  deleteSqlExecutionPattern$(id: string): Observable<void> {
    return this.httpClient.delete<void>(`/api/sql-execution-patterns/${encodeURIComponent(id)}`);
  }

  classifySqlExecutions$(reqs: SqlExecutionMatchRequestDTO[]): Observable<SqlExecutionPatternMatchDTO[]> {
    return this.httpClient.post<SqlExecutionPatternMatchDTO[]>('/api/sql-execution-patterns/classify', reqs);
  }

  searchSqlExecutionPatternOccurrences$(id: string, fromDay: string, toDay: string, clusterName?: string): Observable<SqlExecutionOccurrenceDTO[]> {
    let reqUrl = `/api/sql-execution-patterns/${encodeURIComponent(id)}/occurrences?fromDay=${fromDay}&toDay=${toDay}`;
    if (clusterName) {
      reqUrl += `&clusterName=${encodeURIComponent(clusterName)}`;
    }
    return this.httpClient.get<SqlExecutionOccurrenceDTO[]>(reqUrl);
  }

  performSparkPlanNodeDuplicatesAnalysis$(sqlExecKey: SparkSqlExecKey): Observable<NodeDuplicatesWithinSqlExecAnalysisDTO> {
    const reqUrl = this.sqlExecRequestUrl(sqlExecKey) + '/node-duplicates-analysis';
    return this.httpClient.get<NodeDuplicatesWithinSqlExecAnalysisDTO>(reqUrl).pipe(
      map(dto => {
        // console.log('Node Duplicates Analysis Response:', dto);
        return dto;
      })
    );
  }
}

