import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {FormsModule} from '@angular/forms';

import {SparkApiService} from '../../services/SparkApiService';
import {K8sNodeFilterDTO, K8sNodeSummaryDTO} from '../../rest';
import {K8sNodesTableComponent} from '../../features/k8s-node/k8s-nodes-table.component';


@Component({
  selector: 'app-spark-cluster-nodes-page',
  imports: [FormsModule, K8sNodesTableComponent],
  templateUrl: './spark-cluster-nodes-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SparkClusterNodesPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly clusterName = signal('');
  protected readonly nodeNameContains = signal('');
  protected readonly onlyUnhealthy = signal(false);

  protected readonly nodes = signal<K8sNodeSummaryDTO[]>([]);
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
    const filter: K8sNodeFilterDTO = {
      nodeNameContains: this.nodeNameContains() || undefined,
      onlyUnhealthy: this.onlyUnhealthy() || undefined,
    };
    this.loading.set(true);
    this.sparkApi.searchClusterK8sNodes$(clusterName, filter).subscribe({
      next: res => {
        this.nodes.set(res);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

}
