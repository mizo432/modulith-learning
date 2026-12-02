package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;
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
    ScrumTeamSubset scrumTeam =
        scrumTeamSubsetRepository
            .findById(command.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "ScrumTeam not found: " + command.getScrumTeamId()));
    if (!scrumTeam.isTeamMember(command.getActorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException(
          "Only team members can manage source control repository settings");
    }
    String owner = command.getOwner();
    if (owner == null || owner.isBlank()) {
      throw new IllegalArgumentException("Owner must not be blank");
    }
    if (owner.length() > SourceControlRepositorySetting.OWNER_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Owner must be at most " + SourceControlRepositorySetting.OWNER_MAX_LENGTH + " characters");
    }
    String repository = command.getRepository();
    if (repository == null || repository.isBlank()) {
      throw new IllegalArgumentException("Repository must not be blank");
    }
    if (repository.length() > SourceControlRepositorySetting.REPOSITORY_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Repository must be at most "
              + SourceControlRepositorySetting.REPOSITORY_MAX_LENGTH
              + " characters");
    }
    String accessToken = command.getAccessToken();
    if (accessToken != null && accessToken.length() > SourceControlRepositorySetting.TOKEN_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Access token must be at most "
              + SourceControlRepositorySetting.TOKEN_MAX_LENGTH
              + " characters");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    SourceControlRepositorySetting setting =
        settingRepository
            .findByScrumTeamId(command.getScrumTeamId())
            .map(
                existing -> {
                  existing.update(owner, repository, accessToken, now);
                  return existing;
                })
            .orElseGet(
                () ->
                    SourceControlRepositorySetting.builder()
                        .id(snowflakeIdGenerator.nextIdValue())
                        .scrumTeamId(command.getScrumTeamId())
                        .owner(owner)
                        .repository(repository)
                        .accessToken(accessToken)
                        .createdAt(now)
                        .updatedAt(now)
                        .build());
    settingRepository.save(setting);
    return SourceControlRepositorySettingResponse.from(setting);
  }
}
