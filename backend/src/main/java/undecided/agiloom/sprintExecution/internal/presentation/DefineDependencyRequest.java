package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyType;

/** 依存関係定義リクエスト（UC-SP-012）。ID は JSON では文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DefineDependencyRequest {

  /** 依存先の Sprint Backlog項目ID（必須）。 */
  @NotBlank private @Nullable String targetItemId;

  /** 依存関係の種類（必須。BLOCKS: 依存元が先行、REQUIRES: 依存先が先行、RELATES_TO: 順序なし）。 */
  @NotNull private @Nullable DependencyType dependencyType;

  /** 依存関係の説明（任意）。 */
  @Size(max = Dependency.DESCRIPTION_MAX_LENGTH)
  private @Nullable String description;

  /** 依存関係を定義する従業員のID（必須、EVT-SP-010 の定義者）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
