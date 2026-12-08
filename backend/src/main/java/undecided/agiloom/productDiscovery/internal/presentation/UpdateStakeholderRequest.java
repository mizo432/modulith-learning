package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.Stakeholder;

/** ステークホルダー更新リクエスト（UC-DIS-015）。検証ルールは登録時と同じ。コード形式の検証はコマンドサービスで行う。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateStakeholderRequest {
  @NotBlank
  @Size(max = Stakeholder.NAME_MAX_LENGTH)
  private String name;

  @Size(max = Stakeholder.ORGANIZATION_MAX_LENGTH)
  private String organization;

  @Size(max = Stakeholder.INTEREST_MAX_LENGTH)
  private String interest;

  @Size(max = Stakeholder.CATEGORY_CODE_MAX_LENGTH)
  private String impactScope;

  @NotBlank
  @Size(max = Stakeholder.CATEGORY_CODE_MAX_LENGTH)
  private String contactMethod;
}
