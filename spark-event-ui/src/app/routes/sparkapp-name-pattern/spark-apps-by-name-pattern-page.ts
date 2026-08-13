import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {FormsModule} from '@angular/forms';

import {SparkApiService} from '../../services/SparkApiService';
import {SparkAppSummary} from '../../model/summary/SparkAppSummary';
import {SparkGlobalSettingsService} from '../../services/SparkGlobalSettingsService';
import {SparkAppSummaryTableComponent} from '../../features/sparkapp-summary/sparkapp-summary/spark-app-summary-table.component';

function toIsoDate(d: Date): string {
  return d.toISOString().substring(0, 10);
}

@Component({
  selector: 'app-spark-apps-by-name-pattern-page',
  imports: [FormsModule, SparkAppSummaryTableComponent],
  templateUrl: './spark-apps-by-name-pattern-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SparkAppsByNamePatternPage {

  private sparkApi = inject(SparkApiService);
  private globalSettings = inject(SparkGlobalSettingsService);

  clusterName = signal('');
  pattern = signal('');

  fromDay = signal(toIsoDate(new Date(Date.now() - 7 * 24 * 3600 * 1000)));
  toDay = signal(toIsoDate(new Date()));

  sparkAppSummaries = signal<SparkAppSummary[]>([]);
  loading = signal(false);

  get sparkAppSummaryFilter() { return this.globalSettings.sparkAppSummaryFilter; }

  constructor() {
    const activatedRoute = inject(ActivatedRoute);
    activatedRoute.params.subscribe(params => {
      const clusterName = params['clusterName'];
      if (clusterName) {
        this.clusterName.set(clusterName);
      }
    });
    activatedRoute.queryParams.subscribe(queryParams => {
      const pattern = queryParams['pattern'];
      if (pattern) {
        this.pattern.set(pattern);
      }
      if (queryParams['fromDay']) {
        this.fromDay.set(queryParams['fromDay']);
      }
      if (queryParams['toDay']) {
        this.toDay.set(queryParams['toDay']);
      }
      if (this.clusterName() && this.pattern()) {
        this.search();
      }
    });
  }

  search() {
    const clusterName = this.clusterName();
    const pattern = this.pattern();
    if (!clusterName || !pattern) {
      return;
    }
    this.loading.set(true);
    this.sparkApi.clusterSparkAppSummariesByNamePattern$(clusterName, pattern, this.fromDay(), this.toDay())
      .subscribe({
        next: res => {
          this.sparkAppSummaries.set(res);
          this.loading.set(false);
        },
        error: () => this.loading.set(false),
      });
  }

}
