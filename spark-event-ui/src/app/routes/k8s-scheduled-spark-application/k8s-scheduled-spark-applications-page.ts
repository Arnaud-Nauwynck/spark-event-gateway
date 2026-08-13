import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {FormsModule} from '@angular/forms';

import {SparkApiService} from '../../services/SparkApiService';
import {SparkCluster} from '../../model/summary/SparkCluster';
import {K8sScheduledSparkApplicationFilterDTO, K8sScheduledSparkApplicationSummaryDTO} from '../../rest';
import {K8sScheduledSparkApplicationsTableComponent} from '../../features/k8s-scheduled-spark-application/k8s-scheduled-spark-applications-table.component';


@Component({
  selector: 'app-k8s-scheduled-spark-applications-page',
  imports: [FormsModule, K8sScheduledSparkApplicationsTableComponent],
  templateUrl: './k8s-scheduled-spark-applications-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class K8sScheduledSparkApplicationsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly clusterName = signal('');
  protected readonly nameContains = signal('');
  protected readonly suspend = signal('');

  protected readonly clusters = signal<SparkCluster[]>([]);
  protected readonly scheduledApps = signal<K8sScheduledSparkApplicationSummaryDTO[]>([]);
  protected readonly loading = signal(false);

  constructor(activatedRoute: ActivatedRoute) {
    this.sparkApi.sparkClusters$().subscribe(res => this.clusters.set(res));

    activatedRoute.queryParams.subscribe(queryParams => {
      this.clusterName.set(queryParams['clusterName'] ?? '');
      this.search();
    });
  }

  search() {
    const filter: K8sScheduledSparkApplicationFilterDTO = {
      nameContains: this.nameContains() || undefined,
      suspend: this.suspend() === '' ? undefined : this.suspend() === 'true',
    };
    this.loading.set(true);
    this.sparkApi.searchK8sScheduledSparkApplications$(filter, this.clusterName() || undefined).subscribe({
      next: res => {
        this.scheduledApps.set(res);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

}
