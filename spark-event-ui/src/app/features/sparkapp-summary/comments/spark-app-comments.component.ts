import {ChangeDetectionStrategy, Component, inject, input, signal} from '@angular/core';
import {DatePipe} from '@angular/common';
import {Button} from 'primeng/button';

import {SparkAppCommentDTO} from '../../../rest';
import {SparkApiService} from '../../../services/SparkApiService';
import {SparkAppKey} from '../../../model/SparkAppKey';
import {SparkAppCommentDialogComponent} from './spark-app-comment-dialog.component';

@Component({
  selector: 'app-spark-app-comments',
  imports: [DatePipe, Button, SparkAppCommentDialogComponent],
  templateUrl: './spark-app-comments.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class SparkAppCommentsComponent {

  private readonly sparkApi = inject(SparkApiService);

  sparkAppKey = input.required<SparkAppKey>();
  comments = input<SparkAppCommentDTO[]>([]);

  protected dialogVisible = signal(false);
  protected editingComment = signal<SparkAppCommentDTO | undefined>(undefined);

  protected openAddDialog(): void {
    this.editingComment.set(undefined);
    this.dialogVisible.set(true);
  }

  protected openEditDialog(comment: SparkAppCommentDTO): void {
    this.editingComment.set(comment);
    this.dialogVisible.set(true);
  }

  protected deleteComment(comment: SparkAppCommentDTO): void {
    if (!confirm('Delete this comment?')) {
      return;
    }
    this.sparkApi.deleteComment$(this.sparkAppKey(), comment.id!).subscribe();
  }

  protected severityClass(severity: SparkAppCommentDTO.SeverityEnum | undefined): string {
    switch (severity) {
      case 'CRITICAL': return 'badge bg-danger';
      case 'ERROR': return 'badge bg-danger';
      case 'WARNING': return 'badge bg-warning text-dark';
      default: return 'badge bg-info text-dark';
    }
  }
}
