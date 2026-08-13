import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {DatePipe} from '@angular/common';

import {SparkApiService} from '../../services/SparkApiService';
import {ThreadDumpClassificationRuleDTO} from '../../rest';

interface RuleFormState {
  id?: string;
  name: string;
  threadNameRegex: string;
  stackTraceRegex: string;
  comment: string;
  idle: boolean;
}

function emptyForm(): RuleFormState {
  return {id: undefined, name: '', threadNameRegex: '', stackTraceRegex: '', comment: '', idle: false};
}

@Component({
  selector: 'app-thread-dump-classifications-page',
  imports: [FormsModule, DatePipe],
  templateUrl: './thread-dump-classifications-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ThreadDumpClassificationsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly rules = signal<ThreadDumpClassificationRuleDTO[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | undefined>(undefined);

  protected readonly form = signal<RuleFormState>(emptyForm());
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
    this.sparkApi.listThreadDumpClassifications$().subscribe({
      next: res => {
        this.rules.set(res);
        this.loading.set(false);
      },
      error: err => {
        this.error.set(err?.error?.message ?? err?.message ?? 'Failed to load classification rules');
        this.loading.set(false);
      },
    });
  }

  edit(rule: ThreadDumpClassificationRuleDTO) {
    this.form.set({
      id: rule.id,
      name: rule.name ?? '',
      threadNameRegex: rule.threadNameRegex ?? '',
      stackTraceRegex: rule.stackTraceRegex ?? '',
      comment: rule.comment ?? '',
      idle: rule.idle ?? false,
    });
  }

  cancelEdit() {
    this.form.set(emptyForm());
  }

  save() {
    const f = this.form();
    if (!f.name.trim() || (!f.threadNameRegex.trim() && !f.stackTraceRegex.trim())) {
      this.error.set('Name is required, and at least one of Thread Name Regex / Stack Trace Regex must be set');
      return;
    }
    const req = {
      name: f.name.trim(),
      threadNameRegex: f.threadNameRegex.trim() || undefined,
      stackTraceRegex: f.stackTraceRegex.trim() || undefined,
      comment: f.comment.trim() || undefined,
      idle: f.idle,
    };
    this.saving.set(true);
    this.error.set(undefined);
    const req$ = f.id
      ? this.sparkApi.updateThreadDumpClassification$(f.id, req)
      : this.sparkApi.createThreadDumpClassification$(req);
    req$.subscribe({
      next: () => {
        this.saving.set(false);
        this.form.set(emptyForm());
        this.reload();
      },
      error: err => {
        this.saving.set(false);
        this.error.set(err?.error?.message ?? err?.message ?? 'Failed to save classification rule');
      },
    });
  }

  remove(id: string) {
    this.sparkApi.deleteThreadDumpClassification$(id).subscribe({
      next: () => this.reload(),
      error: err => this.error.set(err?.error?.message ?? err?.message ?? 'Failed to delete classification rule'),
    });
  }

  updateForm(patch: Partial<RuleFormState>) {
    this.form.update(prev => ({...prev, ...patch}));
  }

}
