import api from './api';

/** 関連種別（UC-BL-021） */
export type BacklogItemRelationType = 'SIMILAR' | 'REFERENCE' | 'DEPENDENCY';

/** 関連付け1件分（UC-BL-021） */
export interface BacklogItemRelation {
  relationId: string;
  relatedItemId: string;
  relatedItemTitle: string | null;
  relationType: BacklogItemRelationType;
  relationTypeLabel: string;
  description: string | null;
  /** true のとき、この項目が関連元 */
  outgoing: boolean;
  createdAt: string;
}

/** バックログアイテムの関連付け一覧（UC-BL-021） */
export interface BacklogItemRelations {
  backlogItemId: string;
  relations: BacklogItemRelation[];
}

const backlogRelationService = {
  /** 関連付け（両方向）を取得する */
  async getRelations(backlogItemId: string): Promise<BacklogItemRelations> {
    const response = await api.get(`/v1/backlog-items/${backlogItemId}/relations`);
    return response.data;
  },

  /** 関連付けを追加する */
  async addRelation(
    backlogItemId: string,
    targetItemId: string,
    relationType: BacklogItemRelationType,
    description: string | null,
    actorEmployeeId: string,
  ): Promise<BacklogItemRelations> {
    const response = await api.post(`/v1/backlog-items/${backlogItemId}/relations`, {
      targetItemId,
      relationType,
      description,
      actorEmployeeId,
    });
    return response.data;
  },

  /** 関連付けを削除する */
  async removeRelation(
    backlogItemId: string,
    relationId: string,
    actorEmployeeId: string,
  ): Promise<BacklogItemRelations> {
    const response = await api.delete(
      `/v1/backlog-items/${backlogItemId}/relations/${relationId}`,
      {data: {actorEmployeeId}},
    );
    return response.data;
  },
};

export default backlogRelationService;
