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

const featureDashboardService = {
  async getDashboard(scrumTeamId: string, actorEmployeeId: string): Promise<FeatureDashboard> {
    const response = await api.get('/v1/features/dashboard', {
      params: {scrumTeamId, actorEmployeeId},
    });
    return response.data;
  },
};

export default featureDashboardService;
