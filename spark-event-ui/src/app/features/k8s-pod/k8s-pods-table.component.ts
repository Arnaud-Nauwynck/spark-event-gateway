import {ChangeDetectionStrategy, Component, input} from '@angular/core';

import {ColDef, GridOptions} from 'ag-grid-community';
import {AgGridAngular} from 'ag-grid-angular';

import {K8sPodSummaryDTO} from '../../rest';

@Component({
  selector: 'app-k8s-pods-table',
  imports: [AgGridAngular],
  templateUrl: './k8s-pods-table.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class K8sPodsTableComponent {

  pods = input<K8sPodSummaryDTO[]>([]);
  heightStyle = input('600px');

  gridOptions: GridOptions<K8sPodSummaryDTO> = {
    defaultColDef: {
      resizable: true,
      sortable: true,
      filter: true,
    },
  };

  columnDefs: ColDef<K8sPodSummaryDTO>[] = [
    {headerName: 'Cluster', field: 'clusterName', width: 130},
    {headerName: 'Spark App', field: 'sparkAppName', width: 200},
    {headerName: 'Pod', field: 'podName', flex: 1},
    {headerName: 'Node', field: 'nodeName', width: 180},
    {headerName: 'Phase', field: 'phase', width: 100},
    {
      headerName: 'Ready',
      valueGetter: p => {
        const cs = p.data?.containerStatuses ?? [];
        return cs.length > 0 ? cs.filter(c => c.ready).length + '/' + cs.length : '';
      },
      width: 80,
    },
    {
      headerName: 'Restarts',
      valueGetter: p => (p.data?.containerStatuses ?? []).reduce((sum, c) => sum + (c.restartCount ?? 0), 0),
      width: 90,
    },
    {
      headerName: 'Container Issues',
      valueGetter: p => (p.data?.containerStatuses ?? [])
        .filter(c => !c.ready || c.state !== 'running')
        .map(c => c.name + ':' + c.state + (c.reason ? '(' + c.reason + ')' : ''))
        .join(', '),
      flex: 1,
    },
    {
      headerName: 'CPU Request',
      valueGetter: p => p.data?.requests?.['cpu'] ?? '',
      width: 110,
    },
    {
      headerName: 'Memory Request',
      valueGetter: p => p.data?.requests?.['memory'] ?? '',
      width: 130,
    },
  ];

}
