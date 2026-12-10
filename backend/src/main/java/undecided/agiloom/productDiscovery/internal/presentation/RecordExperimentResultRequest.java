package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 実験結果記録リクエスト（UC-DIS-026）。結果・学びは項目辞書 2.6 の TEXT（無制限）のため長さ制約を付けない。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecordExperimentResultRequest {
  /** 実施結果。 */
  @NotBlank private String result;

  /** 学び。 */
  private String learning;
}
