import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';

import {SparkApiService} from '../../../services/SparkApiService';
import {SparkAppKey} from '../../../model/SparkAppKey';
import {ExecutorThreadsDumpDTO} from '../../../rest';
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
  protected readonly loading = signal(false);
  protected readonly error = signal<string | undefined>(undefined);

  constructor(activatedRoute: ActivatedRoute) {
    activatedRoute.params.subscribe(params => {
      const key = SparkAppKey.fromRouteParams(params);
      this.sparkAppKey.set(key);
      this.executorDumps.set([]);
      this.error.set(undefined);
      if (key.isValid) {
        this.load();
      }
    });
  }

  reload() {
    this.load();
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
      },
      error: err => {
        this.error.set(err?.message ?? 'Failed to load thread dumps');
        this.loading.set(false);
      },
    });
  }

}
