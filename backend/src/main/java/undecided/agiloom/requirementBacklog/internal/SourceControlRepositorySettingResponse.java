package undecided.agiloom.requirementBacklog.internal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ソース管理リポジトリ設定の表示情報（UC-BL-025、Issue #1131）。
 *
 * <p>アクセストークン自体は含めず、設定済みかどうか（tokenConfigured）だけを返します。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class SourceControlRepositorySettingResponse {
  private SnowflakeId scrumTeamId;
  @Nullable private String owner;
  @Nullable private String repository;
  private boolean tokenConfigured;

  static SourceControlRepositorySettingResponse from(SourceControlRepositorySetting setting) {
    return SourceControlRepositorySettingResponse.builder()
        .scrumTeamId(setting.getScrumTeamId())
        .owner(setting.getOwner())
        .repository(setting.getRepository())
        .tokenConfigured(setting.hasAccessToken())
        .build();
  }

  static SourceControlRepositorySettingResponse notConfigured(SnowflakeId scrumTeamId) {
    return SourceControlRepositorySettingResponse.builder()
        .scrumTeamId(scrumTeamId)
        .owner(null)
        .repository(null)
        .tokenConfigured(false)
        .build();
  }
}
