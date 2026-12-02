package undecided.agiloom.requirementBacklog.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ソース管理リポジトリ設定を取得するクエリサービス（UC-BL-025、Issue #1131）。
 *
 * <p>アクセストークン自体は返さず、設定済みかどうかだけを返します。未設定の場合は未設定を表す応答を返します。
 */
@Service
@Transactional(readOnly = true)
class SourceControlRepositorySettingQueryService {

  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final SourceControlRepositorySettingRepository settingRepository;

  SourceControlRepositorySettingQueryService(
      ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      SourceControlRepositorySettingRepository settingRepository) {
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.settingRepository = settingRepository;
  }

  SourceControlRepositorySettingResponse getSetting(
      SnowflakeId scrumTeamId, SnowflakeId actorEmployeeId) {
    throw new UnsupportedOperationException("Not implemented yet");
  }
}
