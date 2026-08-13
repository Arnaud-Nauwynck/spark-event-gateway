import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {FormsModule} from '@angular/forms';

import {SparkApiService} from '../../services/SparkApiService';
import {SparkAppNamePatternDTO} from '../../rest';
import {SparkAppNamePatternsTableComponent} from '../../features/sparkapp-name-pattern/spark-app-name-patterns-table.component';

function toIsoDate(d: Date): string {
  return d.toISOString().substring(0, 10);
}

@Component({
  selector: 'app-spark-app-name-patterns-page',
  imports: [FormsModule, SparkAppNamePatternsTableComponent],
  templateUrl: './spark-app-name-patterns-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SparkAppNamePatternsPage {

  private sparkApi = inject(SparkApiService);

  clusterName = signal('');

  fromDay = signal(toIsoDate(new Date(Date.now() - 7 * 24 * 3600 * 1000)));
  toDay = signal(toIsoDate(new Date()));

  expanded = signal(false);

  patterns = signal<SparkAppNamePatternDTO[]>([]);
  loading = signal(false);

  constructor() {
    const activatedRoute = inject(ActivatedRoute);
    activatedRoute.params.subscribe(params => {
      const clusterName = params['clusterName'];
      if (clusterName) {
        this.clusterName.set(clusterName);
        this.search();
      }
    });
  }

  search() {
    const clusterName = this.clusterName();
    if (!clusterName) {
      return;
    }
    this.loading.set(true);
    this.sparkApi.clusterSparkAppNamePatternsInRange$(clusterName, this.fromDay(), this.toDay())
      .subscribe({
        next: res => {
          this.patterns.set(res);
          this.loading.set(false);
        },
        error: () => this.loading.set(false),
      });
  }

}
