package undecided.agiloom.requirementBacklog.internal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理リポジトリ設定を保存するコマンド（UC-BL-025、Issue #1131）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class SaveSourceControlRepositorySettingCommand {
  @NonNull private SnowflakeId scrumTeamId;
  @NonNull private String owner;
  @NonNull private String repository;

  /** アクセストークン。更新時に null の場合は既存のトークンを保持します。 */
  private @Nullable String accessToken;

  @NonNull private SnowflakeId actorEmployeeId;
}
