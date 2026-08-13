import {ChangeDetectionStrategy, Component, effect, inject, input, model, output} from '@angular/core';
import {FormBuilder, ReactiveFormsModule, Validators} from '@angular/forms';
import {Dialog} from 'primeng/dialog';
import {Select} from 'primeng/select';
import {InputText} from 'primeng/inputtext';
import {Textarea} from 'primeng/textarea';
import {Button} from 'primeng/button';

import {SparkAppCommentDTO, SparkAppCommentCreateDTO} from '../../../rest';
import {SparkApiService} from '../../../services/SparkApiService';
import {SparkAppKey} from '../../../model/SparkAppKey';

@Component({
  selector: 'app-spark-app-comment-dialog',
  imports: [ReactiveFormsModule, Dialog, Select, InputText, Textarea, Button],
  templateUrl: './spark-app-comment-dialog.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class SparkAppCommentDialogComponent {

  private readonly sparkApi = inject(SparkApiService);
  private readonly fb = inject(FormBuilder);

  sparkAppKey = input.required<SparkAppKey>();
  editingComment = input<SparkAppCommentDTO | undefined>(undefined);

  visible = model<boolean>(false);

  saved = output<SparkAppCommentDTO>();

  readonly severities: SparkAppCommentDTO.SeverityEnum[] = ['INFO', 'WARNING', 'ERROR', 'CRITICAL'];

  readonly form = this.fb.nonNullable.group({
    text: ['', Validators.required],
    category: ['', Validators.required],
    severity: ['INFO' as SparkAppCommentDTO.SeverityEnum, Validators.required],
    author: ['', Validators.required]
  });

  constructor() {
    effect(() => {
      const comment = this.editingComment();
      if (comment) {
        this.form.setValue({
          text: comment.text ?? '',
          category: comment.category ?? '',
          severity: comment.severity ?? 'INFO',
          author: comment.author ?? ''
        });
      } else {
        this.form.reset({text: '', category: '', severity: 'INFO', author: ''});
      }
    });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const req: SparkAppCommentCreateDTO = this.form.getRawValue();
    const comment = this.editingComment();
    const save$ = comment
      ? this.sparkApi.updateComment$(this.sparkAppKey(), comment.id!, req)
      : this.sparkApi.addComment$(this.sparkAppKey(), req);
    save$.subscribe(saved => {
      this.saved.emit(saved);
      this.visible.set(false);
    });
  }

  cancel(): void {
    this.visible.set(false);
  }
}
