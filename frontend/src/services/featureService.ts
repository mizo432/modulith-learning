import api from './api';

export type FeatureStatus = 'PLANNED' | 'IN_PROGRESS' | 'DONE';

export interface Feature {
  id: string;
  name: string;
  description?: string;
  status: FeatureStatus;
  statusLabel: string;
  scrumTeamId: string;
  createdAt: string;
  updatedAt?: string;
  /** 割り当て済みバックログアイテムのID一覧（詳細取得時に含まれる）。 */
  backlogItemIds?: string[];
  /** 完了済みバックログアイテムのストーリーポイント合計（詳細取得時に含まれる）。 */
  completedStoryPoints?: number;
  /** 割り当て済みバックログアイテムのストーリーポイント合計（詳細取得時に含まれる）。 */
  totalStoryPoints?: number;
  /** 進捗率（%）（詳細取得時に含まれる）。 */
  progressPercentage?: number;
}

export interface CreateFeatureRequest {
  name: string;
  description?: string;
  scrumTeamId: string;
  actorEmployeeId: string;
}

export interface UpdateFeatureRequest {
  name?: string;
  description?: string;
  status?: FeatureStatus;
  scrumTeamId: string;
  actorEmployeeId: string;
}

const featureService = {
  async getFeatures(scrumTeamId: string): Promise<Feature[]> {
    const response = await api.get('/v1/features', {
      params: { scrumTeamId },
    });
    return response.data;
  },

  async getFeature(featureId: string): Promise<Feature> {
    const response = await api.get(`/v1/features/${featureId}`);
    return response.data;
  },

  async createFeature(request: CreateFeatureRequest): Promise<Feature> {
    const response = await api.post('/v1/features', request);
    return response.data;
  },

  async updateFeature(
    featureId: string,
    request: UpdateFeatureRequest,
  ): Promise<Feature> {
    const response = await api.put(`/v1/features/${featureId}`, request);
    return response.data;
  },

  async deleteFeature(
    featureId: string,
    scrumTeamId: string,
    actorEmployeeId: string,
  ): Promise<void> {
    await api.delete(`/v1/features/${featureId}`, {
      data: { scrumTeamId, actorEmployeeId },
    });
  },

  async assignBacklogItem(
    featureId: string,
    backlogItemId: string,
    scrumTeamId: string,
    actorEmployeeId: string,
  ): Promise<void> {
    await api.post(`/v1/features/${featureId}/backlog-items/${backlogItemId}`, {
      scrumTeamId,
      actorEmployeeId,
    });
  },

  async removeBacklogItem(
    featureId: string,
    backlogItemId: string,
    scrumTeamId: string,
    actorEmployeeId: string,
  ): Promise<void> {
    await api.delete(`/v1/features/${featureId}/backlog-items/${backlogItemId}`, {
      data: { scrumTeamId, actorEmployeeId },
    });
  },
};

export default featureService;
