package undecided.jobmanagement.jobdefinition.spi.jobdefinition;

import jakarta.persistence.Embeddable;
import org.jspecify.annotations.Nullable;

@Embeddable
public class ExecutionConstraint {

  private @Nullable Integer maxConcurrentExecutions;
  private @Nullable Integer timeoutSeconds;

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ExecutionConstraint() {}

  public ExecutionConstraint(@Nullable Integer maxConcurrentExecutions, @Nullable Integer timeoutSeconds) {
    this.maxConcurrentExecutions = maxConcurrentExecutions;
    this.timeoutSeconds = timeoutSeconds;
  }

  public static ExecutionConstraint of(@Nullable Integer maxConcurrentExecutions, @Nullable Integer timeoutSeconds) {
    return new ExecutionConstraint(maxConcurrentExecutions, timeoutSeconds);
  }

  public @Nullable Integer getMaxConcurrentExecutions() {
    return maxConcurrentExecutions;
  }

  public @Nullable Integer getTimeoutSeconds() {
    return timeoutSeconds;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    ExecutionConstraint that = (ExecutionConstraint) o;
    return java.util.Objects.equals(maxConcurrentExecutions, that.maxConcurrentExecutions) &&
        java.util.Objects.equals(timeoutSeconds, that.timeoutSeconds);
  }

  @Override
  public int hashCode() {
    return java.util.Objects.hash(maxConcurrentExecutions, timeoutSeconds);
  }
}
