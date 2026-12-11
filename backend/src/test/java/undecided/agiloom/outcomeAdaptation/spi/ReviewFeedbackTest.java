package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("Reviewフィードバック（INF-SR-05）エンティティの単体テスト（UC-SR-007）")
class ReviewFeedbackTest {

  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 15);

  private static final String CONTENT = "検索結果の並び順を関連度順にしてほしい";
  private static final String SPEAKER = "顧客 花子";

  private static ReviewFeedbackRelatedItem story(long id) {
    return new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(id));
  }

  private static ReviewFeedbackRelatedItem feature(long id) {
    return new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.FEATURE, SnowflakeId.of(id));
  }

  private static ReviewFeedbackRelatedItem epic(long id) {
    return new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.EPIC, SnowflakeId.of(id));
  }

  private static ReviewFeedback record(
      String content,
      String speaker,
      @Nullable String supplement,
      List<ReviewFeedbackRelatedItem> relatedItems,
      List<String> attachments) {
    return ReviewFeedback.record(
        FEEDBACK_ID,
        REVIEW_ID,
        content,
        speaker,
        supplement,
        relatedItems,
        attachments,
        ACTOR_ID,
        RECORDED_AT);
  }

  private static ReviewFeedback recordWithSpeaker(String speaker) {
    return record(CONTENT, speaker, null, List.of(), List.of());
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("フィードバックを記録したとき、内容・発言者・補足・関連・添付・記録者・記録日時をSprint Reviewに紐付けて保持する（基本フロー2〜6、後置条件1・2）")
  void recordShouldHoldGivenValues() {
    ReviewFeedback feedback =
        record(
            CONTENT,
            SPEAKER,
            "次のSprintで検討",
            List.of(story(3001L), feature(3101L), epic(3201L)),
            List.of("https://example.com/slides.pdf", "/shared/review/memo.txt"));

    assertThat(feedback.getId()).isEqualTo(FEEDBACK_ID);
    assertThat(feedback.getSprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(feedback.getContent()).isEqualTo(CONTENT);
    assertThat(feedback.getSpeaker()).isEqualTo(SPEAKER);
    assertThat(feedback.getSupplement()).isEqualTo("次のSprintで検討");
    assertThat(feedback.getRecordedBy()).isEqualTo(ACTOR_ID);
    assertThat(feedback.getRecordedAt()).isEqualTo(RECORDED_AT);
  }

  @Test
  @DisplayName("Story・Feature・Epicを混ぜて複数関連付けたとき、指定した順序のまま保持する（制約2）")
  void recordShouldKeepRelatedItemsInGivenOrder() {
    ReviewFeedback feedback =
        record(
            CONTENT, SPEAKER, null, List.of(epic(3201L), story(3001L), feature(3101L)), List.of());

    assertThat(feedback.getRelatedItems())
        .containsExactly(epic(3201L), story(3001L), feature(3101L));
  }

  @Test
  @DisplayName("添付資料の参照を複数指定したとき、指定した順序のまま保持する（基本フロー5）")
  void recordShouldKeepAttachmentsInGivenOrder() {
    ReviewFeedback feedback =
        record(
            CONTENT,
            SPEAKER,
            null,
            List.of(),
            List.of("/shared/review/memo.txt", "https://example.com/slides.pdf"));

    assertThat(feedback.getAttachments())
        .containsExactly("/shared/review/memo.txt", "https://example.com/slides.pdf");
  }

  @Test
  @DisplayName("関連・添付・補足を指定しないとき、関連と添付は空、補足はnullで記録できる（代替フロー4a・5a、制約1）")
  void recordShouldAcceptWithoutOptionalValues() {
    ReviewFeedback feedback = record(CONTENT, SPEAKER, null, List.of(), List.of());

    assertThat(feedback.getRelatedItems()).isEmpty();
    assertThat(feedback.getAttachments()).isEmpty();
    assertThat(feedback.getSupplement()).isNull();
  }

  @Test
  @DisplayName("同じIDでも種別が異なる関連（StoryとFeature）は重複とみなさず記録できる")
  void recordShouldAcceptSameIdWithDifferentTypes() {
    ReviewFeedback feedback =
        record(CONTENT, SPEAKER, null, List.of(story(3001L), feature(3001L)), List.of());

    assertThat(feedback.getRelatedItems()).containsExactly(story(3001L), feature(3001L));
  }

  @Test
  @DisplayName("発言者が最大文字数ちょうどのとき、記録できる（ADR-002 定数を境界に使う）")
  void recordShouldAcceptSpeakerAtMaxLength() {
    String speaker = "a".repeat(ReviewFeedback.SPEAKER_MAX_LENGTH);

    assertThat(recordWithSpeaker(speaker).getSpeaker()).isEqualTo(speaker);
  }

  // ---- 入力の拒否 ----

  @ParameterizedTest(name = "内容が「{0}」のとき記録できない")
  @ValueSource(strings = {"", " ", "　\t"})
  @DisplayName("内容が空・空白のみのとき、IllegalArgumentExceptionとなる（INF-SR-05 内容は必須）")
  void recordShouldRejectBlankContent(String content) {
    assertThatThrownBy(() -> record(content, SPEAKER, null, List.of(), List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest(name = "発言者が「{0}」のとき記録できない")
  @ValueSource(strings = {"", " ", "　\t"})
  @DisplayName("発言者が空・空白のみのとき、IllegalArgumentExceptionとなる（制約3 発言者は必須）")
  void recordShouldRejectBlankSpeaker(String speaker) {
    assertThatThrownBy(() -> recordWithSpeaker(speaker))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("発言者が最大文字数を超えるとき、IllegalArgumentExceptionとなる")
  void recordShouldRejectTooLongSpeaker() {
    assertThatThrownBy(
            () -> recordWithSpeaker("a".repeat(ReviewFeedback.SPEAKER_MAX_LENGTH + 1)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("同じ種別・IDの関連が重複するとき、IllegalArgumentExceptionとなる")
  void recordShouldRejectDuplicateRelatedItem() {
    assertThatThrownBy(
            () ->
                record(
                    CONTENT,
                    SPEAKER,
                    null,
                    List.of(story(3001L), feature(3101L), story(3001L)),
                    List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ---- 定数 ----

  @Test
  @DisplayName("発言者の最大文字数は100（項目辞書の氏名 VARCHAR(100) に合わせる）")
  void speakerMaxLengthIs100() {
    assertThat(ReviewFeedback.SPEAKER_MAX_LENGTH).isEqualTo(100);
  }

  @Test
  @DisplayName("すべての関連種別のコード値が種別列の最大文字数に収まる")
  void allRelatedItemTypeCodesFitInColumn() {
    for (ReviewFeedbackRelatedItemType type : ReviewFeedbackRelatedItemType.values()) {
      assertThat(type.name().length())
          .isLessThanOrEqualTo(ReviewFeedback.RELATED_ITEM_TYPE_MAX_LENGTH);
    }
  }

  @Test
  @DisplayName("関連種別はStory・Feature・Epicの3つ（制約2）")
  void relatedItemTypesAreStoryFeatureEpic() {
    assertThat(ReviewFeedbackRelatedItemType.values())
        .containsExactlyInAnyOrder(
            ReviewFeedbackRelatedItemType.STORY,
            ReviewFeedbackRelatedItemType.FEATURE,
            ReviewFeedbackRelatedItemType.EPIC);
  }

  // ---- 分類（UC-SR-008） ----

  private static final LocalDateTime CLASSIFIED_AT = LocalDateTime.of(2026, 12, 13, 14, 0);

  @Test
  @DisplayName("記録した直後のフィードバックは未分類（分類・分類日時ともnull）である（INF-SR-05 分類は任意、UC-SR-008 基本フロー2）")
  void recordedFeedbackShouldBeUnclassified() {
    ReviewFeedback feedback = record(CONTENT, SPEAKER, null, List.of(), List.of());

    assertThat(feedback.getCategory()).isNull();
    assertThat(feedback.getClassifiedAt()).isNull();
  }

  @Test
  @DisplayName("分類したとき、指定した分類と分類日時を保持する（UC-SR-008 基本フロー5〜7）")
  void classifyShouldHoldCategoryAndClassifiedAt() {
    ReviewFeedback feedback = record(CONTENT, SPEAKER, null, List.of(), List.of());

    feedback.classify(ReviewFeedbackCategory.BUG, CLASSIFIED_AT);

    assertThat(feedback.getCategory()).isEqualTo(ReviewFeedbackCategory.BUG);
    assertThat(feedback.getClassifiedAt()).isEqualTo(CLASSIFIED_AT);
  }

  @Test
  @DisplayName("分類済みのフィードバックを分類し直したとき、新しい分類と分類日時で上書きする（SR-04 操作1 分類変更）")
  void classifyShouldOverwritePreviousClassification() {
    ReviewFeedback feedback = record(CONTENT, SPEAKER, null, List.of(), List.of());
    feedback.classify(ReviewFeedbackCategory.BUG, CLASSIFIED_AT);
    LocalDateTime reclassifiedAt = CLASSIFIED_AT.plusHours(1);

    feedback.classify(ReviewFeedbackCategory.UI_UX, reclassifiedAt);

    assertThat(feedback.getCategory()).isEqualTo(ReviewFeedbackCategory.UI_UX);
    assertThat(feedback.getClassifiedAt()).isEqualTo(reclassifiedAt);
  }

  @Test
  @DisplayName("分類しても、内容・発言者・記録者・記録日時は変わらない")
  void classifyShouldNotChangeRecordedValues() {
    ReviewFeedback feedback = record(CONTENT, SPEAKER, "補足", List.of(story(3001L)), List.of());

    feedback.classify(ReviewFeedbackCategory.QUESTION, CLASSIFIED_AT);

    assertThat(feedback.getContent()).isEqualTo(CONTENT);
    assertThat(feedback.getSpeaker()).isEqualTo(SPEAKER);
    assertThat(feedback.getSupplement()).isEqualTo("補足");
    assertThat(feedback.getRelatedItems()).containsExactly(story(3001L));
    assertThat(feedback.getRecordedBy()).isEqualTo(ACTOR_ID);
    assertThat(feedback.getRecordedAt()).isEqualTo(RECORDED_AT);
  }

  @Test
  @DisplayName("分類列の最大文字数は20（項目辞書の区分値 VARCHAR(20)、ADR-002）")
  void categoryMaxLengthIs20() {
    assertThat(ReviewFeedback.CATEGORY_MAX_LENGTH).isEqualTo(20);
  }
}
