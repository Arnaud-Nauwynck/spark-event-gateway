import {ChangeDetectionStrategy, Component, input} from '@angular/core';

import {ColDef, GridOptions} from 'ag-grid-community';
import {AgGridAngular} from 'ag-grid-angular';

import {K8sScheduledSparkApplicationSummaryDTO} from '../../rest';

@Component({
  selector: 'app-k8s-scheduled-spark-applications-table',
  imports: [AgGridAngular],
  templateUrl: './k8s-scheduled-spark-applications-table.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class K8sScheduledSparkApplicationsTableComponent {

  scheduledApps = input<K8sScheduledSparkApplicationSummaryDTO[]>([]);
  heightStyle = input('600px');

  gridOptions: GridOptions<K8sScheduledSparkApplicationSummaryDTO> = {
    defaultColDef: {
      resizable: true,
      sortable: true,
      filter: true,
    },
  };

  columnDefs: ColDef<K8sScheduledSparkApplicationSummaryDTO>[] = [
    {headerName: 'Cluster', field: 'clusterName', width: 130},
    {headerName: 'Name', field: 'name', flex: 1},
    {headerName: 'Namespace', field: 'namespace', width: 130},
    {headerName: 'Schedule', field: 'schedule', width: 140},
    {headerName: 'Suspended', field: 'suspend', width: 100},
    {headerName: 'Concurrency Policy', field: 'concurrencyPolicy', width: 140},
    {headerName: 'Schedule State', field: 'scheduleState', width: 130},
    {headerName: 'Last Run', field: 'lastRun', width: 170},
    {headerName: 'Last Run Name', field: 'lastRunName', width: 200},
    {headerName: 'Next Run', field: 'nextRun', width: 170},
    {
      headerName: 'Past Successful Runs',
      valueGetter: p => (p.data?.pastSuccessfulRunNames ?? []).length,
      width: 150,
    },
    {
      headerName: 'Past Failed Runs',
      valueGetter: p => (p.data?.pastFailedRunNames ?? []).length,
      width: 130,
    },
  ];

}
