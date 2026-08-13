import {ChangeDetectionStrategy, Component, input} from '@angular/core';

import {ColDef, GridOptions} from 'ag-grid-community';
import {AgGridAngular} from 'ag-grid-angular';

import {K8sNodeSummaryDTO} from '../../rest';

@Component({
  selector: 'app-k8s-nodes-table',
  imports: [AgGridAngular],
  templateUrl: './k8s-nodes-table.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class K8sNodesTableComponent {

  nodes = input<K8sNodeSummaryDTO[]>([]);
  heightStyle = input('600px');

  gridOptions: GridOptions<K8sNodeSummaryDTO> = {
    defaultColDef: {
      resizable: true,
      sortable: true,
      filter: true,
    },
  };

  columnDefs: ColDef<K8sNodeSummaryDTO>[] = [
    {headerName: 'Cluster', field: 'clusterName', width: 150},
    {headerName: 'Node', field: 'nodeName', flex: 1},
    {
      headerName: 'Ready',
      valueGetter: p => p.data?.conditions?.find(c => c.type === 'Ready')?.status ?? '',
      width: 90,
    },
    {
      headerName: 'Unhealthy Conditions',
      valueGetter: p => (p.data?.conditions ?? [])
        .filter(c => (c.type === 'Ready') !== (c.status === 'True'))
        .map(c => c.type).join(', '),
      flex: 1,
    },
    {
      headerName: 'CPU Capacity',
      valueGetter: p => p.data?.capacity?.['cpu'] ?? '',
      width: 110,
    },
    {
      headerName: 'CPU Allocatable',
      valueGetter: p => p.data?.allocatable?.['cpu'] ?? '',
      width: 120,
    },
    {
      headerName: 'Memory Capacity',
      valueGetter: p => p.data?.capacity?.['memory'] ?? '',
      width: 130,
    },
    {
      headerName: 'Memory Allocatable',
      valueGetter: p => p.data?.allocatable?.['memory'] ?? '',
      width: 140,
    },
    {
      headerName: 'Pods Capacity',
      valueGetter: p => p.data?.capacity?.['pods'] ?? '',
      width: 110,
    },
  ];

}
