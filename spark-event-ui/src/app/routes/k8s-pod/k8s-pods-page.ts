import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {FormsModule} from '@angular/forms';

import {SparkApiService} from '../../services/SparkApiService';
import {SparkCluster} from '../../model/summary/SparkCluster';
import {K8sPodFilterDTO, K8sPodSummaryDTO} from '../../rest';
import {K8sPodsTableComponent} from '../../features/k8s-pod/k8s-pods-table.component';


@Component({
  selector: 'app-k8s-pods-page',
  imports: [FormsModule, K8sPodsTableComponent],
  templateUrl: './k8s-pods-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class K8sPodsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly clusterName = signal('');
  protected readonly podNameContains = signal('');
  protected readonly nodeNameContains = signal('');
  protected readonly sparkAppNameContains = signal('');
  protected readonly phase = signal('');
  protected readonly onlyUnhealthy = signal(false);

  protected readonly clusters = signal<SparkCluster[]>([]);
  protected readonly pods = signal<K8sPodSummaryDTO[]>([]);
  protected readonly loading = signal(false);

  constructor(activatedRoute: ActivatedRoute) {
    this.sparkApi.sparkClusters$().subscribe(res => this.clusters.set(res));

    activatedRoute.queryParams.subscribe(queryParams => {
      this.clusterName.set(queryParams['clusterName'] ?? '');
      this.search();
    });
  }

  search() {
    const filter: K8sPodFilterDTO = {
      podNameContains: this.podNameContains() || undefined,
      nodeNameContains: this.nodeNameContains() || undefined,
      sparkAppNameContains: this.sparkAppNameContains() || undefined,
      phase: this.phase() || undefined,
      onlyUnhealthy: this.onlyUnhealthy() || undefined,
    };
    this.loading.set(true);
    this.sparkApi.searchK8sPods$(filter, this.clusterName() || undefined).subscribe({
      next: res => {
        this.pods.set(res);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

}
