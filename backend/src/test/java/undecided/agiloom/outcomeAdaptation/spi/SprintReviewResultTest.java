package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("Sprint Review（INF-SR-01）の結果確認の前置条件の単体テスト（UC-SR-014）")
class SprintReviewResultTest {

  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime ENDED_AT = LocalDateTime.of(2026, 12, 12, 17, 0);

  private static SprintReview reviewIn(SprintReviewStatus status) {
    SprintReview review =
        SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
    // 現在の公開操作では開催中へ遷移できないため、状態だけを直接設定する
    ReflectionTestUtils.setField(review, "status", status);
    return review;
  }

  @Test
  @DisplayName("終了（UC-SR-013）で完了したSprint Reviewは、結果を確認できる（前置条件「Sprint Reviewが完了していること」）")
  void completedReviewShouldBeResultConfirmable() {
    SprintReview review = reviewIn(SprintReviewStatus.IN_PROGRESS);
    review.end(ENDED_AT);

    review.requireResultConfirmable();

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.COMPLETED);
  }

  @ParameterizedTest(name = "{0} のSprint Reviewは結果を確認できない")
  @EnumSource(value = SprintReviewStatus.class, names = "COMPLETED", mode = EnumSource.Mode.EXCLUDE)
  @DisplayName("完了していないSprint Reviewの結果を確認しようとしたとき、IllegalStateExceptionとなる（成果確認と異なり、準備完了・開催中も拒否する）")
  void shouldRejectWhenNotCompleted(SprintReviewStatus status) {
    SprintReview review = reviewIn(status);

    assertThatThrownBy(review::requireResultConfirmable).isInstanceOf(IllegalStateException.class);
  }
}
