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
@DisplayName("Sprint Review（INF-SR-01）エンティティの単体テスト（UC-SR-001・UC-SR-002・UC-SR-003）")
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

  // ---- UC-SR-003 Review参加者を登録する ----

  private static final LocalDateTime REGISTERED_AT = LocalDateTime.of(2026, 12, 12, 10, 0);

  private static ReviewParticipant participant(long id, String name, ReviewParticipantRole role) {
    return ReviewParticipant.create(SnowflakeId.of(id), null, name, role, REGISTERED_AT);
  }

  @Test
  @DisplayName("開始直後のSprint Reviewは、Review参加者を持たない")
  void startShouldHaveNoParticipants() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);

    assertThat(review.getParticipants()).isEmpty();
  }

  @Test
  @DisplayName("準備中のSprint Reviewに参加者を登録したとき、参加者を保持し、更新日時は登録日時になる（UC-SR-003 後置条件1）")
  void registerParticipantsShouldHoldParticipants() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    ReviewParticipant po = participant(9101L, "山田 太郎", ReviewParticipantRole.PRODUCT_OWNER);

    review.registerParticipants(List.of(po), REGISTERED_AT);

    assertThat(review.getParticipants()).containsExactly(po);
    assertThat(review.getUpdatedAt()).isEqualTo(REGISTERED_AT);
    assertThat(review.getCreatedAt()).isEqualTo(NOW);
    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARING);
  }

  @Test
  @DisplayName("準備完了のSprint Reviewにも参加者を登録でき、状態は変わらない（SR-02 から呼ばれる UC-SR-002 基本フロー7）")
  void registerParticipantsShouldBeAllowedWhenPrepared() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    review.prepare(null, List.of(demoTarget()), List.of(), PREPARED_AT);
    ReviewParticipant po = participant(9101L, "山田 太郎", ReviewParticipantRole.PRODUCT_OWNER);

    review.registerParticipants(List.of(po), REGISTERED_AT);

    assertThat(review.getParticipants()).containsExactly(po);
    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARED);
  }

  @Test
  @DisplayName("参加者を追加で登録したとき、登録済みの参加者は残り、新しい参加者が加わる（追加型の登録）")
  void registerParticipantsShouldAppendToRegistered() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    ReviewParticipant po = participant(9101L, "山田 太郎", ReviewParticipantRole.PRODUCT_OWNER);
    ReviewParticipant stakeholder =
        participant(9102L, "顧客 花子", ReviewParticipantRole.STAKEHOLDER);
    review.registerParticipants(List.of(po), REGISTERED_AT);

    review.registerParticipants(List.of(stakeholder), REGISTERED_AT.plusHours(1));

    assertThat(review.getParticipants()).containsExactly(po, stakeholder);
    assertThat(review.getUpdatedAt()).isEqualTo(REGISTERED_AT.plusHours(1));
  }

  @Test
  @DisplayName("登録済みの参加者と同じ名前の参加者を登録したとき、IllegalArgumentExceptionとなり何も変わらない（INF-SR-02 の同一性）")
  void registerParticipantsShouldRejectNameDuplicatedWithRegistered() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    ReviewParticipant po = participant(9101L, "山田 太郎", ReviewParticipantRole.PRODUCT_OWNER);
    review.registerParticipants(List.of(po), REGISTERED_AT);

    assertThatThrownBy(
            () ->
                review.registerParticipants(
                    List.of(participant(9102L, "山田 太郎", ReviewParticipantRole.STAKEHOLDER)),
                    REGISTERED_AT.plusHours(1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(review.getParticipants()).containsExactly(po);
    assertThat(review.getUpdatedAt()).isEqualTo(REGISTERED_AT);
  }

  @Test
  @DisplayName("同じ名前の参加者を一度に2人登録したとき、IllegalArgumentExceptionとなり何も登録しない")
  void registerParticipantsShouldRejectNameDuplicatedInRequest() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);

    assertThatThrownBy(
            () ->
                review.registerParticipants(
                    List.of(
                        participant(9101L, "山田 太郎", ReviewParticipantRole.PRODUCT_OWNER),
                        participant(9102L, "山田 太郎", ReviewParticipantRole.STAKEHOLDER)),
                    REGISTERED_AT))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(review.getParticipants()).isEmpty();
    assertThat(review.getUpdatedAt()).isEqualTo(NOW);
  }

  @ParameterizedTest(name = "{0} のSprint Reviewには参加者を登録できない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "IN_PROGRESS", "COMPLETED"})
  @DisplayName("準備中・準備完了以外の状態で参加者を登録したとき、IllegalStateExceptionとなり何も登録しない")
  void registerParticipantsShouldRejectOtherStatuses(SprintReviewStatus status) {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    // 現在の公開操作では準備中・準備完了以外へ遷移できないため、状態だけを直接設定して判定を確かめる
    ReflectionTestUtils.setField(review, "status", status);

    assertThatThrownBy(
            () ->
                review.registerParticipants(
                    List.of(participant(9101L, "山田 太郎", ReviewParticipantRole.PRODUCT_OWNER)),
                    REGISTERED_AT))
        .isInstanceOf(IllegalStateException.class);
    assertThat(review.getParticipants()).isEmpty();
    assertThat(review.getStatus()).isEqualTo(status);
  }

  @ParameterizedTest(name = "{0} のとき参加者登録の状態検証は例外にならない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"PREPARING", "PREPARED"})
  @DisplayName("準備中・準備完了のSprint Reviewは、参加者を登録できる状態と判定される")
  void requireParticipantsRegistrableShouldAcceptPreparingAndPrepared(SprintReviewStatus status) {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    ReflectionTestUtils.setField(review, "status", status);

    review.requireParticipantsRegistrable();
  }

  @ParameterizedTest(name = "{0} のとき参加者登録の状態検証は例外になる")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "IN_PROGRESS", "COMPLETED"})
  @DisplayName("準備中・準備完了以外のSprint Reviewは、参加者を登録できない状態と判定される")
  void requireParticipantsRegistrableShouldRejectOtherStatuses(SprintReviewStatus status) {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    ReflectionTestUtils.setField(review, "status", status);

    assertThatThrownBy(review::requireParticipantsRegistrable)
        .isInstanceOf(IllegalStateException.class);
  }

  // ---- UC-SR-005 Sprint成果を確認する ----

  @ParameterizedTest(name = "{0} のとき成果確認の状態検証は例外にならない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"PREPARED", "IN_PROGRESS", "COMPLETED"})
  @DisplayName("準備完了・開催中・完了のSprint Reviewは、成果を確認できる状態と判定される（UC-SR-005 前置条件）")
  void requireOutcomeConfirmableShouldAcceptPreparedAndLater(SprintReviewStatus status) {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    // 現在の公開操作では準備中・準備完了以外へ遷移できないため、状態だけを直接設定して判定を確かめる
    ReflectionTestUtils.setField(review, "status", status);

    review.requireOutcomeConfirmable();

    assertThat(review.getStatus()).isEqualTo(status);
  }

  @ParameterizedTest(name = "{0} のとき成果確認の状態検証は例外になる")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "PREPARING"})
  @DisplayName("未準備・準備中のSprint Reviewは、成果を確認できない状態と判定される（UC-SR-005 前置条件 UC-SR-002 完了）")
  void requireOutcomeConfirmableShouldRejectBeforePrepared(SprintReviewStatus status) {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    ReflectionTestUtils.setField(review, "status", status);

    assertThatThrownBy(review::requireOutcomeConfirmable)
        .isInstanceOf(IllegalStateException.class);
    assertThat(review.getStatus()).isEqualTo(status);
  }

  @Test
  @DisplayName("準備したSprint Reviewは、公開操作だけで成果を確認できる状態になる（UC-SR-002 → UC-SR-005）")
  void requireOutcomeConfirmableShouldAcceptAfterPrepare() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    assertThatThrownBy(review::requireOutcomeConfirmable)
        .isInstanceOf(IllegalStateException.class);

    review.prepare(null, List.of(), List.of(), PREPARED_AT);

    review.requireOutcomeConfirmable();
  }

  // ---- UC-SR-007 ステークホルダーフィードバックを記録する ----

  @Test
  @DisplayName("開催中（IN_PROGRESS）のSprint Reviewは、フィードバックを記録できる状態と判定される（UC-SR-007 前置条件）")
  void requireFeedbackRecordableShouldAcceptInProgress() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    // 現在の公開操作では開催中へ遷移できないため、状態だけを直接設定して判定を確かめる
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);

    review.requireFeedbackRecordable();

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.IN_PROGRESS);
  }

  @ParameterizedTest(name = "{0} のときフィードバック記録の状態検証は例外になる")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "PREPARING", "PREPARED", "COMPLETED"})
  @DisplayName("開催中以外のSprint Reviewは、フィードバックを記録できない状態と判定される（UC-SR-007 前置条件「実施中」）")
  void requireFeedbackRecordableShouldRejectOtherThanInProgress(SprintReviewStatus status) {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    ReflectionTestUtils.setField(review, "status", status);

    assertThatThrownBy(review::requireFeedbackRecordable)
        .isInstanceOf(IllegalStateException.class);
    assertThat(review.getStatus()).isEqualTo(status);
  }

  // ---- UC-SR-012 Reviewの決定事項を記録する ----

  @Test
  @DisplayName("開催中（IN_PROGRESS）のSprint Reviewは、決定事項を記録できる状態と判定される（UC-SR-012 前置条件）")
  void requireDecisionRecordableShouldAcceptInProgress() {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    // 現在の公開操作では開催中へ遷移できないため、状態だけを直接設定して判定を確かめる
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);

    review.requireDecisionRecordable();

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.IN_PROGRESS);
  }

  @ParameterizedTest(name = "{0} のとき決定事項記録の状態検証は例外になる")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "PREPARING", "PREPARED", "COMPLETED"})
  @DisplayName("開催中以外のSprint Reviewは、決定事項を記録できない状態と判定される（UC-SR-012 前置条件「実施中」）")
  void requireDecisionRecordableShouldRejectOtherThanInProgress(SprintReviewStatus status) {
    SprintReview review = SprintReview.start(REVIEW_ID, SPRINT_ID, REVIEW_DATE, NOW);
    ReflectionTestUtils.setField(review, "status", status);

    assertThatThrownBy(review::requireDecisionRecordable)
        .isInstanceOf(IllegalStateException.class);
    assertThat(review.getStatus()).isEqualTo(status);
  }
}
