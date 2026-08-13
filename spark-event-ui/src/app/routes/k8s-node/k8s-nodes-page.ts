import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {FormsModule} from '@angular/forms';

import {SparkApiService} from '../../services/SparkApiService';
import {SparkCluster} from '../../model/summary/SparkCluster';
import {K8sNodeFilterDTO, K8sNodeSummaryDTO} from '../../rest';
import {K8sNodesTableComponent} from '../../features/k8s-node/k8s-nodes-table.component';


@Component({
  selector: 'app-k8s-nodes-page',
  imports: [FormsModule, K8sNodesTableComponent],
  templateUrl: './k8s-nodes-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class K8sNodesPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly clusterName = signal('');
  protected readonly nodeNameContains = signal('');
  protected readonly onlyUnhealthy = signal(false);

  protected readonly clusters = signal<SparkCluster[]>([]);
  protected readonly nodes = signal<K8sNodeSummaryDTO[]>([]);
  protected readonly loading = signal(false);

  constructor(activatedRoute: ActivatedRoute) {
    this.sparkApi.sparkClusters$().subscribe(res => this.clusters.set(res));

    activatedRoute.queryParams.subscribe(queryParams => {
      this.clusterName.set(queryParams['clusterName'] ?? '');
      this.search();
    });
  }

  search() {
    const filter: K8sNodeFilterDTO = {
      nodeNameContains: this.nodeNameContains() || undefined,
      onlyUnhealthy: this.onlyUnhealthy() || undefined,
    };
    this.loading.set(true);
    this.sparkApi.searchK8sNodes$(filter, this.clusterName() || undefined).subscribe({
      next: res => {
        this.nodes.set(res);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

}
