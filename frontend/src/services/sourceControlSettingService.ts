import api from './api';

/**
 * ソース管理リポジトリ設定（Issue #1131、UC-BL-025のES-03自動取得）。
 * トークン自体はAPIに含まれず、設定済みかどうかだけが返る。
 */
export interface SourceControlRepositorySetting {
  scrumTeamId: string;
  owner: string | null;
  repository: string | null;
  tokenConfigured: boolean;
}

const sourceControlSettingService = {
  /** チームのリポジトリ設定を取得する（未登録の場合は owner/repository が null） */
  async getSetting(
    scrumTeamId: string,
    actorEmployeeId: string,
  ): Promise<SourceControlRepositorySetting> {
    const response = await api.get(
      `/v1/scrum-teams/${scrumTeamId}/source-control-repository-setting`,
      {params: {actorEmployeeId}},
    );
    return response.data;
  },

  /** チームのリポジトリ設定を保存する（アクセストークンが null の場合は既存のトークンを維持する） */
  async saveSetting(
    scrumTeamId: string,
    owner: string,
    repository: string,
    accessToken: string | null,
    actorEmployeeId: string,
  ): Promise<SourceControlRepositorySetting> {
    const response = await api.put(
      `/v1/scrum-teams/${scrumTeamId}/source-control-repository-setting`,
      {owner, repository, accessToken, actorEmployeeId},
    );
    return response.data;
  },
};

export default sourceControlSettingService;
