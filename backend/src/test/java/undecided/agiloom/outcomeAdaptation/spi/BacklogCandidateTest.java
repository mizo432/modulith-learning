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
@DisplayName("バックログ候補（INF-SR-07）エンティティの単体テスト（UC-SR-010）")
class BacklogCandidateTest {

  private static final SnowflakeId CANDIDATE_ID = SnowflakeId.of(9801L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 13, 15, 0);
  private static final String TITLE = "検索結果を関連度順に並べ替える";
  private static final String DESCRIPTION = "ステークホルダーの要望から作成した候補";

  private static BacklogCandidate create(
      BacklogCandidateType type, String title, @Nullable String description, int priority) {
    return BacklogCandidate.create(
        CANDIDATE_ID, FEEDBACK_ID, type, title, description, priority, CREATED_AT);
  }

  @Test
  @DisplayName("作成したとき、ID・元のフィードバックID・種類・タイトル・説明・優先順位・作成日時を保持する（基本フロー3〜8、INF-SR-07）")
  void shouldHoldCreatedAttributes() {
    BacklogCandidate candidate = create(BacklogCandidateType.STORY, TITLE, DESCRIPTION, 3);

    assertThat(candidate.getId()).isEqualTo(CANDIDATE_ID);
    assertThat(candidate.getFeedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(candidate.getType()).isEqualTo(BacklogCandidateType.STORY);
    assertThat(candidate.getTitle()).isEqualTo(TITLE);
    assertThat(candidate.getDescription()).isEqualTo(DESCRIPTION);
    assertThat(candidate.getPriority()).isEqualTo(3);
    assertThat(candidate.getCreatedAt()).isEqualTo(CREATED_AT);
  }

  @ParameterizedTest(name = "{0} の候補を作成できる")
  @EnumSource(BacklogCandidateType.class)
  @DisplayName("Story・Feature・Epicのいずれの種類でも作成できる（基本フロー3、代替フロー3a・3b）")
  void shouldCreateEveryType(BacklogCandidateType type) {
    assertThat(create(type, TITLE, null, 1).getType()).isEqualTo(type);
  }

  @Test
  @DisplayName("説明は任意で、省略したときはnullのまま保持する（INF-SR-07 #5）")
  void shouldAllowMissingDescription() {
    assertThat(create(BacklogCandidateType.FEATURE, TITLE, null, 1).getDescription()).isNull();
  }

  @ParameterizedTest(name = "タイトル「{0}」は拒否する")
  @ValueSource(strings = {"", " ", "　\t"})
  @DisplayName("タイトルが空または空白のとき、IllegalArgumentExceptionとなる（INF-SR-07 #4 必須）")
  void shouldRejectBlankTitle(String title) {
    assertThatThrownBy(() -> create(BacklogCandidateType.STORY, title, null, 1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("タイトルが最大文字数（TITLE_MAX_LENGTH）を1文字超えるとき、IllegalArgumentExceptionとなる（ADR-002）")
  void shouldRejectTooLongTitle() {
    String title = "a".repeat(BacklogCandidate.TITLE_MAX_LENGTH + 1);

    assertThatThrownBy(() -> create(BacklogCandidateType.STORY, title, null, 1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("タイトルが最大文字数（TITLE_MAX_LENGTH）ちょうどのとき、作成できる（ADR-002）")
  void shouldAcceptTitleAtMaxLength() {
    String title = "a".repeat(BacklogCandidate.TITLE_MAX_LENGTH);

    assertThat(create(BacklogCandidateType.STORY, title, null, 1).getTitle()).isEqualTo(title);
  }

  @Test
  @DisplayName("タイトルの最大文字数は、AGの既存のタイトルと同じ200文字とする（計画R4、EVT-SR-010の255は採らない）")
  void titleMaxLengthShouldBe200() {
    assertThat(BacklogCandidate.TITLE_MAX_LENGTH).isEqualTo(200);
  }

  @Test
  @DisplayName("優先順位が下限（PRIORITY_MIN）を下回るとき、IllegalArgumentExceptionとなる（設計判断D7）")
  void shouldRejectPriorityBelowMin() {
    assertThatThrownBy(
            () ->
                create(BacklogCandidateType.STORY, TITLE, null, BacklogCandidate.PRIORITY_MIN - 1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("優先順位が下限（PRIORITY_MIN）ちょうどのとき、作成できる（設計判断D7）")
  void shouldAcceptPriorityAtMin() {
    assertThat(
            create(BacklogCandidateType.STORY, TITLE, null, BacklogCandidate.PRIORITY_MIN)
                .getPriority())
        .isEqualTo(BacklogCandidate.PRIORITY_MIN);
  }

  @Test
  @DisplayName("元のフィードバックIDがないとき、作成できない（UC-SR-010 制約1 元のフィードバックとの関連を必ず保持する）")
  void shouldRequireFeedbackId() {
    assertThatThrownBy(
            () ->
                BacklogCandidate.create(
                    CANDIDATE_ID,
                    null,
                    BacklogCandidateType.STORY,
                    TITLE,
                    null,
                    1,
                    CREATED_AT))
        .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
  }

  @Test
  @DisplayName("種類がないとき、作成できない（INF-SR-07 #3 必須）")
  void shouldRequireType() {
    assertThatThrownBy(
            () ->
                BacklogCandidate.create(
                    CANDIDATE_ID, FEEDBACK_ID, null, TITLE, null, 1, CREATED_AT))
        .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
  }
}
