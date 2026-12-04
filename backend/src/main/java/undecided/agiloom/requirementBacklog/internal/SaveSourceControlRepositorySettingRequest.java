package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;

/** ソース管理リポジトリ設定の保存リクエスト（UC-BL-025、Issue #1131）。 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class SaveSourceControlRepositorySettingRequest {

  @NotBlank private String actorEmployeeId;

  @NotBlank
  @Size(max = SourceControlRepositorySetting.OWNER_MAX_LENGTH)
  private String owner;

  @NotBlank
  @Size(max = SourceControlRepositorySetting.REPOSITORY_MAX_LENGTH)
  private String repository;

  /** アクセストークン。更新時に省略（null）した場合は既存のトークンを保持します。 */
  @Size(max = SourceControlRepositorySetting.TOKEN_MAX_LENGTH)
  @Nullable private String accessToken;
}
