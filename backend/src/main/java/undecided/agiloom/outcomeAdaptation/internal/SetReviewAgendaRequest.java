package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgenda;

/** Review議題設定リクエスト（UC-SR-004）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class SetReviewAgendaRequest {

  /** 議題を設定する従業員の ID（必須。チームの PO または SM であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 設定する議題（必須）。並び順がそのまま議題の順序になる。 */
  @NotNull private @Nullable List<@Valid @NotNull AgendaItem> agendaItems;

  /** Review議題（INF-SR-03）。 */
  @Data
  @NoArgsConstructor
  static class AgendaItem {

    /** 区分のコード値（必須。定義にない値・表示ラベルは 400、ADR-003）。 */
    @NotBlank private @Nullable String agendaType;

    /** 議題名（必須）。 */
    @NotBlank
    @Size(max = ReviewAgenda.TITLE_MAX_LENGTH)
    private @Nullable String title;

    /** 説明（任意）。 */
    private @Nullable String description;
  }
}
