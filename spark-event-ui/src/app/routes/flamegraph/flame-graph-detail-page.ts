import {ChangeDetectionStrategy, Component, DestroyRef, inject, signal} from '@angular/core';
import {ActivatedRoute, RouterLink} from '@angular/router';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {interval} from 'rxjs';
import {switchMap} from 'rxjs/operators';

import {SparkApiService} from '../../services/SparkApiService';
import {FlameGraphDetailDTO, ThreadDumpClassificationRuleDTO} from '../../rest';
import {FlameGraphChartComponent} from '../../features/flamegraph/flame-graph-chart.component';

const AUTO_REFRESH_MILLIS = 5000;

@Component({
  selector: 'app-flame-graph-detail-page',
  imports: [RouterLink, FlameGraphChartComponent],
  templateUrl: './flame-graph-detail-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FlameGraphDetailPage {

  private readonly sparkApi = inject(SparkApiService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly name = signal<string | undefined>(undefined);
  protected readonly detail = signal<FlameGraphDetailDTO | undefined>(undefined);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | undefined>(undefined);

  protected readonly classificationRules = signal<ThreadDumpClassificationRuleDTO[]>([]);

  constructor(activatedRoute: ActivatedRoute) {
    activatedRoute.params.subscribe(params => {
      this.name.set(params['name']);
      this.detail.set(undefined);
      this.error.set(undefined);
      if (params['name']) {
        this.load();
      }
    });

    this.sparkApi.listThreadDumpClassifications$().subscribe({
      next: rules => this.classificationRules.set(rules),
      error: () => this.classificationRules.set([]),
    });

    interval(AUTO_REFRESH_MILLIS).pipe(
      takeUntilDestroyed(this.destroyRef),
      switchMap(() => {
        const n = this.name();
        if (n && this.detail()?.summary?.status === 'RUNNING') {
          return this.sparkApi.getFlameGraphDetail$(n);
        }
        return [];
      }),
    ).subscribe(detail => {
      if (detail) this.detail.set(detail);
    });
  }

  reload() {
    this.load();
  }

  private load() {
    const n = this.name();
    if (!n) return;
    this.loading.set(true);
    this.error.set(undefined);
    this.sparkApi.getFlameGraphDetail$(n).subscribe({
      next: res => {
        this.detail.set(res);
        this.loading.set(false);
      },
      error: err => {
        this.error.set(err?.error?.message ?? err?.message ?? 'Failed to load flame graph');
        this.loading.set(false);
      },
    });
  }

  start() {
    const n = this.name();
    if (!n) return;
    this.sparkApi.startFlameGraph$(n).subscribe(() => this.load());
  }

  suspend() {
    const n = this.name();
    if (!n) return;
    this.sparkApi.suspendFlameGraph$(n).subscribe(() => this.load());
  }

}
