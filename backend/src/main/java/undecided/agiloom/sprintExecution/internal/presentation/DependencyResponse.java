package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.supporting.snowflake.SnowflakeId;

/** 依存関係のレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DependencyResponse {
  private String id;
  private String sourceItemId;
  private String targetItemId;
  private DependencyType dependencyType;
  private @Nullable String description;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  /** 依存関係エンティティから応答を作る。 */
  public static DependencyResponse from(Dependency dependency) {
    return DependencyResponse.builder()
        .id(text(dependency.getId()))
        .sourceItemId(text(dependency.getSourceItemId()))
        .targetItemId(text(dependency.getTargetItemId()))
        .dependencyType(dependency.getDependencyType())
        .description(dependency.getDescription())
        .createdAt(dependency.getCreatedAt())
        .updatedAt(dependency.getUpdatedAt())
        .build();
  }

  private static String text(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }
}
