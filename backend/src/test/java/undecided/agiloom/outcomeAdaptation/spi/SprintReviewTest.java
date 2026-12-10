package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("Sprint Review（INF-SR-01）エンティティの単体テスト（UC-SR-001・UC-SR-002）")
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

  // ---- UC-SR-002 Sprint Reviewを準備する ----

  private static final LocalDateTime PREPARED_AT = LocalDateTime.of(2026, 12, 11, 15, 0);

  private static SprintReviewDemoTarget demoTarget() {
    return SprintReviewDemoTarget.create(
        SnowflakeId.of(9001L), "検索機能", "全文検索のデモ", SnowflakeId.of(3001L));
  }

  private static SprintReviewIncompleteItem incompleteItem() {
    return SprintReviewIncompleteItem.create(
        SnowflakeId.of(9002L), SnowflakeId.of(3002L), "外部APIの仕様確定待ち");
  }

  @Test
  @DisplayName("準備中のSprint Reviewを準備したとき、準備完了（PREPARED）になり、成果・デモ対象・未完了理由を保持する（UC-SR-002 後置条件1・2）")
  void prepareShouldBecomePreparedAndHoldPreparation() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);

    review.prepare("検索機能を完成させた", List.of(demoTarget()), List.of(incompleteItem()), PREPARED_AT);

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARED);
    assertThat(review.getSummary()).isEqualTo("検索機能を完成させた");
    assertThat(review.getDemoTargets())
        .singleElement()
        .satisfies(
            target -> {
              assertThat(target.getId()).isEqualTo(SnowflakeId.of(9001L));
              assertThat(target.getIncrementName()).isEqualTo("検索機能");
              assertThat(target.getDescription()).isEqualTo("全文検索のデモ");
              assertThat(target.getSprintBacklogItemId()).isEqualTo(SnowflakeId.of(3001L));
            });
    assertThat(review.getIncompleteItems())
        .singleElement()
        .satisfies(
            item -> {
              assertThat(item.getId()).isEqualTo(SnowflakeId.of(9002L));
              assertThat(item.getSprintBacklogItemId()).isEqualTo(SnowflakeId.of(3002L));
              assertThat(item.getReason()).isEqualTo("外部APIの仕様確定待ち");
            });
  }

  @Test
  @DisplayName("準備したとき、更新日時は準備日時になり、作成日時は変わらない")
  void prepareShouldUpdateUpdatedAtOnly() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);

    review.prepare(null, List.of(demoTarget()), List.of(), PREPARED_AT);

    assertThat(review.getUpdatedAt()).isEqualTo(PREPARED_AT);
    assertThat(review.getCreatedAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("成果（summary）は任意で、未指定でも準備できる（物理モデル summary TEXT NULL）")
  void prepareShouldAllowNullSummary() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);

    review.prepare(null, List.of(demoTarget()), List.of(), PREPARED_AT);

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARED);
    assertThat(review.getSummary()).isNull();
  }

  @Test
  @DisplayName("開始直後のSprint Reviewは、成果・デモ対象・未完了理由を持たない")
  void startShouldHaveNoPreparation() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);

    assertThat(review.getSummary()).isNull();
    assertThat(review.getDemoTargets()).isEmpty();
    assertThat(review.getIncompleteItems()).isEmpty();
  }

  @Test
  @DisplayName("準備完了のSprint Reviewを再び準備したとき、IllegalStateExceptionとなり、最初の準備内容と更新日時が保たれる")
  void prepareTwiceShouldBeRejectedAndKeepFirstPreparation() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    review.prepare("1回目", List.of(demoTarget()), List.of(), PREPARED_AT);

    assertThatThrownBy(
            () ->
                review.prepare(
                    "2回目", List.of(), List.of(incompleteItem()), PREPARED_AT.plusHours(1)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARED);
    assertThat(review.getSummary()).isEqualTo("1回目");
    assertThat(review.getDemoTargets()).hasSize(1);
    assertThat(review.getIncompleteItems()).isEmpty();
    assertThat(review.getUpdatedAt()).isEqualTo(PREPARED_AT);
  }

  @ParameterizedTest(name = "{0} のSprint Reviewは準備できない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "IN_PROGRESS", "COMPLETED"})
  @DisplayName("準備中以外の状態から準備したとき、IllegalStateExceptionとなり状態は変わらない（TR-SR-02 準備中→準備完了のみ）")
  void prepareShouldRejectOtherStatuses(SprintReviewStatus status) {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    // 現在の公開操作では準備中・準備完了以外へ遷移できないため、状態だけを直接設定して遷移元の判定を確かめる
    ReflectionTestUtils.setField(review, "status", status);

    assertThatThrownBy(() -> review.prepare("成果", List.of(demoTarget()), List.of(), PREPARED_AT))
        .isInstanceOf(IllegalStateException.class);
    assertThat(review.getStatus()).isEqualTo(status);
    assertThat(review.getDemoTargets()).isEmpty();
  }

  @Test
  @DisplayName("インクリメント名の最大文字数は200（項目辞書の名称系の既定値に合わせた設計判断）")
  void incrementNameMaxLengthIs200() {
    assertThat(SprintReviewDemoTarget.INCREMENT_NAME_MAX_LENGTH).isEqualTo(200);
  }
}
