package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipant;

/** Review 参加者登録リクエスト（UC-SR-003）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class RegisterReviewParticipantsRequest {

  /** 登録を操作する従業員の ID（必須。チームの PO・SM であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 登録する参加者（必須、1 人以上）。 */
  @NotNull
  @Size(min = 1)
  private @Nullable List<@Valid @NotNull Participant> participants;

  /** 登録する参加者（INF-SR-02）。 */
  @Data
  @NoArgsConstructor
  static class Participant {

    /** 選択した従業員の ID（任意。新規に入力した参加者は省略する、代替フロー2a・2b）。 */
    private @Nullable String employeeId;

    /** 参加者名（必須）。 */
    @NotBlank
    @Size(max = ReviewParticipant.NAME_MAX_LENGTH)
    private @Nullable String name;

    /**
     * 役割のコード値（必須）。定義にない値は {@link IllegalArgumentException}（400）とするため、enum ではなく文字列で
     * 受け取る。
     */
    @NotBlank private @Nullable String role;
  }
}
