import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute, RouterLink} from '@angular/router';

import {SparkApiService} from '../../../services/SparkApiService';
import {SparkAppSummary} from '../../../model/summary/SparkAppSummary';
import {SparkAppKey} from '../../../model/SparkAppKey';
import {AppBreadcrumbComponent} from '../../../shared/app-breadcrumb.component';
import {ExecutorsTimelineComponent} from '../../../features/sparkapp-summary/executor/executors-timeline.component';


@Component({
  selector: 'app-spark-app-executors-page',
  imports: [
    RouterLink,
    AppBreadcrumbComponent,
    ExecutorsTimelineComponent,
  ],
  templateUrl: './spark-app-executors-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SparkAppExecutorsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly sparkAppKey = signal<SparkAppKey | undefined>(undefined);
  protected readonly sparkAppSummary = signal<SparkAppSummary | undefined>(undefined);

  constructor(activatedRoute: ActivatedRoute) {
    activatedRoute.params.subscribe(params => {
      const key = SparkAppKey.fromRouteParams(params);
      this.sparkAppKey.set(key);
      this.sparkAppSummary.set(undefined);
      if (key.isValid) {
        this.sparkApi.sparkAppSummary$(key).subscribe(res => {
          this.sparkAppSummary.set(res);
        });
      }
    });
  }

}
