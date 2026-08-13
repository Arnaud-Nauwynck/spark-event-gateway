import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {DatePipe} from '@angular/common';
import {RouterLink} from '@angular/router';

import {SparkApiService} from '../../services/SparkApiService';
import {SqlExecutionPatternDTO} from '../../rest';

interface PatternFormState {
  id?: string;
  name: string;
  comment: string;
  sparkAppNamePattern: string;
  callSiteShortRegex: string;
  callSiteLongRegex: string;
  estimatedIndexInSparkApp?: number;
  estimatedIsRepeated: boolean;
  estimatedCountPerDay?: number;
  estimatedMinDurationMillis?: number;
  estimatedMaxDurationMillis?: number;
  estimatedAvgDurationMillis?: number;
  estimatedMinShuffleReadBytes?: number;
  estimatedMaxShuffleReadBytes?: number;
  estimatedAvgShuffleReadBytes?: number;
  estimatedMinShuffleWriteBytes?: number;
  estimatedMaxShuffleWriteBytes?: number;
  estimatedAvgShuffleWriteBytes?: number;
}

function emptyForm(): PatternFormState {
  return {
    id: undefined,
    name: '',
    comment: '',
    sparkAppNamePattern: '',
    callSiteShortRegex: '',
    callSiteLongRegex: '',
    estimatedIsRepeated: false,
  };
}

@Component({
  selector: 'app-sql-execution-patterns-page',
  imports: [FormsModule, DatePipe, RouterLink],
  templateUrl: './sql-execution-patterns-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SqlExecutionPatternsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly patterns = signal<SqlExecutionPatternDTO[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | undefined>(undefined);

  protected readonly form = signal<PatternFormState>(emptyForm());
  protected readonly saving = signal(false);

  protected get isEditing(): boolean {
    return !!this.form().id;
  }

  constructor() {
    this.reload();
  }

  reload() {
    this.loading.set(true);
    this.error.set(undefined);
    this.sparkApi.listSqlExecutionPatterns$().subscribe({
      next: res => {
        this.patterns.set(res);
        this.loading.set(false);
      },
      error: err => {
        this.error.set(err?.error?.message ?? err?.message ?? 'Failed to load SQL execution patterns');
        this.loading.set(false);
      },
    });
  }

  edit(pattern: SqlExecutionPatternDTO) {
    this.form.set({
      id: pattern.id,
      name: pattern.name ?? '',
      comment: pattern.comment ?? '',
      sparkAppNamePattern: pattern.sparkAppNamePattern ?? '',
      callSiteShortRegex: pattern.callSiteShortRegex ?? '',
      callSiteLongRegex: pattern.callSiteLongRegex ?? '',
      estimatedIndexInSparkApp: pattern.estimatedIndexInSparkApp,
      estimatedIsRepeated: pattern.estimatedIsRepeated ?? false,
      estimatedCountPerDay: pattern.estimatedCountPerDay,
      estimatedMinDurationMillis: pattern.estimatedMinDurationMillis,
      estimatedMaxDurationMillis: pattern.estimatedMaxDurationMillis,
      estimatedAvgDurationMillis: pattern.estimatedAvgDurationMillis,
      estimatedMinShuffleReadBytes: pattern.estimatedMinShuffleReadBytes,
      estimatedMaxShuffleReadBytes: pattern.estimatedMaxShuffleReadBytes,
      estimatedAvgShuffleReadBytes: pattern.estimatedAvgShuffleReadBytes,
      estimatedMinShuffleWriteBytes: pattern.estimatedMinShuffleWriteBytes,
      estimatedMaxShuffleWriteBytes: pattern.estimatedMaxShuffleWriteBytes,
      estimatedAvgShuffleWriteBytes: pattern.estimatedAvgShuffleWriteBytes,
    });
  }

  cancelEdit() {
    this.form.set(emptyForm());
  }

  save() {
    const f = this.form();
    if (!f.name.trim() || (!f.sparkAppNamePattern.trim() && !f.callSiteShortRegex.trim() && !f.callSiteLongRegex.trim())) {
      this.error.set('Name is required, and at least one of App Name Pattern / Short Regex / Long Regex must be set');
      return;
    }
    const req = {
      name: f.name.trim(),
      comment: f.comment.trim() || undefined,
      sparkAppNamePattern: f.sparkAppNamePattern.trim() || undefined,
      callSiteShortRegex: f.callSiteShortRegex.trim() || undefined,
      callSiteLongRegex: f.callSiteLongRegex.trim() || undefined,
      estimatedIndexInSparkApp: f.estimatedIndexInSparkApp,
      estimatedIsRepeated: f.estimatedIsRepeated,
      estimatedCountPerDay: f.estimatedCountPerDay,
      estimatedMinDurationMillis: f.estimatedMinDurationMillis,
      estimatedMaxDurationMillis: f.estimatedMaxDurationMillis,
      estimatedAvgDurationMillis: f.estimatedAvgDurationMillis,
      estimatedMinShuffleReadBytes: f.estimatedMinShuffleReadBytes,
      estimatedMaxShuffleReadBytes: f.estimatedMaxShuffleReadBytes,
      estimatedAvgShuffleReadBytes: f.estimatedAvgShuffleReadBytes,
      estimatedMinShuffleWriteBytes: f.estimatedMinShuffleWriteBytes,
      estimatedMaxShuffleWriteBytes: f.estimatedMaxShuffleWriteBytes,
      estimatedAvgShuffleWriteBytes: f.estimatedAvgShuffleWriteBytes,
    };
    this.saving.set(true);
    this.error.set(undefined);
    const req$ = f.id
      ? this.sparkApi.updateSqlExecutionPattern$(f.id, req)
      : this.sparkApi.createSqlExecutionPattern$(req);
    req$.subscribe({
      next: () => {
        this.saving.set(false);
        this.form.set(emptyForm());
        this.reload();
      },
      error: err => {
        this.saving.set(false);
        this.error.set(err?.error?.message ?? err?.message ?? 'Failed to save SQL execution pattern');
      },
    });
  }

  remove(id: string) {
    this.sparkApi.deleteSqlExecutionPattern$(id).subscribe({
      next: () => this.reload(),
      error: err => this.error.set(err?.error?.message ?? err?.message ?? 'Failed to delete SQL execution pattern'),
    });
  }

  updateForm(patch: Partial<PatternFormState>) {
    this.form.update(prev => ({...prev, ...patch}));
  }

}
