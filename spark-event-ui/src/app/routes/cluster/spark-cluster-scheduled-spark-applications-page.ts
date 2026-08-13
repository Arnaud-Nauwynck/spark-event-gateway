import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {FormsModule} from '@angular/forms';

import {SparkApiService} from '../../services/SparkApiService';
import {K8sScheduledSparkApplicationFilterDTO, K8sScheduledSparkApplicationSummaryDTO} from '../../rest';
import {K8sScheduledSparkApplicationsTableComponent} from '../../features/k8s-scheduled-spark-application/k8s-scheduled-spark-applications-table.component';


@Component({
  selector: 'app-spark-cluster-scheduled-spark-applications-page',
  imports: [FormsModule, K8sScheduledSparkApplicationsTableComponent],
  templateUrl: './spark-cluster-scheduled-spark-applications-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SparkClusterScheduledSparkApplicationsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly clusterName = signal('');
  protected readonly nameContains = signal('');
  protected readonly suspend = signal('');

  protected readonly scheduledApps = signal<K8sScheduledSparkApplicationSummaryDTO[]>([]);
  protected readonly loading = signal(false);

  constructor(activatedRoute: ActivatedRoute) {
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
    const filter: K8sScheduledSparkApplicationFilterDTO = {
      nameContains: this.nameContains() || undefined,
      suspend: this.suspend() === '' ? undefined : this.suspend() === 'true',
    };
    this.loading.set(true);
    this.sparkApi.searchClusterK8sScheduledSparkApplications$(clusterName, filter).subscribe({
      next: res => {
        this.scheduledApps.set(res);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

}
