package undecided.agiloom.qualityVerification.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done 定義リクエスト（UC-QL-001 基本フロー3〜5）。ID は文字列で受け取る。
 *
 * <p>必須（空白だけは未入力）と最大文字数をここで検証する（UC-QL-001 制約1・2、代替フロー3a）。最大文字数は {@link DefinitionOfDone} の
 * 定数を参照する（ADR-002）。同じ規則はドメインでも検証する。
 */
@Data
@NoArgsConstructor
class DefineDefinitionOfDoneRequest {

  /** 定義する従業員の ID（必須。チームの SM または開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** タイトル（必須、INF-QL-01）。 */
  @NotBlank
  @Size(max = DefinitionOfDone.TITLE_MAX_LENGTH)
  private @Nullable String title;

  /** 完成基準の項目（必須、1 件以上、入力の順、UC-QL-001 制約1・2）。 */
  @NotEmpty
  private @Nullable List<@NotBlank @Size(max = DefinitionOfDone.CRITERION_MAX_LENGTH) String>
      criteria;

  /**
   * リクエストをコマンドに変換する。Bean Validation で必須項目を確かめた後に呼ぶ。
   *
   * @throws NumberFormatException 操作者の ID が数値でない場合
   */
  DefineDefinitionOfDoneCommand toCommand(SnowflakeId scrumTeamId) {
    return new DefineDefinitionOfDoneCommand(
        scrumTeamId,
        Objects.requireNonNull(title),
        List.copyOf(Objects.requireNonNull(criteria)),
        RequestIds.of(Objects.requireNonNull(actorEmployeeId)));
  }
}
