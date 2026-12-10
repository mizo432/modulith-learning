package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("Sprint Review（INF-SR-01）エンティティの単体テスト（UC-SR-001）")
class SprintReviewTest {

  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final LocalDate REVIEW_DATE = LocalDate.of(2026, 12, 10);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 30);

  @Test
  @DisplayName("Sprint Reviewを開始したとき、状態は準備中（PREPARING）になる（UC-SR-001 後置条件2）")
  void startShouldBePreparing() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARING);
  }

  @Test
  @DisplayName("Sprint Reviewを開始したとき、ID・対象Sprint・開催日・作成更新日時を保持し、未削除・version未設定である")
  void startShouldHoldGivenValues() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);

    assertThat(review.getId()).isEqualTo(REVIEW_ID);
    assertThat(review.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(review.getReviewDate()).isEqualTo(REVIEW_DATE);
    assertThat(review.getCreatedAt()).isEqualTo(NOW);
    assertThat(review.getUpdatedAt()).isEqualTo(NOW);
    assertThat(review.getDeletedAt()).isNull();
    assertThat(review.getVersion()).isNull();
  }

  @Test
  @DisplayName("状態コード値の最大文字数は20（物理モデルの enum 規約 VARCHAR(20)）")
  void statusMaxLengthIs20() {
    assertThat(SprintReview.STATUS_MAX_LENGTH).isEqualTo(20);
  }

  @Test
  @DisplayName("すべての状態コード値が状態列の最大文字数に収まる")
  void allStatusCodesFitInStatusColumn() {
    for (SprintReviewStatus status : SprintReviewStatus.values()) {
      assertThat(status.name().length()).isLessThanOrEqualTo(SprintReview.STATUS_MAX_LENGTH);
    }
  }
}
