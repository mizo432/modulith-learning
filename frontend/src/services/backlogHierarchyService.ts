import api from './api';

/** バックログ階層の1件分（親または子）（UC-BL-011） */
export interface BacklogHierarchyEntry {
  itemId: string;
  title: string | null;
  level: number;
}

/** バックログアイテムの階層（親・子）（UC-BL-011） */
export interface BacklogHierarchy {
  backlogItemId: string;
  parent: BacklogHierarchyEntry | null;
  children: BacklogHierarchyEntry[];
}

const backlogHierarchyService = {
  /** 階層（親・子）を取得する */
  async getHierarchy(backlogItemId: string): Promise<BacklogHierarchy> {
    const response = await api.get(`/v1/backlog-items/${backlogItemId}/hierarchy`);
    return response.data;
  },

  /** 指定した親に子を設定する（このアイテムの親設定にも使う） */
  async setChildren(
    parentItemId: string,
    childItemIds: string[],
    actorEmployeeId: string,
  ): Promise<BacklogHierarchy> {
    const response = await api.post(
      `/v1/backlog-items/${parentItemId}/hierarchy/children`,
      {childItemIds, actorEmployeeId},
    );
    return response.data;
  },

  /** 親子関係を解除する */
  async removeChild(
    parentItemId: string,
    childItemId: string,
    actorEmployeeId: string,
  ): Promise<BacklogHierarchy> {
    const response = await api.delete(
      `/v1/backlog-items/${parentItemId}/hierarchy/children/${childItemId}`,
      {data: {actorEmployeeId}},
    );
    return response.data;
  },
};

export default backlogHierarchyService;
