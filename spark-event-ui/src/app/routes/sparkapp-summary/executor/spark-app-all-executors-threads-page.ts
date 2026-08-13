import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {forkJoin} from 'rxjs';

import {SparkApiService} from '../../../services/SparkApiService';
import {SparkAppKey} from '../../../model/SparkAppKey';
import {ExecutorThreadsDumpDTO, ThreadDumpClassificationRuleDTO} from '../../../rest';
import {AppBreadcrumbComponent} from '../../../shared/app-breadcrumb.component';
import {ThreadDumpComponent} from '../../../features/sparkapp-summary/executor/thread-dump.component';


@Component({
  selector: 'app-spark-app-all-executors-threads-page',
  imports: [
    AppBreadcrumbComponent,
    ThreadDumpComponent,
  ],
  templateUrl: './spark-app-all-executors-threads-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SparkAppAllExecutorsThreadsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly sparkAppKey = signal<SparkAppKey | undefined>(undefined);

  protected readonly executorDumps = signal<ExecutorThreadsDumpDTO[]>([]);
  /** executorId -> (threadId -> matched classification rule, if any). */
  protected readonly classificationsByExecutor = signal<Map<string, Map<number, ThreadDumpClassificationRuleDTO | undefined>>>(new Map());
  protected readonly loading = signal(false);
  protected readonly error = signal<string | undefined>(undefined);

  constructor(activatedRoute: ActivatedRoute) {
    activatedRoute.params.subscribe(params => {
      const key = SparkAppKey.fromRouteParams(params);
      this.sparkAppKey.set(key);
      this.executorDumps.set([]);
      this.classificationsByExecutor.set(new Map());
      this.error.set(undefined);
      if (key.isValid) {
        this.load();
      }
    });
  }

  reload() {
    this.load();
  }

  protected classificationsFor(executorId: string | undefined): Map<number, ThreadDumpClassificationRuleDTO | undefined> {
    return (executorId && this.classificationsByExecutor().get(executorId)) || new Map();
  }

  private load() {
    const key = this.sparkAppKey();
    if (!key || !key.isValid) {
      return;
    }
    this.loading.set(true);
    this.error.set(undefined);
    this.sparkApi.allExecutorsThreadsDump$(key).subscribe({
      next: res => {
        this.executorDumps.set(res);
        this.loading.set(false);
        this.loadClassifications(res);
      },
      error: err => {
        this.error.set(err?.message ?? 'Failed to load thread dumps');
        this.loading.set(false);
      },
    });
  }

  private loadClassifications(executorDumps: ExecutorThreadsDumpDTO[]) {
    const withThreads = executorDumps.filter(d => (d.threads?.length ?? 0) > 0);
    if (withThreads.length === 0) {
      this.classificationsByExecutor.set(new Map());
      return;
    }
    forkJoin(
      withThreads.map(d => this.sparkApi.classifyThreadDumps$(d.threads ?? []))
    ).subscribe({
      next: results => {
        const byExecutor = new Map<string, Map<number, ThreadDumpClassificationRuleDTO | undefined>>();
        withThreads.forEach((dump, i) => {
          const map = new Map<number, ThreadDumpClassificationRuleDTO | undefined>();
          for (const m of results[i]) {
            if (m.threadId !== undefined) map.set(m.threadId, m.matchedRule);
          }
          if (dump.executorId) byExecutor.set(dump.executorId, map);
        });
        this.classificationsByExecutor.set(byExecutor);
      },
      error: () => this.classificationsByExecutor.set(new Map()),
    });
  }

}
