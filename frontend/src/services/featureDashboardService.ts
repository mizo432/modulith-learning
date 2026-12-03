import api from './api';
import {FeatureStatus} from './featureService';

/** Feature単位のダッシュボード集計（INF-BL-22）。 */
export interface FeatureDashboardEntry {
  featureId: string;
  featureName: string;
  status: FeatureStatus;
  statusLabel: string;
  storyTotalCount: number;
  storyCompletedCount: number;
  storyInProgressCount: number;
  storyPendingCount: number;
  valueRealizationStatus: string;
  valueRealizationScore: number | null;
  releaseReadinessStatus: string;
  releaseReadinessScore: number | null;
  dependencyCount: number;
  unresolvedDependencyCount: number;
  updatedAt: string;
}

/** Featureダッシュボード全体の集計（UC-BL-026、SCR-012）。 */
export interface FeatureDashboard {
  scrumTeamId: string;
  totalFeatureCount: number;
  plannedFeatureCount: number;
  inProgressFeatureCount: number;
  doneFeatureCount: number;
  features: FeatureDashboardEntry[];
}

/** ダッシュボードのフィルタ条件（UC-BL-027）。未設定の項目は条件なし。 */
export interface FeatureDashboardFilter {
  status?: FeatureStatus;
  updatedFrom?: string;
  updatedTo?: string;
}

const featureDashboardService = {
  async getDashboard(
    scrumTeamId: string,
    actorEmployeeId: string,
    filter: FeatureDashboardFilter = {},
  ): Promise<FeatureDashboard> {
    const params: Record<string, string> = {scrumTeamId, actorEmployeeId};
    if (filter.status) {
      params.status = filter.status;
    }
    if (filter.updatedFrom) {
      params.updatedFrom = filter.updatedFrom;
    }
    if (filter.updatedTo) {
      params.updatedTo = filter.updatedTo;
    }
    const response = await api.get('/v1/features/dashboard', {params});
    return response.data;
  },

  /** Featureの進捗レポート（CSV）をダウンロードする（UC-BL-029）。 */
  async downloadProgressReport(featureId: string, actorEmployeeId: string): Promise<Blob> {
    const response = await api.get(`/v1/features/${featureId}/progress-report`, {
      params: {actorEmployeeId},
      responseType: 'blob',
    });
    return response.data as Blob;
  },
};

export default featureDashboardService;
