import {ChangeDetectionStrategy, Component, computed, input, signal} from '@angular/core';

import {ThreadDumpDTO} from '../../../rest';

@Component({
  selector: 'app-thread-dump',
  templateUrl: './thread-dump.component.html',
  styleUrl: './thread-dump.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ThreadDumpComponent {

  threads = input<ThreadDumpDTO[]>([]);

  protected readonly nameFilter = signal('');
  protected readonly stateFilter = signal('');

  protected readonly threadStates = computed(() => {
    const states = new Set<string>();
    for (const t of this.threads()) {
      if (t.threadState) states.add(t.threadState);
    }
    return [...states].sort();
  });

  protected readonly filteredThreads = computed(() => {
    const name = this.nameFilter().toLowerCase();
    const state = this.stateFilter();
    return this.threads()
      .filter(t => !name || (t.threadName ?? '').toLowerCase().includes(name))
      .filter(t => !state || t.threadState === state)
      .sort((a, b) => (a.threadName ?? '').localeCompare(b.threadName ?? ''));
  });

  protected setNameFilter(value: string) {
    this.nameFilter.set(value);
  }

  protected setStateFilter(value: string) {
    this.stateFilter.set(value);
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
