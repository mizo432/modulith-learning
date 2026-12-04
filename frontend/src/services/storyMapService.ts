import api from './api';

/** Story Mapの状態（UC-BL-023） */
export type StoryMapStatus = 'DRAFT' | 'IN_PROGRESS' | 'PUBLISHED';

/** Story Map（UC-BL-023、INF-BL-13） */
export interface StoryMap {
  id: string;
  scrumTeamId: string;
  productId: string;
  seriesId?: string | null;
  mapName: string;
  description?: string | null;
  status: StoryMapStatus;
  statusLabel: string;
  mapVersion?: string | null;
  creatorEmployeeId: string;
  updatedByEmployeeId?: string | null;
  createdAt: string;
  updatedAt: string;
}

/** Story Map Activity（UC-BL-023、INF-BL-14） */
export interface StoryMapActivity {
  id: string;
  storyMapId: string;
  name: string;
  description?: string | null;
  personaId?: string | null;
  displayOrder: number;
  createdAt: string;
  updatedAt: string;
}

/** Story Map Task（UC-BL-023、INF-BL-15） */
export interface StoryMapTask {
  id: string;
  activityId: string;
  name: string;
  description?: string | null;
  expectedOutcome?: string | null;
  painPoint?: string | null;
  opportunity?: string | null;
  displayOrder: number;
  createdAt: string;
  updatedAt: string;
}

/** ツリー内のStory配置（UC-BL-023、INF-BL-16） */
export interface StoryMapStoryNode {
  placementId: string;
  backlogItemId: string;
  title: string;
  storyPoint?: number | null;
  status: string;
  statusLabel: string;
  displayOrder: number;
}

/** ツリー内のTask */
export interface StoryMapTaskNode {
  id: string;
  name: string;
  description?: string | null;
  expectedOutcome?: string | null;
  painPoint?: string | null;
  opportunity?: string | null;
  displayOrder: number;
  stories: StoryMapStoryNode[];
}

/** ツリー内のActivity */
export interface StoryMapActivityNode {
  id: string;
  name: string;
  description?: string | null;
  personaId?: string | null;
  displayOrder: number;
  tasks: StoryMapTaskNode[];
}

/** Story Map Release Slice（UC-BL-023、INF-BL-17） */
export interface StoryMapReleaseSlice {
  id: string;
  storyMapId: string;
  name: string;
  description?: string | null;
  displayOrder: number;
  createdAt: string;
  updatedAt: string;
}

/** ツリー内のSlice割り当てStory（UC-BL-023、INF-BL-18） */
export interface StoryMapAssignedStoryNode {
  assignmentId: string;
  backlogItemId: string;
  title: string;
  storyPoint?: number | null;
  status: string;
  statusLabel: string;
}

/** ツリー内のRelease Slice（Story数とポイント合計を含む） */
export interface StoryMapReleaseSliceNode {
  id: string;
  name: string;
  description?: string | null;
  displayOrder: number;
  storyCount: number;
  totalStoryPoints: number;
  stories: StoryMapAssignedStoryNode[];
}

/** Story Mapツリー（SCR-007） */
export interface StoryMapTree extends StoryMap {
  personaIds: string[];
  activities: StoryMapActivityNode[];
  releaseSlices: StoryMapReleaseSliceNode[];
}

export interface StoryMapChangeHistory {
  id: string;
  changeType: string;
  changeTypeLabel: string;
  targetEntity: string | null;
  targetEntityLabel: string | null;
  targetId: string | null;
  changeContent: string | null;
  changedById: string;
  changedAt: string;
}

const storyMapService = {
  /** チームのStory Map一覧を取得する */
  async listStoryMaps(scrumTeamId: string, actorEmployeeId: string): Promise<StoryMap[]> {
    const response = await api.get('/v1/story-maps', {
      params: {scrumTeamId, actorEmployeeId},
    });
    return response.data;
  },

  /** Story Mapのツリーを取得する */
  async getStoryMapTree(storyMapId: string, actorEmployeeId: string): Promise<StoryMapTree> {
    const response = await api.get(`/v1/story-maps/${storyMapId}`, {
      params: {actorEmployeeId},
    });
    return response.data;
  },

  /** Story Mapの変更履歴を取得する */
  async getChangeHistories(
    storyMapId: string,
    actorEmployeeId: string,
  ): Promise<StoryMapChangeHistory[]> {
    const response = await api.get(`/v1/story-maps/${storyMapId}/change-histories`, {
      params: {actorEmployeeId},
    });
    return response.data;
  },

  /** Story Mapを作成する */
  async createStoryMap(request: {
    scrumTeamId: string;
    productId: string;
    mapName: string;
    description?: string | null;
    actorEmployeeId: string;
  }): Promise<StoryMap> {
    const response = await api.post('/v1/story-maps', request);
    return response.data;
  },

  /** Story Mapを更新する（更新後のツリーを返す） */
  async updateStoryMap(
    storyMapId: string,
    request: {
      mapName: string;
      description?: string | null;
      status: StoryMapStatus;
      actorEmployeeId: string;
    },
  ): Promise<StoryMapTree> {
    const response = await api.put(`/v1/story-maps/${storyMapId}`, request);
    return response.data;
  },

  /** Story Mapを削除する */
  async deleteStoryMap(storyMapId: string, actorEmployeeId: string): Promise<void> {
    await api.delete(`/v1/story-maps/${storyMapId}`, {data: {actorEmployeeId}});
  },

  /** Activityを追加する */
  async addActivity(
    storyMapId: string,
    request: {
      name: string;
      description?: string | null;
      personaId?: string | null;
      actorEmployeeId: string;
    },
  ): Promise<StoryMapActivity> {
    const response = await api.post(`/v1/story-maps/${storyMapId}/activities`, request);
    return response.data;
  },

  /** Activityを更新する */
  async updateActivity(
    activityId: string,
    request: {
      name: string;
      description?: string | null;
      personaId?: string | null;
      actorEmployeeId: string;
    },
  ): Promise<StoryMapActivity> {
    const response = await api.put(`/v1/story-map-activities/${activityId}`, request);
    return response.data;
  },

  /** Activityを削除する */
  async deleteActivity(activityId: string, actorEmployeeId: string): Promise<void> {
    await api.delete(`/v1/story-map-activities/${activityId}`, {data: {actorEmployeeId}});
  },

  /** Activityを並べ替える（更新後のツリーを返す） */
  async reorderActivities(
    storyMapId: string,
    orderedIds: string[],
    actorEmployeeId: string,
  ): Promise<StoryMapTree> {
    const response = await api.post(`/v1/story-maps/${storyMapId}/activities/reorder`, {
      orderedIds,
      actorEmployeeId,
    });
    return response.data;
  },

  /** Taskを追加する */
  async addTask(
    activityId: string,
    request: {
      name: string;
      description?: string | null;
      expectedOutcome?: string | null;
      painPoint?: string | null;
      opportunity?: string | null;
      actorEmployeeId: string;
    },
  ): Promise<StoryMapTask> {
    const response = await api.post(`/v1/story-map-activities/${activityId}/tasks`, request);
    return response.data;
  },

  /** Taskを更新する（所属Activityの移動を含む） */
  async updateTask(
    taskId: string,
    request: {
      name: string;
      description?: string | null;
      expectedOutcome?: string | null;
      painPoint?: string | null;
      opportunity?: string | null;
      activityId: string;
      actorEmployeeId: string;
    },
  ): Promise<StoryMapTask> {
    const response = await api.put(`/v1/story-map-tasks/${taskId}`, request);
    return response.data;
  },

  /** Taskを削除する */
  async deleteTask(taskId: string, actorEmployeeId: string): Promise<void> {
    await api.delete(`/v1/story-map-tasks/${taskId}`, {data: {actorEmployeeId}});
  },

  /** Taskを並べ替える（更新後のツリーを返す） */
  async reorderTasks(
    activityId: string,
    orderedIds: string[],
    actorEmployeeId: string,
  ): Promise<StoryMapTree> {
    const response = await api.post(`/v1/story-map-activities/${activityId}/tasks/reorder`, {
      orderedIds,
      actorEmployeeId,
    });
    return response.data;
  },

  /** バックログ項目をTaskに配置する（配置後のツリーを返す） */
  async placeStory(
    taskId: string,
    backlogItemId: string,
    actorEmployeeId: string,
  ): Promise<StoryMapTree> {
    const response = await api.post(`/v1/story-map-tasks/${taskId}/stories`, {
      backlogItemId,
      actorEmployeeId,
    });
    return response.data;
  },

  /** 配置を別のTaskへ移動する（移動後のツリーを返す） */
  async moveStory(
    placementId: string,
    taskId: string,
    actorEmployeeId: string,
  ): Promise<StoryMapTree> {
    const response = await api.put(`/v1/story-map-stories/${placementId}`, {
      taskId,
      actorEmployeeId,
    });
    return response.data;
  },

  /** 配置を削除する */
  async removeStory(placementId: string, actorEmployeeId: string): Promise<void> {
    await api.delete(`/v1/story-map-stories/${placementId}`, {data: {actorEmployeeId}});
  },

  /** 配置を並べ替える（並べ替え後のツリーを返す） */
  async reorderStories(
    taskId: string,
    orderedIds: string[],
    actorEmployeeId: string,
  ): Promise<StoryMapTree> {
    const response = await api.post(`/v1/story-map-tasks/${taskId}/stories/reorder`, {
      orderedIds,
      actorEmployeeId,
    });
    return response.data;
  },

  /** Story MapにPersonaを設定する（設定後のツリーを返す、UC-BL-023 Persona設定） */
  async setPersona(
    storyMapId: string,
    personaId: string,
    actorEmployeeId: string,
  ): Promise<StoryMapTree> {
    const response = await api.post(`/v1/story-maps/${storyMapId}/personas`, {
      personaId,
      actorEmployeeId,
    });
    return response.data;
  },

  /** Release Sliceを追加する */
  async addReleaseSlice(
    storyMapId: string,
    request: {
      name: string;
      description?: string | null;
      actorEmployeeId: string;
    },
  ): Promise<StoryMapReleaseSlice> {
    const response = await api.post(`/v1/story-maps/${storyMapId}/release-slices`, request);
    return response.data;
  },

  /** Release Sliceを更新する */
  async updateReleaseSlice(
    sliceId: string,
    request: {
      name: string;
      description?: string | null;
      actorEmployeeId: string;
    },
  ): Promise<StoryMapReleaseSlice> {
    const response = await api.put(`/v1/story-map-release-slices/${sliceId}`, request);
    return response.data;
  },

  /** Release Sliceを削除する */
  async deleteReleaseSlice(sliceId: string, actorEmployeeId: string): Promise<void> {
    await api.delete(`/v1/story-map-release-slices/${sliceId}`, {data: {actorEmployeeId}});
  },

  /** Release Sliceを並べ替える（更新後のツリーを返す） */
  async reorderReleaseSlices(
    storyMapId: string,
    orderedIds: string[],
    actorEmployeeId: string,
  ): Promise<StoryMapTree> {
    const response = await api.post(`/v1/story-maps/${storyMapId}/release-slices/reorder`, {
      orderedIds,
      actorEmployeeId,
    });
    return response.data;
  },

  /** 配置済みのStoryをRelease Sliceへ割り当てる（割り当て後のツリーを返す） */
  async assignStoryToSlice(
    sliceId: string,
    backlogItemId: string,
    actorEmployeeId: string,
  ): Promise<StoryMapTree> {
    const response = await api.post(`/v1/story-map-release-slices/${sliceId}/stories`, {
      backlogItemId,
      actorEmployeeId,
    });
    return response.data;
  },

  /** 割り当てを別のRelease Sliceへ移動する（移動後のツリーを返す） */
  async moveAssignment(
    assignmentId: string,
    releaseSliceId: string,
    actorEmployeeId: string,
  ): Promise<StoryMapTree> {
    const response = await api.put(`/v1/release-slice-stories/${assignmentId}`, {
      releaseSliceId,
      actorEmployeeId,
    });
    return response.data;
  },

  /** 割り当てを解除する */
  async removeAssignment(assignmentId: string, actorEmployeeId: string): Promise<void> {
    await api.delete(`/v1/release-slice-stories/${assignmentId}`, {data: {actorEmployeeId}});
  },

  /** Story MapのPersona設定を解除する（解除後のツリーを返す） */
  async removePersona(
    storyMapId: string,
    personaId: string,
    actorEmployeeId: string,
  ): Promise<StoryMapTree> {
    const response = await api.delete(`/v1/story-maps/${storyMapId}/personas`, {
      data: {personaId, actorEmployeeId},
    });
    return response.data;
  },

  /** Story Mapを公開する（POのみ。公開後のマップを返す） */
  async publishStoryMap(storyMapId: string, actorEmployeeId: string): Promise<StoryMap> {
    const response = await api.post(`/v1/story-maps/${storyMapId}/publish`, {
      actorEmployeeId,
    });
    return response.data;
  },

  /** 公開済みStory Mapの新しいバージョンを作成する（作成したマップを返す） */
  async createStoryMapVersion(
    storyMapId: string,
    actorEmployeeId: string,
  ): Promise<StoryMap> {
    const response = await api.post(`/v1/story-maps/${storyMapId}/versions`, {
      actorEmployeeId,
    });
    return response.data;
  },

  /** 同じ系列のバージョン一覧を取得する（バージョン番号の昇順） */
  async getStoryMapVersions(
    storyMapId: string,
    actorEmployeeId: string,
  ): Promise<StoryMap[]> {
    const response = await api.get(`/v1/story-maps/${storyMapId}/versions`, {
      params: {actorEmployeeId},
    });
    return response.data;
  },
};

export default storyMapService;
