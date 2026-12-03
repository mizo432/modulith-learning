package undecided.jobmanagement.jobdefinition.spi.jobdefinition.dto;

import lombok.Getter;
import lombok.Setter;
import org.jspecify.annotations.Nullable;

@Getter
@Setter
// サービスが setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
public class JobDefinitionDTO {

  private String id;
  private String jobCode;
  private @Nullable String version;
  private @Nullable String parameterSpec;
  private @Nullable Integer maxConcurrentExecutions;
  private @Nullable Integer timeoutSeconds;
  private Boolean isActive;
  private @Nullable String createdAt;
  private @Nullable String updatedAt;
  private @Nullable String createdBy;
  private @Nullable String updatedBy;
}
