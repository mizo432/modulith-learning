package undecided.agiloom.releaseManagement.internal;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.Retrospective;

/**
 * レトロスペクティブ記録リクエスト（UC-AD-017 基本フロー3）。ID は文字列で受け取る。Keep・Problem・Try がすべて未入力の場合の拒否
 * （制約1）はドメインで行う。
 */
@Data
@NoArgsConstructor
class RecordRetrospectiveRequest {

  /** 記録する従業員の ID（必須。スプリントが属するプロダクトの SM または開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 開催日時（必須、INF-AD-08、docs/plans/issue-790-plan.md R5）。 */
  @NotNull private @Nullable LocalDateTime heldAt;

  /** Keep（任意、UC-AD-017 制約2）。空白だけの場合は未入力として扱う。 */
  @Size(max = Retrospective.KEEP_MAX_LENGTH)
  private @Nullable String keep;

  /** Problem（任意、UC-AD-017 制約2）。空白だけの場合は未入力として扱う。 */
  @Size(max = Retrospective.PROBLEM_MAX_LENGTH)
  private @Nullable String problem;

  /** Try（任意、UC-AD-017 制約2。改善アクションの入力）。JSON では try、Java の予約語を避けて tryItem とする。 */
  @JsonProperty("try")
  @Size(max = Retrospective.TRY_MAX_LENGTH)
  private @Nullable String tryItem;

  /** 参加者数（任意、INF-AD-08）。 */
  @Min(Retrospective.PARTICIPANT_COUNT_MIN)
  private @Nullable Integer participantCount;
}
