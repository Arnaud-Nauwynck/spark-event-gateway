import {Component, Input} from '@angular/core';

import {ColDef, GridApi, GridOptions, GridReadyEvent} from 'ag-grid-community';
import {AgGridAngular} from 'ag-grid-angular';

import {K8sPodEventSummaryDTO} from '../../../rest';


@Component({
  selector: 'app-k8s-pod-events-table',
  imports: [AgGridAngular],
  templateUrl: './k8s-pod-events-table.component.html',
  standalone: true
})
export class K8sPodEventsTableComponent {

  @Input()
  items: K8sPodEventSummaryDTO[] = [];

  @Input()
  heightStyle = '300px';

  gridApi!: GridApi<K8sPodEventSummaryDTO>;

  gridOptions: GridOptions<K8sPodEventSummaryDTO> = {
    defaultColDef: {
      resizable: true,
      sortable: true,
      filter: true,
    }
  };

  columnDefs: ColDef<K8sPodEventSummaryDTO>[] = this.createColDefs();

  createColDefs(): ColDef<K8sPodEventSummaryDTO>[] {
    return [
      { headerName: 'Pod',
        valueGetter: p => p.data?.involvedPodName,
        width: 200,
      },
      { headerName: 'Type',
        valueGetter: p => p.data?.type,
        width: 80,
      },
      { headerName: 'Reason',
        valueGetter: p => p.data?.reason,
        width: 150,
      },
      { headerName: 'Message',
        valueGetter: p => p.data?.message,
        flex: 1,
      },
      { headerName: 'Last Timestamp',
        valueGetter: p => p.data?.lastTimestamp,
        width: 160,
      },
      { headerName: 'Count',
        valueGetter: p => p.data?.count,
        width: 70,
      },
    ];
  }

  // --------------------------------------------------------------------------

  onGridReady(event: GridReadyEvent<K8sPodEventSummaryDTO>) {
    this.gridApi = event.api;
    try {
      this.gridApi.sizeColumnsToFit();
    } catch (e) {
      // silent
    }
  }

}
