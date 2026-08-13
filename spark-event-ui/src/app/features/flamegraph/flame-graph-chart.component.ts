import {ChangeDetectionStrategy, Component, computed, input, output, signal} from '@angular/core';

import {FlameGraphNodeDTO} from '../../rest';

interface FlameGraphCell {
  name: string;
  count: number;
  depth: number;
  x0: number;
  x1: number;
  path: string[];
}

const ROW_HEIGHT = 22;

@Component({
  selector: 'app-flame-graph-chart',
  templateUrl: './flame-graph-chart.component.html',
  styleUrl: './flame-graph-chart.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FlameGraphChartComponent {

  root = input<FlameGraphNodeDTO | undefined>(undefined);

  cellClick = output<FlameGraphCell>();

  /** path (child names) from the whole tree's root down to the node currently shown as the chart's root. */
  protected readonly focusPath = signal<string[]>([]);

  protected readonly focusedNode = computed<FlameGraphNodeDTO | undefined>(() => {
    let node = this.root();
    for (const name of this.focusPath()) {
      node = node?.children?.[name];
    }
    return node;
  });

  protected readonly cells = computed<FlameGraphCell[]>(() => {
    const focused = this.focusedNode();
    if (!focused) return [];
    const total = focused.count || 1;
    const result: FlameGraphCell[] = [];
    layout(focused, 0, 0, 1, [], result, total);
    return result;
  });

  protected readonly maxDepth = computed(() => {
    return this.cells().reduce((max, c) => Math.max(max, c.depth), 0);
  });

  protected readonly svgHeight = computed(() => (this.maxDepth() + 1) * ROW_HEIGHT);

  protected rowHeight = ROW_HEIGHT;

  protected cellY(cell: FlameGraphCell): number {
    return cell.depth * ROW_HEIGHT;
  }

  protected cellXPct(cell: FlameGraphCell): number {
    return cell.x0 * 100;
  }

  protected cellWidthPct(cell: FlameGraphCell): number {
    return Math.max(0.05, (cell.x1 - cell.x0) * 100);
  }

  protected cellFill(cell: FlameGraphCell): string {
    // deterministic warm hue from name hash, flame-graph style
    let hash = 0;
    for (let i = 0; i < cell.name.length; i++) {
      hash = (hash * 31 + cell.name.charCodeAt(i)) | 0;
    }
    const hue = 10 + (Math.abs(hash) % 40); // 10..50 (red -> yellow)
    const light = 55 + (Math.abs(hash >> 8) % 20);
    return `hsl(${hue}, 85%, ${light}%)`;
  }

  protected onCellClick(cell: FlameGraphCell) {
    this.cellClick.emit(cell);
    this.focusPath.update(prev => [...prev, ...cell.path]);
  }

  protected resetFocus() {
    this.focusPath.set([]);
  }

  protected zoomOut() {
    this.focusPath.update(prev => prev.slice(0, -1));
  }

  protected tooltip(cell: FlameGraphCell): string {
    const focused = this.focusedNode();
    const total = focused?.count || 1;
    const pct = ((cell.count / total) * 100).toFixed(1);
    return `${cell.name}\ncount: ${cell.count} (${pct}%)`;
  }

}

function layout(node: FlameGraphNodeDTO, depth: number, x0: number, x1: number,
                 path: string[], out: FlameGraphCell[], total: number) {
  out.push({name: node.name ?? '', count: node.count ?? 0, depth, x0, x1, path});
  const children = node.children ? Object.entries(node.children) : [];
  if (children.length === 0) {
    return;
  }
  const span = x1 - x0;
  let cursor = x0;
  for (const [childName, child] of children) {
    const childCount = child.count ?? 0;
    const childSpan = total > 0 ? (childCount / total) * span : 0;
    layout(child, depth + 1, cursor, cursor + childSpan, [...path, childName], out, total);
    cursor += childSpan;
  }
}
