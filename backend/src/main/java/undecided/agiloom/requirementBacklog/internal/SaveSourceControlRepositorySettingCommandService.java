package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * ソース管理リポジトリ設定を保存するコマンドサービス（UC-BL-025、Issue #1131、案A）。
 *
 * <p>設定はスクラムチーム単位で保持し、アクセストークンは暗号化して保存します（エンティティのコンバータが暗号化します）。
 * 更新時にトークンを省略した場合は既存のトークンを保持します。権限はチームメンバー全員です。
 */
@Service
@Transactional
class SaveSourceControlRepositorySettingCommandService {

  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final SourceControlRepositorySettingRepository settingRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final Clock clock;

  SaveSourceControlRepositorySettingCommandService(
      ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      SourceControlRepositorySettingRepository settingRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      Clock clock) {
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.settingRepository = settingRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.clock = clock;
  }

  SourceControlRepositorySettingResponse execute(
      @NonNull SaveSourceControlRepositorySettingCommand command) {
    throw new UnsupportedOperationException("Not implemented yet");
  }
}
