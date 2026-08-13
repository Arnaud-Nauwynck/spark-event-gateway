import {ChangeDetectionStrategy, Component, computed, inject, input} from '@angular/core';
import {Router} from '@angular/router';

import {ColDef, GridOptions, RowClickedEvent} from 'ag-grid-community';
import {AgGridAngular} from 'ag-grid-angular';

import {SparkAppNamePatternDTO} from '../../rest';

interface PatternRow {
  pattern: string;
  count: number;
  names: string[];
}

interface ExpandedRow {
  pattern: string;
  sparkAppName: string;
}

@Component({
  selector: 'app-spark-app-name-patterns-table',
  imports: [AgGridAngular],
  templateUrl: './spark-app-name-patterns-table.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SparkAppNamePatternsTableComponent {

  private router = inject(Router);

  clusterName = input.required<string>();
  patterns = input<SparkAppNamePatternDTO[]>([]);
  expanded = input(false);
  fromDay = input('');
  toDay = input('');

  reducedGridOptions: GridOptions<PatternRow> = {
    defaultColDef: {
      resizable: true,
      sortable: true,
      filter: true,
    },
    onRowClicked: (event: RowClickedEvent<PatternRow>) => this.goToPattern(event.data?.pattern),
  };

  expandedGridOptions: GridOptions<ExpandedRow> = {
    defaultColDef: {
      resizable: true,
      sortable: true,
      filter: true,
    },
    onRowClicked: (event: RowClickedEvent<ExpandedRow>) => this.goToPattern(event.data?.pattern),
  };

  reducedRows = computed<PatternRow[]>(() =>
    this.patterns().map(p => ({
      pattern: p.pattern ?? '',
      count: p.names?.length ?? 0,
      names: p.names ?? [],
    }))
  );

  expandedRows = computed<ExpandedRow[]>(() =>
    this.patterns().flatMap(p =>
      (p.names ?? []).map(name => ({pattern: p.pattern ?? '', sparkAppName: name}))
    )
  );

  reducedColumnDefs: ColDef<PatternRow>[] = [
    {headerName: 'Pattern', field: 'pattern', flex: 2},
    {headerName: 'Count', field: 'count', width: 100},
    {
      headerName: 'Names',
      valueGetter: p => (p.data?.names ?? []).join(', '),
      flex: 3,
    },
  ];

  expandedColumnDefs: ColDef<ExpandedRow>[] = [
    {headerName: 'Pattern', field: 'pattern', flex: 2},
    {headerName: 'Spark App Name', field: 'sparkAppName', flex: 2},
  ];

  private goToPattern(pattern: string | undefined) {
    if (!pattern) {
      return;
    }
    this.router.navigate(['/cluster', this.clusterName(), 'spark-apps-by-name-pattern'], {
      queryParams: {pattern, fromDay: this.fromDay(), toDay: this.toDay()},
    });
  }

}
