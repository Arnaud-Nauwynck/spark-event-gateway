import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {FormsModule} from '@angular/forms';

import {SparkApiService} from '../../services/SparkApiService';
import {K8sPodFilterDTO, K8sPodSummaryDTO} from '../../rest';
import {K8sPodsTableComponent} from '../../features/k8s-pod/k8s-pods-table.component';


@Component({
  selector: 'app-spark-cluster-pods-page',
  imports: [FormsModule, K8sPodsTableComponent],
  templateUrl: './spark-cluster-pods-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SparkClusterPodsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly clusterName = signal('');
  protected readonly podNameContains = signal('');
  protected readonly nodeNameContains = signal('');
  protected readonly sparkAppNameContains = signal('');
  protected readonly phase = signal('');
  protected readonly onlyUnhealthy = signal(false);

  protected readonly pods = signal<K8sPodSummaryDTO[]>([]);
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
    const filter: K8sPodFilterDTO = {
      podNameContains: this.podNameContains() || undefined,
      nodeNameContains: this.nodeNameContains() || undefined,
      sparkAppNameContains: this.sparkAppNameContains() || undefined,
      phase: this.phase() || undefined,
      onlyUnhealthy: this.onlyUnhealthy() || undefined,
    };
    this.loading.set(true);
    this.sparkApi.searchClusterK8sPods$(clusterName, filter).subscribe({
      next: res => {
        this.pods.set(res);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

}
