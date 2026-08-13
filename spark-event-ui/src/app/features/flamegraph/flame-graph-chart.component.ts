import {ChangeDetectionStrategy, Component, computed, input, output, signal} from '@angular/core';

import {FlameGraphNodeDTO, ThreadDumpClassificationRuleDTO} from '../../rest';

interface FlameGraphCell {
  name: string;
  count: number;
  depth: number;
  x0: number;
  x1: number;
  /** path (child names), relative to the currently focused/zoomed-into node - used to zoom in on click. */
  path: string[];
  /** path (child names), from the whole tree's true root - used to match classification rules. */
  absolutePath: string[];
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

  /** classification rules (matched by stackTraceRegex against each node's root-to-leaf frame path) used to grey out/annotate idle frames. */
  rules = input<ThreadDumpClassificationRuleDTO[]>([]);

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
    layout(focused, 0, 0, 1, [], this.focusPath(), result, total);
    return result;
  });

  /** compiled {rule, RegExp} pairs, recomputed only when rules() changes; rules with an invalid/empty stackTraceRegex are skipped. */
  private readonly compiledRules = computed(() => {
    const compiled: { rule: ThreadDumpClassificationRuleDTO; regex: RegExp }[] = [];
    for (const rule of this.rules()) {
      if (!rule.stackTraceRegex) continue;
      try {
        compiled.push({rule, regex: new RegExp(rule.stackTraceRegex)});
      } catch {
        // invalid regex: skip, never matches
      }
    }
    return compiled;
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

  protected matchedRuleOf(cell: FlameGraphCell): ThreadDumpClassificationRuleDTO | undefined {
    const compiled = this.compiledRules();
    if (compiled.length === 0) return undefined;
    const stackText = cell.absolutePath.join('\n');
    for (const {rule, regex} of compiled) {
      if (regex.test(stackText)) return rule;
    }
    return undefined;
  }

  protected cellFill(cell: FlameGraphCell): string {
    if (this.matchedRuleOf(cell)?.idle) {
      return '#c8c8c8'; // grey out idle frames, regardless of name hash color
    }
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
    const lines = [`${cell.name}`, `count: ${cell.count} (${pct}%)`];
    const rule = this.matchedRuleOf(cell);
    if (rule) {
      lines.push(`pattern: ${rule.name}${rule.idle ? ' (idle)' : ''}`);
      if (rule.comment) lines.push(rule.comment);
    }
    return lines.join('\n');
  }

}

function layout(node: FlameGraphNodeDTO, depth: number, x0: number, x1: number,
                 path: string[], absolutePath: string[], out: FlameGraphCell[], total: number) {
  out.push({name: node.name ?? '', count: node.count ?? 0, depth, x0, x1, path, absolutePath});
  const children = node.children ? Object.entries(node.children) : [];
  if (children.length === 0) {
    return;
  }
  const span = x1 - x0;
  let cursor = x0;
  for (const [childName, child] of children) {
    const childCount = child.count ?? 0;
    const childSpan = total > 0 ? (childCount / total) * span : 0;
    layout(child, depth + 1, cursor, cursor + childSpan, [...path, childName], [...absolutePath, childName], out, total);
    cursor += childSpan;
  }
}
