import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {DatePipe} from '@angular/common';

import {SparkApiService} from '../../services/SparkApiService';
import {K8sEventPatternDTO} from '../../rest';

interface PatternFormState {
  id?: string;
  name: string;
  typeRegex: string;
  reasonRegex: string;
  messageRegex: string;
  involvedObjectKindRegex: string;
  involvedObjectNameRegex: string;
  labelKeyRegex: string;
  labelValueRegex: string;
  userComment: string;
  userCategory: string;
  userSeverity: string;
  canIgnoreEvent: boolean;
}

function emptyForm(): PatternFormState {
  return {
    id: undefined,
    name: '',
    typeRegex: '',
    reasonRegex: '',
    messageRegex: '',
    involvedObjectKindRegex: '',
    involvedObjectNameRegex: '',
    labelKeyRegex: '',
    labelValueRegex: '',
    userComment: '',
    userCategory: '',
    userSeverity: '',
    canIgnoreEvent: false,
  };
}

@Component({
  selector: 'app-k8s-event-patterns-page',
  imports: [FormsModule, DatePipe],
  templateUrl: './k8s-event-patterns-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class K8sEventPatternsPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly patterns = signal<K8sEventPatternDTO[]>([]);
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
    this.sparkApi.listK8sEventPatterns$().subscribe({
      next: res => {
        this.patterns.set(res);
        this.loading.set(false);
      },
      error: err => {
        this.error.set(err?.error?.message ?? err?.message ?? 'Failed to load event patterns');
        this.loading.set(false);
      },
    });
  }

  edit(pattern: K8sEventPatternDTO) {
    this.form.set({
      id: pattern.id,
      name: pattern.name ?? '',
      typeRegex: pattern.typeRegex ?? '',
      reasonRegex: pattern.reasonRegex ?? '',
      messageRegex: pattern.messageRegex ?? '',
      involvedObjectKindRegex: pattern.involvedObjectKindRegex ?? '',
      involvedObjectNameRegex: pattern.involvedObjectNameRegex ?? '',
      labelKeyRegex: pattern.labelKeyRegex ?? '',
      labelValueRegex: pattern.labelValueRegex ?? '',
      userComment: pattern.userComment ?? '',
      userCategory: pattern.userCategory ?? '',
      userSeverity: pattern.userSeverity ?? '',
      canIgnoreEvent: pattern.canIgnoreEvent ?? false,
    });
  }

  cancelEdit() {
    this.form.set(emptyForm());
  }

  save() {
    const f = this.form();
    const hasCriterion = f.typeRegex.trim() || f.reasonRegex.trim() || f.messageRegex.trim()
      || f.involvedObjectKindRegex.trim() || f.involvedObjectNameRegex.trim()
      || f.labelKeyRegex.trim() || f.labelValueRegex.trim();
    if (!f.name.trim() || !hasCriterion) {
      this.error.set('Name is required, and at least one match criterion must be set');
      return;
    }
    const req = {
      name: f.name.trim(),
      typeRegex: f.typeRegex.trim() || undefined,
      reasonRegex: f.reasonRegex.trim() || undefined,
      messageRegex: f.messageRegex.trim() || undefined,
      involvedObjectKindRegex: f.involvedObjectKindRegex.trim() || undefined,
      involvedObjectNameRegex: f.involvedObjectNameRegex.trim() || undefined,
      labelKeyRegex: f.labelKeyRegex.trim() || undefined,
      labelValueRegex: f.labelValueRegex.trim() || undefined,
      userComment: f.userComment.trim() || undefined,
      userCategory: f.userCategory.trim() || undefined,
      userSeverity: f.userSeverity.trim() || undefined,
      canIgnoreEvent: f.canIgnoreEvent,
    };
    this.saving.set(true);
    this.error.set(undefined);
    const req$ = f.id
      ? this.sparkApi.updateK8sEventPattern$(f.id, req)
      : this.sparkApi.createK8sEventPattern$(req);
    req$.subscribe({
      next: () => {
        this.saving.set(false);
        this.form.set(emptyForm());
        this.reload();
      },
      error: err => {
        this.saving.set(false);
        this.error.set(err?.error?.message ?? err?.message ?? 'Failed to save event pattern');
      },
    });
  }

  remove(id: string) {
    this.sparkApi.deleteK8sEventPattern$(id).subscribe({
      next: () => this.reload(),
      error: err => this.error.set(err?.error?.message ?? err?.message ?? 'Failed to delete event pattern'),
    });
  }

  updateForm(patch: Partial<PatternFormState>) {
    this.form.update(prev => ({...prev, ...patch}));
  }

}
