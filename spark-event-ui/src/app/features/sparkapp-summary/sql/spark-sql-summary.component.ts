import {Component, inject, Input, OnChanges, SimpleChanges} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {RouterLink} from '@angular/router';

import SparkSQLExecutionEventSummary from '../../../model/summary/SparkEventSummary';
import {SparkSqlExecKey} from '../../../model/SparkSqlExecKey';
import {LabelCheckboxComponent} from '../../../shared/label-checkbox/label-checkbox.component';
import {AppBreadcrumbComponent} from '../../../shared/app-breadcrumb.component';
import {SparkPlanTreeComponent} from '../../sql/spark-plan/spark-plan-tree.component';
import {SparkApiService} from '../../../services/SparkApiService';
import {SqlExecutionPatternDTO} from '../../../rest';


@Component({
  selector: 'app-spark-sql-summary',
  imports: [
    FormsModule, RouterLink, LabelCheckboxComponent,
    SparkPlanTreeComponent, AppBreadcrumbComponent,
  ],
  templateUrl: './spark-sql-summary.component.html',
  standalone: true
})
export class SparkSqlSummaryComponent implements OnChanges {

  private readonly sparkApi = inject(SparkApiService);

  @Input()
  showBreadCrumb = true;

  @Input()
  showTitle = false;

  @Input()
  sparkSqlKey!: SparkSqlExecKey;

  @Input()
  model!: SparkSQLExecutionEventSummary;

  protected showCallSiteLong = false;
  protected showPhysicalPlanDescription = false;
  protected showSparkPlan = false;

  protected matchedPattern: SqlExecutionPatternDTO | undefined;

  ngOnChanges(changes: SimpleChanges) {
    if (changes['model']) {
      this.matchedPattern = undefined;
      this.classifyModel();
    }
  }

  private classifyModel() {
    const model = this.model;
    if (!model) {
      return;
    }
    this.sparkApi.classifySqlExecutions$([{
      execId: model.execId,
      sparkAppName: this.sparkSqlKey?.sparkAppName,
      callSiteShortMessage: model.callSite.shortMessage,
      callSiteLongMessage: model.callSite.longMessage,
    }]).subscribe({
      next: matches => {
        this.matchedPattern = matches[0]?.matchedPattern;
      },
      error: () => {
        // silent: pattern matching is best-effort annotation
      },
    });
  }

}
