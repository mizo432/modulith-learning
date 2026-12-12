package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** 既存Story更新リクエスト（UC-SR-011）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class UpdateExistingStoriesRequest {

  /** 変更する従業員の ID（必須。チームの PO であることを検証する、制約3）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 変更（1 件以上。並び順のまま記録し、応答も同じ順で返す、代替フロー3a）。 */
  @NotEmpty private @Nullable List<@Valid @NotNull Change> changes;

  /** 1 項目への変更。 */
  @Data
  @NoArgsConstructor
  static class Change {

    /** 対象の種別のコード値（必須。定義にない値・表示ラベルは 400、ADR-003）。 */
    @NotBlank private @Nullable String itemType;

    /** 対象の ID（必須。数値でなければ 400）。 */
    @NotBlank private @Nullable String itemId;

    /** 変更内容（必須、基本フロー4）。 */
    @NotBlank private @Nullable String changeContent;
  }
}
