package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("Sprint ReviewのReview議題（INF-SR-03、UC-SR-004）の単体テスト")
class SprintReviewAgendaTest {

  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime FIRST_SET_AT = LocalDateTime.of(2026, 12, 11, 10, 0);
  private static final LocalDateTime SECOND_SET_AT = LocalDateTime.of(2026, 12, 11, 11, 0);

  private static final String GOAL = "Sprint Goalの確認";
  private static final String DEMO = "成果デモ";
  private static final String FEEDBACK = "フィードバック";

  private static SprintReview startedReview() {
    return SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
  }

  private static ReviewAgenda agenda(
      long id,
      ReviewAgendaType type,
      String title,
      int displayOrder,
      @Nullable String description,
      LocalDateTime createdAt) {
    return ReviewAgenda.create(
        SnowflakeId.of(id), type, title, displayOrder, description, createdAt);
  }

  /** 必須議題（Sprint Goalの確認・成果デモ）とその他の議題を 1..3 の順に並べた、受け付けられる議題一覧。 */
  private static List<ReviewAgenda> firstAgenda() {
    return List.of(
        agenda(9001L, ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 1, "ゴールの達成度", FIRST_SET_AT),
        agenda(9002L, ReviewAgendaType.INCREMENT_DEMO, DEMO, 2, null, FIRST_SET_AT),
        agenda(9003L, ReviewAgendaType.OTHER, FEEDBACK, 3, "意見交換", FIRST_SET_AT));
  }

  @Test
  @DisplayName("議題を作成したとき、ID・区分・議題名・順序・説明・作成日時を保持する（INF-SR-03 属性）")
  void createShouldHoldGivenValues() {
    ReviewAgenda agenda =
        agenda(9001L, ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 1, "ゴールの達成度", FIRST_SET_AT);

    assertThat(agenda.getId()).isEqualTo(SnowflakeId.of(9001L));
    assertThat(agenda.getAgendaType()).isEqualTo(ReviewAgendaType.SPRINT_GOAL_CHECK);
    assertThat(agenda.getTitle()).isEqualTo(GOAL);
    assertThat(agenda.getDisplayOrder()).isEqualTo(1);
    assertThat(agenda.getDescription()).isEqualTo("ゴールの達成度");
    assertThat(agenda.getCreatedAt()).isEqualTo(FIRST_SET_AT);
  }

  @Test
  @DisplayName("議題の説明は任意で、未指定（null）でも作成できる（INF-SR-03 属性5）")
  void createShouldAllowNullDescription() {
    ReviewAgenda agenda = agenda(9002L, ReviewAgendaType.INCREMENT_DEMO, DEMO, 2, null, FIRST_SET_AT);

    assertThat(agenda.getDescription()).isNull();
  }

  @Test
  @DisplayName("議題名の最大文字数は200（項目辞書の名称系の既定値に合わせた設計判断。EVT-SR-004 の255は採らない）")
  void titleMaxLengthIs200() {
    assertThat(ReviewAgenda.TITLE_MAX_LENGTH).isEqualTo(200);
  }

  @Test
  @DisplayName("開始直後のSprint Reviewは議題を持たない")
  void startedReviewShouldHaveNoAgenda() {
    assertThat(startedReview().getAgendaItems()).isEmpty();
  }

  @Test
  @DisplayName("準備中のSprint Reviewに議題を設定したとき、議題を保持し状態は準備中のまま（基本フロー2〜6）")
  void setAgendaShouldHoldAgendaWhilePreparing() {
    SprintReview review = startedReview();

    review.setAgenda(firstAgenda(), FIRST_SET_AT);

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARING);
    assertThat(review.getAgendaItems())
        .extracting(
            ReviewAgenda::getId,
            ReviewAgenda::getAgendaType,
            ReviewAgenda::getTitle,
            ReviewAgenda::getDisplayOrder,
            ReviewAgenda::getDescription)
        .containsExactly(
            tuple(SnowflakeId.of(9001L), ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 1, "ゴールの達成度"),
            tuple(SnowflakeId.of(9002L), ReviewAgendaType.INCREMENT_DEMO, DEMO, 2, null),
            tuple(SnowflakeId.of(9003L), ReviewAgendaType.OTHER, FEEDBACK, 3, "意見交換"));
  }

  @Test
  @DisplayName("準備完了のSprint Reviewにも議題を設定でき、状態は準備完了のまま（入口がSR-02 準備画面のため）")
  void setAgendaShouldBeAllowedWhilePrepared() {
    SprintReview review = startedReview();
    review.prepare(null, List.of(), List.of(), FIRST_SET_AT);

    review.setAgenda(firstAgenda(), SECOND_SET_AT);

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARED);
    assertThat(review.getAgendaItems()).hasSize(3);
  }

  @Test
  @DisplayName("議題を設定したとき、更新日時は設定日時になり、Sprint Reviewの作成日時は変わらない")
  void setAgendaShouldUpdateUpdatedAtOnly() {
    SprintReview review = startedReview();

    review.setAgenda(firstAgenda(), FIRST_SET_AT);

    assertThat(review.getUpdatedAt()).isEqualTo(FIRST_SET_AT);
    assertThat(review.getCreatedAt()).isEqualTo(STARTED_AT);
  }

  @Test
  @DisplayName("順序と異なる並びで渡しても、議題は順序（displayOrder）の昇順で返る（制約2 順序管理）")
  void getAgendaItemsShouldBeSortedByDisplayOrder() {
    SprintReview review = startedReview();

    review.setAgenda(
        List.of(
            agenda(9003L, ReviewAgendaType.OTHER, FEEDBACK, 3, null, FIRST_SET_AT),
            agenda(9001L, ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 1, null, FIRST_SET_AT),
            agenda(9002L, ReviewAgendaType.INCREMENT_DEMO, DEMO, 2, null, FIRST_SET_AT)),
        FIRST_SET_AT);

    assertThat(review.getAgendaItems())
        .extracting(ReviewAgenda::getTitle)
        .containsExactly(GOAL, DEMO, FEEDBACK);
  }

  @Test
  @DisplayName("同じReviewで議題の順序を入れ替えて再設定したとき、変更後の順序になり、議題のIDと作成日時は変わらない（代替フロー3a）")
  void resetAgendaShouldReorderAndKeepIdentity() {
    SprintReview review = startedReview();
    review.setAgenda(firstAgenda(), FIRST_SET_AT);

    // 再設定の一覧は新しい ID で作られて渡される。同じ議題名の議題は既存の議題として扱う（INF-SR-03 の同一性）
    review.setAgenda(
        List.of(
            agenda(9103L, ReviewAgendaType.OTHER, FEEDBACK, 1, "意見交換", SECOND_SET_AT),
            agenda(9101L, ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 2, "ゴールの達成度", SECOND_SET_AT),
            agenda(9102L, ReviewAgendaType.INCREMENT_DEMO, DEMO, 3, null, SECOND_SET_AT)),
        SECOND_SET_AT);

    assertThat(review.getAgendaItems())
        .extracting(
            ReviewAgenda::getTitle,
            ReviewAgenda::getDisplayOrder,
            ReviewAgenda::getId,
            ReviewAgenda::getCreatedAt)
        .containsExactly(
            tuple(FEEDBACK, 1, SnowflakeId.of(9003L), FIRST_SET_AT),
            tuple(GOAL, 2, SnowflakeId.of(9001L), FIRST_SET_AT),
            tuple(DEMO, 3, SnowflakeId.of(9002L), FIRST_SET_AT));
  }

  @Test
  @DisplayName("再設定で既存の議題の説明を変えたとき、変更後の説明になる（議題を設定し直す）")
  void resetAgendaShouldUpdateDescriptionOfExistingAgenda() {
    SprintReview review = startedReview();
    review.setAgenda(firstAgenda(), FIRST_SET_AT);

    review.setAgenda(
        List.of(
            agenda(9101L, ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 1, null, SECOND_SET_AT),
            agenda(9102L, ReviewAgendaType.INCREMENT_DEMO, DEMO, 2, "検索機能のデモ", SECOND_SET_AT),
            agenda(9103L, ReviewAgendaType.OTHER, FEEDBACK, 3, "意見交換", SECOND_SET_AT)),
        SECOND_SET_AT);

    assertThat(review.getAgendaItems())
        .extracting(ReviewAgenda::getTitle, ReviewAgenda::getDescription)
        .containsExactly(tuple(GOAL, null), tuple(DEMO, "検索機能のデモ"), tuple(FEEDBACK, "意見交換"));
  }

  @Test
  @DisplayName("再設定の一覧にない議題は削除され、新しい議題名の議題は新しいIDで追加される（一覧全体で設定する）")
  void resetAgendaShouldRemoveAbsentAndAddNew() {
    SprintReview review = startedReview();
    review.setAgenda(firstAgenda(), FIRST_SET_AT);

    review.setAgenda(
        List.of(
            agenda(9101L, ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 1, null, SECOND_SET_AT),
            agenda(9102L, ReviewAgendaType.INCREMENT_DEMO, DEMO, 2, null, SECOND_SET_AT),
            agenda(9104L, ReviewAgendaType.OTHER, "次Sprintへの提案", 3, null, SECOND_SET_AT)),
        SECOND_SET_AT);

    assertThat(review.getAgendaItems())
        .extracting(ReviewAgenda::getTitle, ReviewAgenda::getId, ReviewAgenda::getCreatedAt)
        .containsExactly(
            tuple(GOAL, SnowflakeId.of(9001L), FIRST_SET_AT),
            tuple(DEMO, SnowflakeId.of(9002L), FIRST_SET_AT),
            tuple("次Sprintへの提案", SnowflakeId.of(9104L), SECOND_SET_AT));
  }

  @ParameterizedTest(name = "{0} のSprint Reviewには議題を設定できない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "IN_PROGRESS", "COMPLETED"})
  @DisplayName("準備中・準備完了以外の状態で議題を設定したとき、IllegalStateExceptionとなり議題と更新日時は変わらない")
  void setAgendaShouldRejectOtherStatuses(SprintReviewStatus status) {
    SprintReview review = startedReview();
    // 現在の公開操作では準備中・準備完了以外へ遷移できないため、状態だけを直接設定して判定を確かめる
    ReflectionTestUtils.setField(review, "status", status);

    assertThatThrownBy(() -> review.setAgenda(firstAgenda(), FIRST_SET_AT))
        .isInstanceOf(IllegalStateException.class);
    assertThat(review.getAgendaItems()).isEmpty();
    assertThat(review.getUpdatedAt()).isEqualTo(STARTED_AT);
    assertThat(review.getStatus()).isEqualTo(status);
  }

  @ParameterizedTest(name = "{0} では議題を設定できる")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"PREPARING", "PREPARED"})
  @DisplayName("準備中・準備完了のとき、議題を設定できる状態の検証を通る（入力の照合より前に使う）")
  void requireAgendaSettableShouldPassWhilePreparingOrPrepared(SprintReviewStatus status) {
    SprintReview review = startedReview();
    ReflectionTestUtils.setField(review, "status", status);

    assertThatCode(review::requireAgendaSettable).doesNotThrowAnyException();
  }

  @ParameterizedTest(name = "{0} では議題を設定できない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "IN_PROGRESS", "COMPLETED"})
  @DisplayName("準備中・準備完了以外のとき、議題を設定できる状態の検証でIllegalStateExceptionとなる")
  void requireAgendaSettableShouldRejectOtherStatuses(SprintReviewStatus status) {
    SprintReview review = startedReview();
    ReflectionTestUtils.setField(review, "status", status);

    assertThatThrownBy(review::requireAgendaSettable).isInstanceOf(IllegalStateException.class);
  }
}
