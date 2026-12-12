package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("フィードバック対応方針（INF-SR-06）エンティティの単体テスト（UC-SR-009）")
class ReviewFeedbackDispositionTest {

  private static final SnowflakeId DISPOSITION_ID = SnowflakeId.of(9701L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId OTHER_PO_ID = SnowflakeId.of(8011L);
  private static final LocalDateTime DECIDED_AT = LocalDateTime.of(2026, 12, 13, 14, 0);
  private static final LocalDateTime REDECIDED_AT = LocalDateTime.of(2026, 12, 14, 9, 0);

  private static final String REASON = "Product Goal の検索体験の改善に直結するため";
  private static final String TARGET = "顧客 花子";
  private static final String ITEMS = "並び順の対象画面と、関連度の判断基準";

  private static ReviewFeedbackDisposition decide(
      ReviewFeedbackDispositionType type,
      String reason,
      @Nullable String confirmationTarget,
      @Nullable String confirmationItems) {
    return ReviewFeedbackDisposition.decide(
        DISPOSITION_ID,
        FEEDBACK_ID,
        type,
        reason,
        confirmationTarget,
        confirmationItems,
        PO_ID,
        DECIDED_AT);
  }

  /** NEED_INFO なら確認対象者と確認事項をそろえ、それ以外なら指定しない、受け付けられる決定。 */
  private static ReviewFeedbackDisposition decideValid(ReviewFeedbackDispositionType type) {
    return type == ReviewFeedbackDispositionType.NEED_INFO
        ? decide(type, REASON, TARGET, ITEMS)
        : decide(type, REASON, null, null);
  }

  // ---- 初回の決定 ----

  @Test
  @DisplayName("決定したとき、ID・フィードバックID・対応方針・判断理由・判断者を保持し、作成日時は決定日時、更新日時はnullになる（基本フロー6〜9、INF-SR-06）")
  void shouldHoldDecidedAttributes() {
    ReviewFeedbackDisposition disposition =
        decide(ReviewFeedbackDispositionType.ADD_BACKLOG, REASON, null, null);

    assertThat(disposition.getId()).isEqualTo(DISPOSITION_ID);
    assertThat(disposition.getFeedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(disposition.getDisposition()).isEqualTo(ReviewFeedbackDispositionType.ADD_BACKLOG);
    assertThat(disposition.getReason()).isEqualTo(REASON);
    assertThat(disposition.getDecidedBy()).isEqualTo(PO_ID);
    assertThat(disposition.getCreatedAt()).isEqualTo(DECIDED_AT);
    assertThat(disposition.getUpdatedAt()).isNull();
    assertThat(disposition.getConfirmationTarget()).isNull();
    assertThat(disposition.getConfirmationItems()).isNull();
  }

  @ParameterizedTest(name = "{0} を決定できる")
  @EnumSource(ReviewFeedbackDispositionType.class)
  @DisplayName("6種類の対応方針はいずれも決定できる（基本フロー6）")
  void shouldDecideEveryType(ReviewFeedbackDispositionType type) {
    assertThat(decideValid(type).getDisposition()).isEqualTo(type);
  }

  @Test
  @DisplayName("追加情報を確認（NEED_INFO）を決定したとき、確認対象者と確認事項を保持する（代替フロー6b 保留状態）")
  void shouldHoldConfirmationForNeedInfo() {
    ReviewFeedbackDisposition disposition =
        decide(ReviewFeedbackDispositionType.NEED_INFO, REASON, TARGET, ITEMS);

    assertThat(disposition.getDisposition()).isEqualTo(ReviewFeedbackDispositionType.NEED_INFO);
    assertThat(disposition.getConfirmationTarget()).isEqualTo(TARGET);
    assertThat(disposition.getConfirmationItems()).isEqualTo(ITEMS);
  }

  // ---- 判断理由（すべての方針で必須） ----

  @ParameterizedTest(name = "{0} で判断理由が空・空白なら拒否する")
  @EnumSource(ReviewFeedbackDispositionType.class)
  @DisplayName("判断理由が空白だけのとき、どの対応方針でもIllegalArgumentExceptionとなる（基本フロー7、制約2、INF-SR-06 判断理由は必須）")
  void shouldRejectBlankReasonForEveryType(ReviewFeedbackDispositionType type) {
    String target = type == ReviewFeedbackDispositionType.NEED_INFO ? TARGET : null;
    String items = type == ReviewFeedbackDispositionType.NEED_INFO ? ITEMS : null;

    assertThatThrownBy(() -> decide(type, " \t", target, items))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> decide(type, "", target, items))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("対応しない（NO_ACTION）を判断理由なしで決定したとき、IllegalArgumentExceptionとなる（代替フロー6a 理由は必須）")
  void shouldRejectNoActionWithoutReason() {
    assertThatThrownBy(() -> decide(ReviewFeedbackDispositionType.NO_ACTION, "", null, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ---- 追加情報を確認（NEED_INFO）の確認項目 ----

  @ParameterizedTest(name = "確認対象者が [{0}]")
  @ValueSource(strings = {"", " "})
  @DisplayName("NEED_INFOで確認対象者が空・空白のとき、IllegalArgumentExceptionとなる（代替フロー6b）")
  void shouldRejectNeedInfoWithBlankTarget(String target) {
    assertThatThrownBy(() -> decide(ReviewFeedbackDispositionType.NEED_INFO, REASON, target, ITEMS))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("NEED_INFOで確認対象者を指定しないとき、IllegalArgumentExceptionとなる（代替フロー6b）")
  void shouldRejectNeedInfoWithoutTarget() {
    assertThatThrownBy(() -> decide(ReviewFeedbackDispositionType.NEED_INFO, REASON, null, ITEMS))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest(name = "確認事項が [{0}]")
  @ValueSource(strings = {"", " "})
  @DisplayName("NEED_INFOで確認事項が空・空白のとき、IllegalArgumentExceptionとなる（代替フロー6b）")
  void shouldRejectNeedInfoWithBlankItems(String items) {
    assertThatThrownBy(() -> decide(ReviewFeedbackDispositionType.NEED_INFO, REASON, TARGET, items))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("NEED_INFOで確認事項を指定しないとき、IllegalArgumentExceptionとなる（代替フロー6b）")
  void shouldRejectNeedInfoWithoutItems() {
    assertThatThrownBy(() -> decide(ReviewFeedbackDispositionType.NEED_INFO, REASON, TARGET, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("確認対象者が最大文字数を超えるとき、IllegalArgumentExceptionとなる（ADR-002）")
  void shouldRejectTooLongTarget() {
    String tooLong = "a".repeat(ReviewFeedbackDisposition.CONFIRMATION_TARGET_MAX_LENGTH + 1);

    assertThatThrownBy(
            () -> decide(ReviewFeedbackDispositionType.NEED_INFO, REASON, tooLong, ITEMS))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("確認対象者が最大文字数ちょうどのとき、決定できる")
  void shouldAcceptTargetAtMaxLength() {
    String atMax = "a".repeat(ReviewFeedbackDisposition.CONFIRMATION_TARGET_MAX_LENGTH);

    assertThat(
            decide(ReviewFeedbackDispositionType.NEED_INFO, REASON, atMax, ITEMS)
                .getConfirmationTarget())
        .isEqualTo(atMax);
  }

  @ParameterizedTest(name = "{0} に確認対象者を指定したら拒否する")
  @EnumSource(value = ReviewFeedbackDispositionType.class, names = "NEED_INFO", mode = EnumSource.Mode.EXCLUDE)
  @DisplayName("NEED_INFO以外で確認対象者を指定したとき、IllegalArgumentExceptionとなる（方針と確認項目の矛盾、設計判断D6）")
  void shouldRejectTargetForOtherTypes(ReviewFeedbackDispositionType type) {
    assertThatThrownBy(() -> decide(type, REASON, TARGET, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest(name = "{0} に確認事項を指定したら拒否する")
  @EnumSource(value = ReviewFeedbackDispositionType.class, names = "NEED_INFO", mode = EnumSource.Mode.EXCLUDE)
  @DisplayName("NEED_INFO以外で確認事項を指定したとき、IllegalArgumentExceptionとなる（方針と確認項目の矛盾、設計判断D6）")
  void shouldRejectItemsForOtherTypes(ReviewFeedbackDispositionType type) {
    assertThatThrownBy(() -> decide(type, REASON, null, ITEMS))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ---- 決め直し ----

  @Test
  @DisplayName("決め直したとき、対応方針・判断理由・判断者を新しい値で上書きし、ID・フィードバックID・作成日時は変えず、更新日時を設定する（設計判断D2）")
  void shouldRedecide() {
    ReviewFeedbackDisposition disposition =
        decide(ReviewFeedbackDispositionType.HOLD, REASON, null, null);

    disposition.redecide(
        ReviewFeedbackDispositionType.MODIFY_STORY,
        "既存Storyの受入条件の見直しで足りるため",
        null,
        null,
        OTHER_PO_ID,
        REDECIDED_AT);

    assertThat(disposition.getId()).isEqualTo(DISPOSITION_ID);
    assertThat(disposition.getFeedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(disposition.getDisposition())
        .isEqualTo(ReviewFeedbackDispositionType.MODIFY_STORY);
    assertThat(disposition.getReason()).isEqualTo("既存Storyの受入条件の見直しで足りるため");
    assertThat(disposition.getDecidedBy()).isEqualTo(OTHER_PO_ID);
    assertThat(disposition.getCreatedAt()).isEqualTo(DECIDED_AT);
    assertThat(disposition.getUpdatedAt()).isEqualTo(REDECIDED_AT);
  }

  @Test
  @DisplayName("NEED_INFOから別の方針に決め直したとき、確認対象者と確認事項はnullになる（保留状態の解除、設計判断D6）")
  void shouldClearConfirmationWhenRedecidedFromNeedInfo() {
    ReviewFeedbackDisposition disposition =
        decide(ReviewFeedbackDispositionType.NEED_INFO, REASON, TARGET, ITEMS);

    disposition.redecide(
        ReviewFeedbackDispositionType.ADD_BACKLOG, "確認の結果、追加する", null, null, PO_ID, REDECIDED_AT);

    assertThat(disposition.getDisposition()).isEqualTo(ReviewFeedbackDispositionType.ADD_BACKLOG);
    assertThat(disposition.getConfirmationTarget()).isNull();
    assertThat(disposition.getConfirmationItems()).isNull();
  }

  @Test
  @DisplayName("別の方針からNEED_INFOに決め直したとき、確認対象者と確認事項を保持する（代替フロー6b）")
  void shouldHoldConfirmationWhenRedecidedToNeedInfo() {
    ReviewFeedbackDisposition disposition =
        decide(ReviewFeedbackDispositionType.INVESTIGATE, REASON, null, null);

    disposition.redecide(
        ReviewFeedbackDispositionType.NEED_INFO, REASON, TARGET, ITEMS, PO_ID, REDECIDED_AT);

    assertThat(disposition.getConfirmationTarget()).isEqualTo(TARGET);
    assertThat(disposition.getConfirmationItems()).isEqualTo(ITEMS);
  }

  @Test
  @DisplayName("判断理由が空白で決め直したとき、IllegalArgumentExceptionとなり、元の決定は変わらない")
  void shouldKeepPreviousDecisionWhenRedecideRejected() {
    ReviewFeedbackDisposition disposition =
        decide(ReviewFeedbackDispositionType.NEED_INFO, REASON, TARGET, ITEMS);

    assertThatThrownBy(
            () ->
                disposition.redecide(
                    ReviewFeedbackDispositionType.NO_ACTION,
                    " ",
                    null,
                    null,
                    OTHER_PO_ID,
                    REDECIDED_AT))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(disposition.getDisposition()).isEqualTo(ReviewFeedbackDispositionType.NEED_INFO);
    assertThat(disposition.getReason()).isEqualTo(REASON);
    assertThat(disposition.getConfirmationTarget()).isEqualTo(TARGET);
    assertThat(disposition.getConfirmationItems()).isEqualTo(ITEMS);
    assertThat(disposition.getDecidedBy()).isEqualTo(PO_ID);
    assertThat(disposition.getUpdatedAt()).isNull();
  }

  @Test
  @DisplayName("NEED_INFOへの決め直しで確認事項が欠けているとき、IllegalArgumentExceptionとなり、元の決定は変わらない")
  void shouldKeepPreviousDecisionWhenRedecideToNeedInfoIncomplete() {
    ReviewFeedbackDisposition disposition =
        decide(ReviewFeedbackDispositionType.HOLD, REASON, null, null);

    assertThatThrownBy(
            () ->
                disposition.redecide(
                    ReviewFeedbackDispositionType.NEED_INFO,
                    REASON,
                    TARGET,
                    null,
                    PO_ID,
                    REDECIDED_AT))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(disposition.getDisposition()).isEqualTo(ReviewFeedbackDispositionType.HOLD);
    assertThat(disposition.getConfirmationTarget()).isNull();
    assertThat(disposition.getUpdatedAt()).isNull();
  }
}
