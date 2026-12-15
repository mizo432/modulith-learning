package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;

/** 改善アクション記録リクエスト（UC-AD-019 基本フロー3）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class RecordImprovementActionRequest {

  /** 記録する従業員の ID（必須。レトロスペクティブのスプリントが属するプロダクトの SM または開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** アクション名（必須、INF-AD-09、docs/plans/issue-792-plan.md R2）。 */
  @NotBlank
  @Size(max = ImprovementAction.NAME_MAX_LENGTH)
  private @Nullable String name;

  /** 内容（UC-AD-019 の「改善アクション」。必須・最大文字数は制約1・制約2、R1）。 */
  @NotBlank
  @Size(max = ImprovementAction.CONTENT_MAX_LENGTH)
  private @Nullable String content;

  /** 担当者の名前（必須、UC-AD-019 制約1、R5）。 */
  @NotBlank
  @Size(max = ImprovementAction.ASSIGNEE_MAX_LENGTH)
  private @Nullable String assignee;

  /** 期限（必須、BUC-AD-08 制約1、R4）。 */
  @NotNull private @Nullable LocalDate dueDate;
}
