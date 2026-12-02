import api from './api';

/** ソース管理情報の種別（UC-BL-025） */
export type SourceControlLinkType = 'COMMIT' | 'BRANCH' | 'PULL_REQUEST';

/** ソース管理情報リンク1件分（UC-BL-025） */
export interface SourceControlLink {
  linkId: string;
  linkType: SourceControlLinkType;
  linkTypeLabel: string;
  identifier: string;
  url: string | null;
  title: string | null;
  linkedBy: string;
  createdAt: string;
}

/** ES-03から取得した関連付け候補1件分（Issue #1131） */
export interface SourceControlCandidate {
  linkType: SourceControlLinkType;
  linkTypeLabel: string;
  identifier: string;
  title: string | null;
  url: string | null;
}

/** ES-03から取得した関連付け候補の一覧（Issue #1131） */
export interface SourceControlCandidates {
  candidates: SourceControlCandidate[];
}

/** バックログアイテムのソース管理情報リンク一覧（UC-BL-025） */
export interface BacklogItemSourceControlLinks {
  backlogItemId: string;
  links: SourceControlLink[];
}

const sourceControlLinkService = {
  /** 関連付けられたソース管理情報の一覧を取得する */
  async getLinks(
    backlogItemId: string,
    actorEmployeeId: string,
  ): Promise<BacklogItemSourceControlLinks> {
    const response = await api.get(`/v1/backlog-items/${backlogItemId}/source-control-links`, {
      params: {actorEmployeeId},
    });
    return response.data;
  },

  /** ソース管理情報を関連付ける（手動登録） */
  async addLink(
    backlogItemId: string,
    linkType: SourceControlLinkType,
    identifier: string,
    url: string | null,
    title: string | null,
    actorEmployeeId: string,
  ): Promise<BacklogItemSourceControlLinks> {
    const response = await api.post(`/v1/backlog-items/${backlogItemId}/source-control-links`, {
      linkType,
      identifier,
      url,
      title,
      actorEmployeeId,
    });
    return response.data;
  },

  /** ES-03（ソース管理システム）から関連付け候補を取得する（Issue #1131） */
  async fetchCandidates(
    backlogItemId: string,
    linkType: SourceControlLinkType,
    actorEmployeeId: string,
  ): Promise<SourceControlCandidates> {
    const response = await api.get(
      `/v1/backlog-items/${backlogItemId}/source-control-candidates`,
      {params: {linkType, actorEmployeeId}},
    );
    return response.data;
  },

  /** ソース管理情報の関連付けを解除する */
  async removeLink(
    backlogItemId: string,
    linkId: string,
    actorEmployeeId: string,
  ): Promise<BacklogItemSourceControlLinks> {
    const response = await api.delete(
      `/v1/backlog-items/${backlogItemId}/source-control-links/${linkId}`,
      {data: {actorEmployeeId}},
    );
    return response.data;
  },
};

export default sourceControlLinkService;
