package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.Usage;

/** 利用状況確認リクエスト（UC-AD-009 基本フロー2）。測定期間は yyyy-MM-dd で受け取る。 */
@Data
@NoArgsConstructor
class CheckUsageRequest {

  /** 機能名（必須、INF-AD-04）。 */
  @NotBlank
  @Size(max = Usage.FEATURE_NAME_MAX_LENGTH)
  private @Nullable String featureName;

  /** 測定期間開始（必須、INF-AD-04）。 */
  @NotNull private @Nullable LocalDate periodStart;

  /** 測定期間終了（必須、INF-AD-04）。 */
  @NotNull private @Nullable LocalDate periodEnd;
}
