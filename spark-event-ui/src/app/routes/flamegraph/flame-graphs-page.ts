import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {DatePipe} from '@angular/common';
import {FormsModule} from '@angular/forms';
import {RouterLink} from '@angular/router';

import {SparkApiService} from '../../services/SparkApiService';
import {FlameGraphSummaryDTO} from '../../rest';

@Component({
  selector: 'app-flame-graphs-page',
  imports: [FormsModule, RouterLink, DatePipe],
  templateUrl: './flame-graphs-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FlameGraphsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly flameGraphs = signal<FlameGraphSummaryDTO[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | undefined>(undefined);

  protected readonly newName = signal('');
  protected readonly newClusterName = signal('');
  protected readonly newSparkAppName = signal('');
  protected readonly newPollIntervalMillis = signal(5000);
  protected readonly creating = signal(false);

  constructor() {
    this.reload();
  }

  reload() {
    this.loading.set(true);
    this.error.set(undefined);
    this.sparkApi.listFlameGraphs$().subscribe({
      next: res => {
        this.flameGraphs.set(res);
        this.loading.set(false);
      },
      error: err => {
        this.error.set(err?.error?.message ?? err?.message ?? 'Failed to load flame graphs');
        this.loading.set(false);
      },
    });
  }

  create() {
    const name = this.newName().trim();
    const clusterName = this.newClusterName().trim();
    const sparkAppName = this.newSparkAppName().trim();
    if (!name || !clusterName || !sparkAppName) {
      return;
    }
    this.creating.set(true);
    this.sparkApi.createFlameGraph$({
      name,
      clusterName,
      sparkAppName,
      pollIntervalMillis: this.newPollIntervalMillis(),
    }).subscribe({
      next: () => {
        this.creating.set(false);
        this.newName.set('');
        this.newClusterName.set('');
        this.newSparkAppName.set('');
        this.reload();
      },
      error: err => {
        this.creating.set(false);
        this.error.set(err?.error?.message ?? err?.message ?? 'Failed to create flame graph');
      },
    });
  }

  start(name: string, event: Event) {
    event.stopPropagation();
    event.preventDefault();
    this.sparkApi.startFlameGraph$(name).subscribe(() => this.reload());
  }

  suspend(name: string, event: Event) {
    event.stopPropagation();
    event.preventDefault();
    this.sparkApi.suspendFlameGraph$(name).subscribe(() => this.reload());
  }

  remove(name: string, event: Event) {
    event.stopPropagation();
    event.preventDefault();
    this.sparkApi.deleteFlameGraph$(name).subscribe(() => this.reload());
  }

}
