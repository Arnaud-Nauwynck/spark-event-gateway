import {ChangeDetectionStrategy, Component, computed, input} from '@angular/core';

import {ExecutorSummaryDTO} from '../../../rest';

interface ExecutorLane {
  executor: ExecutorSummaryDTO;
  laneId: number;
  startTime: number;
  endTime: number;
  isRunning: boolean;
}

const ROW_HEIGHT = 26;
const ROW_GAP = 4;
const LABEL_WIDTH = 90;
const AXIS_HEIGHT = 20;
const TOP_MARGIN = 4;

@Component({
  selector: 'app-executors-timeline',
  templateUrl: './executors-timeline.component.html',
  styleUrl: './executors-timeline.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ExecutorsTimelineComponent {

  executors = input<ExecutorSummaryDTO[]>([]);

  /** epoch millis; defaults to now, used as the right edge for still-running executors. */
  currentTime = input<number>(Date.now());

  protected readonly minTime = computed(() => {
    const execs = this.executors();
    if (execs.length === 0) return 0;
    return Math.min(...execs.map(e => e.addTime ?? 0));
  });

  protected readonly maxTime = computed(() => {
    const execs = this.executors();
    const now = this.currentTime();
    if (execs.length === 0) return now;
    return Math.max(...execs.map(e => (e.removeTime && e.removeTime > 0) ? e.removeTime : now));
  });

  protected readonly lanes = computed<ExecutorLane[]>(() => {
    const execs = this.executors();
    const now = this.currentTime();

    const sorted = [...execs].sort((a, b) => (a.addTime ?? 0) - (b.addTime ?? 0));

    const laneEndTimes: number[] = [];
    const result: ExecutorLane[] = [];
    for (const executor of sorted) {
      const startTime = executor.addTime ?? 0;
      const isRunning = !executor.removeTime || executor.removeTime <= 0;
      const endTime = isRunning ? now : executor.removeTime!;

      let laneId = laneEndTimes.findIndex(endT => endT <= startTime);
      if (laneId === -1) {
        laneId = laneEndTimes.length;
        laneEndTimes.push(endTime);
      } else {
        laneEndTimes[laneId] = endTime;
      }

      result.push({executor, laneId, startTime, endTime, isRunning});
    }
    return result;
  });

  protected readonly laneCount = computed(() => {
    return this.lanes().reduce((max, l) => Math.max(max, l.laneId + 1), 0);
  });

  protected readonly svgHeight = computed(() => {
    return TOP_MARGIN + AXIS_HEIGHT + this.laneCount() * (ROW_HEIGHT + ROW_GAP);
  });

  protected readonly axisTicks = computed(() => {
    const min = this.minTime();
    const max = this.maxTime();
    const span = Math.max(1, max - min);
    const tickCount = 6;
    const ticks: { pct: number; label: string }[] = [];
    for (let i = 0; i <= tickCount; i++) {
      const t = min + (span * i) / tickCount;
      ticks.push({pct: (i / tickCount) * 100, label: formatElapsed(t - min)});
    }
    return ticks;
  });

  protected readonly labelWidth = LABEL_WIDTH;
  protected readonly rowHeight = ROW_HEIGHT;
  protected readonly rowGap = ROW_GAP;
  protected readonly axisHeight = AXIS_HEIGHT;
  protected readonly topMargin = TOP_MARGIN;

  protected barX(lane: ExecutorLane): number {
    const min = this.minTime();
    const span = Math.max(1, this.maxTime() - min);
    return ((lane.startTime - min) / span) * 100;
  }

  protected barWidth(lane: ExecutorLane): number {
    const min = this.minTime();
    const span = Math.max(1, this.maxTime() - min);
    return Math.max(0.3, ((lane.endTime - lane.startTime) / span) * 100);
  }

  protected laneY(lane: ExecutorLane): number {
    return this.topMargin + this.axisHeight + lane.laneId * (this.rowHeight + this.rowGap);
  }

  protected barClass(lane: ExecutorLane): string {
    if (lane.isRunning) return 'executor-bar executor-bar-running';
    const reason = (lane.executor.removeReason ?? '').toLowerCase();
    if (reason.includes('error') || reason.includes('fail') || reason.includes('lost') || reason.includes('killed')) {
      return 'executor-bar executor-bar-failed';
    }
    return 'executor-bar executor-bar-completed';
  }

  protected tooltip(lane: ExecutorLane): string {
    const e = lane.executor;
    const lines = [
      `Executor ${e.executorId}`,
      e.host ? `Host: ${e.host}` : '',
      e.podName ? `Pod: ${e.podName}` : '',
      e.nodeName ? `Node: ${e.nodeName}` : '',
      `Added: ${new Date(lane.startTime).toLocaleTimeString()}`,
      lane.isRunning ? 'Still running' : `Removed: ${new Date(lane.endTime).toLocaleTimeString()} (${e.removeReason ?? ''})`,
      `Tasks: ${e.completedTasks ?? 0}/${e.totalTasks ?? 0} (failed: ${e.failedTasks ?? 0})`,
      `CPU time: ${formatElapsed(e.totalTaskCpuTime ? e.totalTaskCpuTime / 1e6 : 0)}`,
      `Shuffle read: ${formatBytes(e.totalShuffleRead ?? 0)}`,
      `Shuffle write: ${formatBytes(e.totalShuffleWrite ?? 0)}`,
      `Max disk used (RDD blocks): ${formatBytes(e.maxRddDiskUsed ?? 0)}`,
      `Shuffle disk used (estimate): ${formatBytes(e.shuffleDiskUsedEstimate ?? 0)}`,
      `Max shuffle disk used (estimate): ${formatBytes(e.maxShuffleDiskUsedEstimate ?? 0)}`,
    ];
    return lines.filter(l => l).join('\n');
  }

}

function formatElapsed(millis: number): string {
  if (millis < 1000) return `${Math.round(millis)}ms`;
  const totalSec = Math.round(millis / 1000);
  const h = Math.floor(totalSec / 3600);
  const m = Math.floor((totalSec % 3600) / 60);
  const s = totalSec % 60;
  if (h > 0) return `${h}h${m}m`;
  if (m > 0) return `${m}m${s}s`;
  return `${s}s`;
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes}B`;
  const units = ['KB', 'MB', 'GB', 'TB'];
  let value = bytes / 1024;
  let unitIndex = 0;
  while (value >= 1024 && unitIndex < units.length - 1) {
    value /= 1024;
    unitIndex++;
  }
  return `${value.toFixed(1)}${units[unitIndex]}`;
}
