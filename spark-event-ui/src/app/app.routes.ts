import {Routes} from '@angular/router';

import {SparkSqlPage} from './routes/sql/spark-sql-page';
import {SparkClustersTablePage} from './routes/cluster/spark-clusters-table-page.component';
import {HomePage} from './routes/shared/home-page';
import {SparkClusterPage} from './routes/cluster/spark-cluster-page';
import {SparkAppSummaryPage} from './routes/sparkapp-summary/spark-app-summary-page';
import {SparkSqlSummaryPage} from './routes/sparkapp-summary/sql/spark-sql-summary-page';
import {SparkAppLongestSqlExecsTablePage} from './routes/sparkapp-summary/sql/spark-app-longest-sql-table-page';
import {SparkAppNthLongestSqlExecPage} from './routes/sparkapp-summary/sql/spark-app-nth-longest-sql-page';
import {SparkAppNthLongestTopLevelJobExecPage} from './routes/sparkapp-summary/job/spark-app-nth-longest-job-page';
import {SparkJobSummaryPage} from './routes/sparkapp-summary/job/spark-job-summary-page';
import {SparkAppLongestTopLevelJobExecTablePage} from './routes/sparkapp-summary/job/spark-app-longest-job-table-page';
import {SparkEventSummaryTablePage} from './routes/sparkapp-summary/event/spark-event-summary-table-page';
import {SparkAppExecutorsPage} from './routes/sparkapp-summary/executor/spark-app-executors-page';
import {SparkAppExecutorThreadsPage} from './routes/sparkapp-summary/executor/spark-app-executor-threads-page';
import {SparkAppAllExecutorsThreadsPage} from './routes/sparkapp-summary/executor/spark-app-all-executors-threads-page';
import {SparkAppK8sPodEventsPage} from './routes/sparkapp-summary/k8s-pod-events/spark-app-k8s-pod-events-page';
import {SparkAppNamePatternsPage} from './routes/sparkapp-name-pattern/spark-app-name-patterns-page';
import {SparkAppsByNamePatternPage} from './routes/sparkapp-name-pattern/spark-apps-by-name-pattern-page';
import {K8sNodesPage} from './routes/k8s-node/k8s-nodes-page';
import {K8sPodsPage} from './routes/k8s-pod/k8s-pods-page';
import {SparkClusterPodsPage} from './routes/cluster/spark-cluster-pods-page';
import {SparkClusterNodesPage} from './routes/cluster/spark-cluster-nodes-page';
import {K8sScheduledSparkApplicationsPage} from './routes/k8s-scheduled-spark-application/k8s-scheduled-spark-applications-page';
import {SparkClusterScheduledSparkApplicationsPage} from './routes/cluster/spark-cluster-scheduled-spark-applications-page';
import {FlameGraphsPage} from './routes/flamegraph/flame-graphs-page';
import {FlameGraphDetailPage} from './routes/flamegraph/flame-graph-detail-page';
import {ThreadDumpClassificationsPage} from './routes/threadclassification/thread-dump-classifications-page';
import {SqlExecutionPatternsPage} from './routes/sqlpattern/sql-execution-patterns-page';
import {SqlExecutionPatternOccurrencesPage} from './routes/sqlpattern/sql-execution-pattern-occurrences-page';
import {K8sEventPatternsPage} from './routes/k8seventpattern/k8s-event-patterns-page';

const PATH_clusterApp = 'cluster/:clusterName/spark-app/:sparkAppName';

export const ROUTES: Routes = [
  { path: '', redirectTo: '/home', pathMatch: 'full' },
  { path: 'home', component: HomePage },


  { path: 'clusters', component: SparkClustersTablePage},
  { path: 'k8s-nodes', component: K8sNodesPage},
  { path: 'k8s-pods', component: K8sPodsPage},
  { path: 'k8s-scheduled-spark-applications', component: K8sScheduledSparkApplicationsPage},
  { path: 'flame-graphs', component: FlameGraphsPage},
  { path: 'flame-graphs/:name', component: FlameGraphDetailPage},
  { path: 'thread-dump-classifications', component: ThreadDumpClassificationsPage},
  { path: 'sql-execution-patterns', component: SqlExecutionPatternsPage},
  { path: 'sql-execution-patterns/:id/occurrences', component: SqlExecutionPatternOccurrencesPage},
  { path: 'k8s-event-patterns', component: K8sEventPatternsPage},
  { path: 'cluster/:clusterName', component: SparkClusterPage},
  { path: 'cluster/:clusterName/nodes', component: SparkClusterNodesPage},
  { path: 'cluster/:clusterName/pods', component: SparkClusterPodsPage},
  { path: 'cluster/:clusterName/scheduled-spark-applications', component: SparkClusterScheduledSparkApplicationsPage},
  { path: 'cluster/:clusterName/spark-app-name-patterns', component: SparkAppNamePatternsPage},
  { path: 'cluster/:clusterName/spark-apps-by-name-pattern', component: SparkAppsByNamePatternPage},

  { path: PATH_clusterApp + '/summary', component: SparkAppSummaryPage},
  { path: PATH_clusterApp + '/executors', component: SparkAppExecutorsPage},
  { path: PATH_clusterApp + '/executors/threads', component: SparkAppAllExecutorsThreadsPage},
  { path: PATH_clusterApp + '/executor/:executorId/threads', component: SparkAppExecutorThreadsPage},
  { path: PATH_clusterApp + '/k8s-pod-events', component: SparkAppK8sPodEventsPage},

  { path: PATH_clusterApp + '/events', component: SparkEventSummaryTablePage},
  // { path: PATH_clusterApp + '/event/:eventNum', component: SparkEventDetailPage },
  // { path: PATH_clusterApp + '/event/:eventNum/spark-plan', component: SparkSqlByEventNumPlanPage},

  { path: PATH_clusterApp + '/longest-sqls', component: SparkAppLongestSqlExecsTablePage},
  { path: PATH_clusterApp + '/longest-sql/:nth', component: SparkAppNthLongestSqlExecPage},

  { path: PATH_clusterApp + '/sql/:execId', component: SparkSqlSummaryPage},
  // { path: PATH_clusterApp + '/sql/:execId/up-to-event/:upToEventNum', component: SparkSqlPage},
  { path: PATH_clusterApp + '/sql/:execId/detail', component: SparkSqlPage},

  { path: PATH_clusterApp + '/longest-jobs', component: SparkAppLongestTopLevelJobExecTablePage},
  { path: PATH_clusterApp + '/longest-job/:nth', component: SparkAppNthLongestTopLevelJobExecPage},

  { path: PATH_clusterApp + '/job/:jobId', component: SparkJobSummaryPage},


];
