import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {FormsModule} from '@angular/forms';

import {SparkApiService} from '../../../services/SparkApiService';
import {SparkAppKey} from '../../../model/SparkAppKey';
import {K8sPodEventFilterDTO, K8sPodEventSummaryDTO} from '../../../rest';
import {AppBreadcrumbComponent} from '../../../shared/app-breadcrumb.component';
import {K8sPodEventsTableComponent} from '../../../features/sparkapp-summary/sparkapp-summary/k8s-pod-events-table.component';


@Component({
  selector: 'app-spark-app-k8s-pod-events-page',
  imports: [
    FormsModule,
    AppBreadcrumbComponent,
    K8sPodEventsTableComponent,
  ],
  templateUrl: './spark-app-k8s-pod-events-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SparkAppK8sPodEventsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly sparkAppKey = signal<SparkAppKey | undefined>(undefined);

  protected readonly type = signal('');
  protected readonly reasonContains = signal('');
  protected readonly podNameContains = signal('');
  protected readonly messageContains = signal('');
  protected readonly limit = signal(200);

  protected readonly events = signal<K8sPodEventSummaryDTO[]>([]);
  protected readonly loading = signal(false);

  constructor(activatedRoute: ActivatedRoute) {
    activatedRoute.params.subscribe(params => {
      const key = SparkAppKey.fromRouteParams(params);
      this.sparkAppKey.set(key);
      this.events.set([]);
      if (key.isValid) {
        this.search();
      }
    });
  }

  search() {
    const key = this.sparkAppKey();
    if (!key || !key.isValid) {
      return;
    }
    const filter: K8sPodEventFilterDTO = {
      type: this.type() || undefined,
      reasonContains: this.reasonContains() || undefined,
      podNameContains: this.podNameContains() || undefined,
      messageContains: this.messageContains() || undefined,
      limit: this.limit() || undefined,
    };
    this.loading.set(true);
    this.sparkApi.searchK8sPodEvents$(key, filter).subscribe({
      next: res => {
        this.events.set(res);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

}
