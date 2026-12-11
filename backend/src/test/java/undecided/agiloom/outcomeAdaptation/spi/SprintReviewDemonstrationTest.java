package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("Sprint Review のデモの記録（UC-SR-006 インクリメントをデモする、INF-SR-04）の単体テスト")
class SprintReviewDemonstrationTest {

  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId SEARCH_TARGET_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId EXPORT_TARGET_ID = SnowflakeId.of(9002L);
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime PREPARED_AT = LocalDateTime.of(2026, 12, 11, 15, 0);
  private static final LocalDateTime DEMONSTRATED_AT = LocalDateTime.of(2026, 12, 12, 10, 0);
  private static final LocalDateTime DEMONSTRATED_AGAIN_AT = LocalDateTime.of(2026, 12, 12, 11, 0);

  private SprintReview review;

  /** デモ対象を2件準備し、開催中（IN_PROGRESS）にした Sprint Review。 */
  @BeforeEach
  void setUp() {
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 12), STARTED_AT);
    review.prepare(
        "検索機能と出力機能を完成させた",
        List.of(
            SprintReviewDemoTarget.create(
                SEARCH_TARGET_ID, "検索機能", "全文検索のデモ", SnowflakeId.of(3001L)),
            SprintReviewDemoTarget.create(
                EXPORT_TARGET_ID, "CSV出力", "CSV出力のデモ", SnowflakeId.of(3002L))),
        List.of(),
        PREPARED_AT);
    // 開催中への遷移は UC-SR-006 の範囲外のため、状態を直接設定する
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
  }

  private SprintReviewDemoTarget target(SnowflakeId id) {
    return review.getDemoTargets().stream()
        .filter(target -> target.getId().equals(id))
        .findFirst()
        .orElseThrow();
  }

  private void assertNotDemonstrated(SprintReviewDemoTarget target) {
    assertThat(target.getDemoOutcome()).isNull();
    assertThat(target.getDemoResult()).isNull();
    assertThat(target.getFailureReason()).isNull();
    assertThat(target.getDemonstratedAt()).isNull();
  }

  // ---- 記録の正常系 ----

  @Test
  @DisplayName("準備しただけのデモ対象は、成否・実施結果・失敗の理由・実施日時を持たない（未デモ）")
  void preparedTargetShouldNotBeDemonstrated() {
    assertNotDemonstrated(target(SEARCH_TARGET_ID));
    assertNotDemonstrated(target(EXPORT_TARGET_ID));
  }

  @Test
  @DisplayName("開催中に成功したデモを記録したとき、選んだデモ対象に説明・成功・実施結果・実施日時を記録する（基本フロー2・3・5・6）")
  void demonstrateShouldRecordSucceededDemo() {
    review.demonstrate(
        SEARCH_TARGET_ID,
        "キーワード検索を実演",
        DemoOutcome.SUCCEEDED,
        "検索結果が1秒以内に表示された",
        null,
        DEMONSTRATED_AT);

    SprintReviewDemoTarget target = target(SEARCH_TARGET_ID);
    assertThat(target.getDescription()).isEqualTo("キーワード検索を実演");
    assertThat(target.getDemoOutcome()).isEqualTo(DemoOutcome.SUCCEEDED);
    assertThat(target.getDemoResult()).isEqualTo("検索結果が1秒以内に表示された");
    assertThat(target.getFailureReason()).isNull();
    assertThat(target.getDemonstratedAt()).isEqualTo(DEMONSTRATED_AT);
  }

  @Test
  @DisplayName("デモを記録したとき、選ばなかったデモ対象は変わらない")
  void demonstrateShouldNotChangeOtherTargets() {
    review.demonstrate(
        SEARCH_TARGET_ID, null, DemoOutcome.SUCCEEDED, "表示された", null, DEMONSTRATED_AT);

    SprintReviewDemoTarget other = target(EXPORT_TARGET_ID);
    assertThat(other.getDescription()).isEqualTo("CSV出力のデモ");
    assertNotDemonstrated(other);
  }

  @Test
  @DisplayName("デモを記録したとき、Sprint Reviewの更新日時を実施日時にし、状態は開催中のまま")
  void demonstrateShouldUpdateReviewUpdatedAt() {
    review.demonstrate(
        SEARCH_TARGET_ID, null, DemoOutcome.SUCCEEDED, null, null, DEMONSTRATED_AT);

    assertThat(review.getUpdatedAt()).isEqualTo(DEMONSTRATED_AT);
    assertThat(review.getCreatedAt()).isEqualTo(STARTED_AT);
    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.IN_PROGRESS);
  }

  @Test
  @DisplayName("説明を省略（null）したとき、準備時の説明を残す。実施結果は任意で省略できる（INF-SR-04 説明・実施結果は任意）")
  void demonstrateWithoutDescriptionShouldKeepPreparedDescription() {
    review.demonstrate(
        SEARCH_TARGET_ID, null, DemoOutcome.SUCCEEDED, null, null, DEMONSTRATED_AT);

    SprintReviewDemoTarget target = target(SEARCH_TARGET_ID);
    assertThat(target.getDescription()).isEqualTo("全文検索のデモ");
    assertThat(target.getDemoOutcome()).isEqualTo(DemoOutcome.SUCCEEDED);
    assertThat(target.getDemoResult()).isNull();
    assertThat(target.getDemonstratedAt()).isEqualTo(DEMONSTRATED_AT);
  }

  @Test
  @DisplayName("失敗したデモを記録したとき、失敗と失敗の理由を記録する（代替フロー4a）")
  void demonstrateShouldRecordFailedDemo() {
    review.demonstrate(
        SEARCH_TARGET_ID,
        null,
        DemoOutcome.FAILED,
        "検索結果が表示されなかった",
        "検索インデックスが未作成だった",
        DEMONSTRATED_AT);

    SprintReviewDemoTarget target = target(SEARCH_TARGET_ID);
    assertThat(target.getDemoOutcome()).isEqualTo(DemoOutcome.FAILED);
    assertThat(target.getDemoResult()).isEqualTo("検索結果が表示されなかった");
    assertThat(target.getFailureReason()).isEqualTo("検索インデックスが未作成だった");
    assertThat(target.getDemonstratedAt()).isEqualTo(DEMONSTRATED_AT);
  }

  @Test
  @DisplayName("複数のデモ対象を順に記録したとき、それぞれのデモ対象に記録が残る（代替フロー2a）")
  void demonstrateShouldRecordEachTarget() {
    review.demonstrate(
        SEARCH_TARGET_ID, null, DemoOutcome.SUCCEEDED, "検索できた", null, DEMONSTRATED_AT);
    review.demonstrate(
        EXPORT_TARGET_ID, null, DemoOutcome.FAILED, null, "文字化けした", DEMONSTRATED_AGAIN_AT);

    assertThat(target(SEARCH_TARGET_ID).getDemoOutcome()).isEqualTo(DemoOutcome.SUCCEEDED);
    assertThat(target(SEARCH_TARGET_ID).getDemoResult()).isEqualTo("検索できた");
    assertThat(target(SEARCH_TARGET_ID).getDemonstratedAt()).isEqualTo(DEMONSTRATED_AT);
    assertThat(target(EXPORT_TARGET_ID).getDemoOutcome()).isEqualTo(DemoOutcome.FAILED);
    assertThat(target(EXPORT_TARGET_ID).getFailureReason()).isEqualTo("文字化けした");
    assertThat(target(EXPORT_TARGET_ID).getDemonstratedAt()).isEqualTo(DEMONSTRATED_AGAIN_AT);
  }

  @Test
  @DisplayName("失敗したデモ対象を再デモして成功を記録したとき、前回の失敗の理由を残さず成功で上書きする（INF-SR-04 の操作は更新）")
  void demonstrateAgainShouldOverwritePreviousFailure() {
    review.demonstrate(
        SEARCH_TARGET_ID, null, DemoOutcome.FAILED, "表示されない", "インデックス未作成", DEMONSTRATED_AT);

    review.demonstrate(
        SEARCH_TARGET_ID, null, DemoOutcome.SUCCEEDED, "表示された", null, DEMONSTRATED_AGAIN_AT);

    SprintReviewDemoTarget target = target(SEARCH_TARGET_ID);
    assertThat(target.getDemoOutcome()).isEqualTo(DemoOutcome.SUCCEEDED);
    assertThat(target.getDemoResult()).isEqualTo("表示された");
    assertThat(target.getFailureReason()).isNull();
    assertThat(target.getDemonstratedAt()).isEqualTo(DEMONSTRATED_AGAIN_AT);
  }

  // ---- デモ対象の検索 ----

  @Test
  @DisplayName("準備済みのデモ対象のIDで検索したとき、そのデモ対象を返す（前置条件 デモ対象が準備されている）")
  void findDemoTargetShouldReturnPreparedTarget() {
    assertThat(review.findDemoTarget(EXPORT_TARGET_ID))
        .hasValueSatisfying(
            target -> assertThat(target.getIncrementName()).isEqualTo("CSV出力"));
  }

  @Test
  @DisplayName("準備していないデモ対象のIDで検索したとき、空を返す")
  void findDemoTargetShouldReturnEmptyForUnknownId() {
    assertThat(review.findDemoTarget(SnowflakeId.of(9999L))).isEmpty();
  }

  // ---- 状態（前置条件 Sprint Reviewが実施中） ----

  @Test
  @DisplayName("開催中（IN_PROGRESS）のとき、デモを記録できる状態の検証は例外にならない")
  void requireDemonstrableShouldAcceptInProgress() {
    assertThatCode(() -> review.requireDemonstrable()).doesNotThrowAnyException();
  }

  @ParameterizedTest(name = "{0} のとき、デモを記録できる状態の検証は例外になる")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "PREPARING", "PREPARED", "COMPLETED"})
  @DisplayName("開催中でないとき、デモを記録できる状態の検証はIllegalStateExceptionになる（前置条件）")
  void requireDemonstrableShouldRejectOtherStatuses(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);

    assertThatThrownBy(() -> review.requireDemonstrable())
        .isInstanceOf(IllegalStateException.class);
  }

  @ParameterizedTest(name = "{0} のSprint Reviewにはデモを記録できない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "PREPARING", "PREPARED", "COMPLETED"})
  @DisplayName("開催中でないSprint Reviewにデモを記録したとき、IllegalStateExceptionとなり何も変更しない（前置条件）")
  void demonstrateShouldRejectOtherStatuses(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);

    assertThatThrownBy(
            () ->
                review.demonstrate(
                    SEARCH_TARGET_ID,
                    "説明",
                    DemoOutcome.SUCCEEDED,
                    "表示された",
                    null,
                    DEMONSTRATED_AT))
        .isInstanceOf(IllegalStateException.class);
    assertThat(target(SEARCH_TARGET_ID).getDescription()).isEqualTo("全文検索のデモ");
    assertNotDemonstrated(target(SEARCH_TARGET_ID));
    assertThat(review.getUpdatedAt()).isEqualTo(PREPARED_AT);
  }

  // ---- 成否と失敗の理由の照合 ----

  @Test
  @DisplayName("失敗（FAILED）で失敗の理由を省略（null）したとき、IllegalArgumentExceptionとなり何も変更しない（代替フロー4a）")
  void demonstrateShouldRejectFailedWithoutReason() {
    assertThatThrownBy(
            () ->
                review.demonstrate(
                    SEARCH_TARGET_ID, "説明", DemoOutcome.FAILED, "表示されない", null, DEMONSTRATED_AT))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(target(SEARCH_TARGET_ID).getDescription()).isEqualTo("全文検索のデモ");
    assertNotDemonstrated(target(SEARCH_TARGET_ID));
    assertThat(review.getUpdatedAt()).isEqualTo(PREPARED_AT);
  }

  @ParameterizedTest(name = "失敗の理由が「{0}」")
  @ValueSource(strings = {"", " ", "　\t"})
  @DisplayName("失敗（FAILED）で失敗の理由が空・空白だけのとき、IllegalArgumentExceptionとなり何も変更しない（代替フロー4a）")
  void demonstrateShouldRejectFailedWithBlankReason(String reason) {
    assertThatThrownBy(
            () ->
                review.demonstrate(
                    SEARCH_TARGET_ID, null, DemoOutcome.FAILED, null, reason, DEMONSTRATED_AT))
        .isInstanceOf(IllegalArgumentException.class);
    assertNotDemonstrated(target(SEARCH_TARGET_ID));
  }

  @Test
  @DisplayName("成功（SUCCEEDED）で失敗の理由を指定したとき、矛盾した記録となるためIllegalArgumentExceptionとなり何も変更しない")
  void demonstrateShouldRejectSucceededWithFailureReason() {
    assertThatThrownBy(
            () ->
                review.demonstrate(
                    SEARCH_TARGET_ID,
                    null,
                    DemoOutcome.SUCCEEDED,
                    "表示された",
                    "インデックス未作成",
                    DEMONSTRATED_AT))
        .isInstanceOf(IllegalArgumentException.class);
    assertNotDemonstrated(target(SEARCH_TARGET_ID));
    assertThat(review.getUpdatedAt()).isEqualTo(PREPARED_AT);
  }

  @Test
  @DisplayName("記録済みのデモ対象への不正な再記録は、前回の記録を変えない")
  void invalidDemonstrationShouldKeepPreviousRecord() {
    review.demonstrate(
        SEARCH_TARGET_ID, "実演", DemoOutcome.SUCCEEDED, "表示された", null, DEMONSTRATED_AT);

    assertThatThrownBy(
            () ->
                review.demonstrate(
                    SEARCH_TARGET_ID, "再実演", DemoOutcome.FAILED, null, null, DEMONSTRATED_AGAIN_AT))
        .isInstanceOf(IllegalArgumentException.class);
    SprintReviewDemoTarget target = target(SEARCH_TARGET_ID);
    assertThat(target.getDescription()).isEqualTo("実演");
    assertThat(target.getDemoOutcome()).isEqualTo(DemoOutcome.SUCCEEDED);
    assertThat(target.getDemoResult()).isEqualTo("表示された");
    assertThat(target.getDemonstratedAt()).isEqualTo(DEMONSTRATED_AT);
    assertThat(review.getUpdatedAt()).isEqualTo(DEMONSTRATED_AT);
  }
}
