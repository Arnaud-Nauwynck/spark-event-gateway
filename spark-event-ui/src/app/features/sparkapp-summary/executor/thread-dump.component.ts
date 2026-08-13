import {ChangeDetectionStrategy, Component, computed, input, signal} from '@angular/core';

import {ThreadDumpClassificationRuleDTO, ThreadDumpDTO} from '../../../rest';

@Component({
  selector: 'app-thread-dump',
  templateUrl: './thread-dump.component.html',
  styleUrl: './thread-dump.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ThreadDumpComponent {

  threads = input<ThreadDumpDTO[]>([]);

  /** threadId -> matched classification rule (if any), as resolved via SparkApiService.classifyThreadDumps$. */
  classifications = input<Map<number, ThreadDumpClassificationRuleDTO | undefined>>(new Map());

  protected readonly nameFilter = signal('');
  protected readonly stateFilter = signal('');
  protected readonly hideIdle = signal(true);

  protected readonly threadStates = computed(() => {
    const states = new Set<string>();
    for (const t of this.threads()) {
      if (t.threadState) states.add(t.threadState);
    }
    return [...states].sort();
  });

  protected readonly idleCount = computed(() => {
    const classifications = this.classifications();
    return this.threads().filter(t => classifications.get(t.threadId!)?.idle).length;
  });

  protected readonly filteredThreads = computed(() => {
    const name = this.nameFilter().toLowerCase();
    const state = this.stateFilter();
    const hideIdle = this.hideIdle();
    const classifications = this.classifications();
    return this.threads()
      .filter(t => !name || (t.threadName ?? '').toLowerCase().includes(name))
      .filter(t => !state || t.threadState === state)
      .filter(t => !hideIdle || !classifications.get(t.threadId!)?.idle)
      .sort((a, b) => (a.threadName ?? '').localeCompare(b.threadName ?? ''));
  });

  protected setNameFilter(value: string) {
    this.nameFilter.set(value);
  }

  protected setStateFilter(value: string) {
    this.stateFilter.set(value);
  }

  protected setHideIdle(value: boolean) {
    this.hideIdle.set(value);
  }

  protected classificationOf(t: ThreadDumpDTO): ThreadDumpClassificationRuleDTO | undefined {
    return this.classifications().get(t.threadId!);
  }

  protected stateBadgeClass(state: string | undefined): string {
    switch (state) {
      case 'RUNNABLE': return 'badge text-bg-success';
      case 'BLOCKED': return 'badge text-bg-danger';
      case 'WAITING':
      case 'TIMED_WAITING': return 'badge text-bg-warning';
      default: return 'badge text-bg-secondary';
    }
  }

  protected frameText(f: { className?: string; methodName?: string; fileName?: string; lineNumber?: number }): string {
    const loc = f.fileName ? `${f.fileName}${f.lineNumber ? ':' + f.lineNumber : ''}` : '';
    return `${f.className ?? ''}.${f.methodName ?? ''}${loc ? '(' + loc + ')' : ''}`;
  }

}
