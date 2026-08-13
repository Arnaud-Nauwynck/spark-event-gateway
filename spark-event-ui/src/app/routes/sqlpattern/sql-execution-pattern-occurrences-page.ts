import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ActivatedRoute, RouterLink} from '@angular/router';
import {FormsModule} from '@angular/forms';

import {ColDef, GridOptions} from 'ag-grid-community';
import {AgGridAngular} from 'ag-grid-angular';

import {SparkApiService} from '../../services/SparkApiService';
import {SqlExecutionOccurrenceDTO} from '../../rest';

function toIsoDate(d: Date): string {
  return d.toISOString().substring(0, 10);
}

@Component({
  selector: 'app-sql-execution-pattern-occurrences-page',
  imports: [FormsModule, RouterLink, AgGridAngular],
  templateUrl: './sql-execution-pattern-occurrences-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SqlExecutionPatternOccurrencesPage {

  private readonly sparkApi = inject(SparkApiService);

  protected readonly patternId = signal<string | undefined>(undefined);

  protected readonly clusterName = signal('');
  protected readonly fromDay = signal(toIsoDate(new Date(Date.now() - 7 * 24 * 3600 * 1000)));
  protected readonly toDay = signal(toIsoDate(new Date()));

  protected readonly occurrences = signal<SqlExecutionOccurrenceDTO[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | undefined>(undefined);

  protected readonly gridOptions: GridOptions<SqlExecutionOccurrenceDTO> = {
    defaultColDef: {
      resizable: true,
      sortable: true,
      filter: true,
    },
  };

  protected readonly columnDefs: ColDef<SqlExecutionOccurrenceDTO>[] = [
    {headerName: 'Cluster', field: 'clusterName', width: 120},
    {headerName: 'Spark App', field: 'sparkAppName', width: 220},
    {headerName: 'Day', field: 'day', width: 110},
    {headerName: 'Sql Id', field: 'execId', width: 80},
    {headerName: 'Start Time', valueGetter: p => p.data?.startTime ? new Date(p.data.startTime).toLocaleString() : '', width: 160},
    {headerName: 'Duration (s)', valueGetter: p => (p.data?.durationMillis ?? 0) / 1000, width: 110},
    {headerName: 'Shuffle Read (B)', field: 'shuffleReadBytes', width: 130},
    {headerName: 'Shuffle Write (B)', field: 'shuffleWriteBytes', width: 130},
    {headerName: 'CallSite Short', field: 'callSiteShortMessage', width: 260},
    {headerName: 'CallSite Long', field: 'callSiteLongMessage', width: 200, hide: true},
    {headerName: 'Error', field: 'endErrorMessage', width: 150},
  ];

  constructor(activatedRoute: ActivatedRoute) {
    activatedRoute.params.subscribe(params => {
      this.patternId.set(params['id']);
    });
    activatedRoute.queryParams.subscribe(queryParams => {
      if (queryParams['clusterName']) this.clusterName.set(queryParams['clusterName']);
      if (queryParams['fromDay']) this.fromDay.set(queryParams['fromDay']);
      if (queryParams['toDay']) this.toDay.set(queryParams['toDay']);
      if (this.patternId()) {
        this.search();
      }
    });
  }

  search() {
    const id = this.patternId();
    if (!id) {
      return;
    }
    this.loading.set(true);
    this.error.set(undefined);
    const clusterName = this.clusterName().trim() || undefined;
    this.sparkApi.searchSqlExecutionPatternOccurrences$(id, this.fromDay(), this.toDay(), clusterName).subscribe({
      next: res => {
        this.occurrences.set(res);
        this.loading.set(false);
      },
      error: err => {
        this.error.set(err?.error?.message ?? err?.message ?? 'Failed to search occurrences');
        this.loading.set(false);
      },
    });
  }

}
