package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionStatus;

/**
 * 改善アクション更新リクエスト（UC-AD-020 基本フロー4）。ID は文字列で受け取る。
 *
 * <p>修正できるのは進捗と状態だけで、アクション名・内容・担当者・期限は受け取らない（docs/plans/issue-793-plan.md P4）。状態は
 * コード値で受け取る（ADR-003）。進捗の最大文字数は ImprovementAction の定数を参照する（ADR-002）。
 */
@Data
@NoArgsConstructor
class UpdateImprovementActionRequest {

  /** 更新する従業員の ID（必須。レトロスペクティブのスプリントが属するプロダクトの SM または開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 進捗（必須、UC-AD-020 制約1・代替フロー4a、P1・P2）。 */
  @NotBlank
  @Size(max = ImprovementAction.PROGRESS_MAX_LENGTH)
  private @Nullable String progress;

  /** 更新後の状態（必須、INF-AD-09 状態。遷移ルールはドメインで検証する、制約2）。 */
  @NotNull private @Nullable ImprovementActionStatus status;
}
