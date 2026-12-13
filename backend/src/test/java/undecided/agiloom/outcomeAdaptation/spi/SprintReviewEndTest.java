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
@DisplayName("Sprint Review（INF-SR-01）の終了の単体テスト（UC-SR-013、TR-SR-04）")
class SprintReviewEndTest {

  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final LocalDate REVIEW_DATE = LocalDate.of(2026, 12, 10);
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime ENDED_AT = LocalDateTime.of(2026, 12, 12, 17, 0);

  private static SprintReview reviewIn(SprintReviewStatus status) {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, STARTED_AT);
    // 現在の公開操作では開催中へ遷移できないため、状態だけを直接設定する
    ReflectionTestUtils.setField(review, "status", status);
    return review;
  }

  @Test
  @DisplayName("開催中のSprint Reviewを終了したとき、状態は完了（COMPLETED）になり、更新日時は終了日時になる（基本フロー6・7、後置条件1）")
  void endShouldBecomeCompleted() {
    SprintReview review = reviewIn(SprintReviewStatus.IN_PROGRESS);

    review.end(ENDED_AT);

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.COMPLETED);
    assertThat(review.getUpdatedAt()).isEqualTo(ENDED_AT);
  }

  @Test
  @DisplayName("終了したとき、ID・対象Sprint・開催日・作成日時は変わらない")
  void endShouldKeepIdentityAndCreatedAt() {
    SprintReview review = reviewIn(SprintReviewStatus.IN_PROGRESS);

    review.end(ENDED_AT);

    assertThat(review.getId()).isEqualTo(REVIEW_ID);
    assertThat(review.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(review.getReviewDate()).isEqualTo(REVIEW_DATE);
    assertThat(review.getCreatedAt()).isEqualTo(STARTED_AT);
  }

  @ParameterizedTest(name = "{0} のSprint Reviewは終了できない")
  @EnumSource(value = SprintReviewStatus.class, names = "IN_PROGRESS", mode = EnumSource.Mode.EXCLUDE)
  @DisplayName("開催中でないSprint Reviewを終了したとき、IllegalStateExceptionとなり、状態と更新日時は変わらない（前置条件「実施中」、TR-SR-04）")
  void endShouldRejectWhenNotInProgress(SprintReviewStatus status) {
    SprintReview review = reviewIn(status);

    assertThatThrownBy(() -> review.end(ENDED_AT))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining(String.valueOf(SPRINT_ID.value()))
        .hasMessageContaining(status.name());
    assertThat(review.getStatus()).isEqualTo(status);
    assertThat(review.getUpdatedAt()).isEqualTo(STARTED_AT);
  }

  @Test
  @DisplayName("完了したSprint Reviewでも、Sprintの成果は確認できる（後置条件2「結果を後から参照できる」）")
  void completedReviewShouldRemainOutcomeConfirmable() {
    SprintReview review = reviewIn(SprintReviewStatus.IN_PROGRESS);
    review.end(ENDED_AT);

    review.requireOutcomeConfirmable();

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.COMPLETED);
  }
}
