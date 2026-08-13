import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';

import {SparkApiService} from '../../../services/SparkApiService';
import {SparkAppKey} from '../../../model/SparkAppKey';
import {ThreadDumpDTO} from '../../../rest';
import {AppBreadcrumbComponent} from '../../../shared/app-breadcrumb.component';
import {ThreadDumpComponent} from '../../../features/sparkapp-summary/executor/thread-dump.component';


@Component({
  selector: 'app-spark-app-executor-threads-page',
  imports: [
    AppBreadcrumbComponent,
    ThreadDumpComponent,
  ],
  templateUrl: './spark-app-executor-threads-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SparkAppExecutorThreadsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly sparkAppKey = signal<SparkAppKey | undefined>(undefined);
  protected readonly executorId = signal<string | undefined>(undefined);

  protected readonly threads = signal<ThreadDumpDTO[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | undefined>(undefined);

  constructor(activatedRoute: ActivatedRoute) {
    activatedRoute.params.subscribe(params => {
      const key = SparkAppKey.fromRouteParams(params);
      this.sparkAppKey.set(key);
      this.executorId.set(params['executorId']);
      this.threads.set([]);
      this.error.set(undefined);
      if (key.isValid && params['executorId']) {
        this.load();
      }
    });
  }

  reload() {
    this.load();
  }

  private load() {
    const key = this.sparkAppKey();
    const executorId = this.executorId();
    if (!key || !key.isValid || !executorId) {
      return;
    }
    this.loading.set(true);
    this.error.set(undefined);
    this.sparkApi.executorThreadsDump$(key, executorId).subscribe({
      next: res => {
        this.threads.set(res.threads ?? []);
        this.loading.set(false);
      },
      error: err => {
        this.error.set(err?.message ?? 'Failed to load thread dump');
        this.loading.set(false);
      },
    });
  }

}
