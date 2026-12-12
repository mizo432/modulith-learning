package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("既存Storyの変更記録エンティティの単体テスト（UC-SR-011）")
class ExistingStoryChangeTest {

  private static final SnowflakeId CHANGE_ID = SnowflakeId.of(9801L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final LocalDateTime CHANGED_AT = LocalDateTime.of(2026, 12, 13, 15, 0);
  private static final String CONTENT = "受入条件に「関連度の高い順に並ぶ」を追加する";

  private static ExistingStoryChange record(ReviewFeedbackRelatedItem item, String content) {
    return ExistingStoryChange.record(CHANGE_ID, FEEDBACK_ID, item, content, PO_ID, CHANGED_AT);
  }

  @Test
  @DisplayName("記録したとき、ID・根拠のフィードバックID・対象項目（種別とID）・変更内容・変更者・変更日時を保持する（基本フロー4〜8、制約2）")
  void shouldHoldRecordedAttributes() {
    ReviewFeedbackRelatedItem item =
        new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L));

    ExistingStoryChange change = record(item, CONTENT);

    assertThat(change.getId()).isEqualTo(CHANGE_ID);
    assertThat(change.getFeedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(change.getItem()).isEqualTo(item);
    assertThat(change.getChangeContent()).isEqualTo(CONTENT);
    assertThat(change.getChangedBy()).isEqualTo(PO_ID);
    assertThat(change.getChangedAt()).isEqualTo(CHANGED_AT);
  }

  @ParameterizedTest(name = "{0} を対象にできる")
  @EnumSource(ReviewFeedbackRelatedItemType.class)
  @DisplayName("Story・Feature・Epicのいずれも変更の対象にでき、指定したenum定数のまま保持する（UC-SR-011 の説明）")
  void shouldAcceptEveryItemType(ReviewFeedbackRelatedItemType type) {
    ExistingStoryChange change =
        record(new ReviewFeedbackRelatedItem(type, SnowflakeId.of(3001L)), CONTENT);

    assertThat(change.getItem().itemType()).isEqualTo(type);
  }

  @ParameterizedTest(name = "変更内容 \"{0}\" は拒否する")
  @ValueSource(strings = {"", " ", "\t\n"})
  @DisplayName("変更内容が空または空白だけのとき、IllegalArgumentExceptionとなる（基本フロー4 変更内容の入力、項目辞書 必須項目は空文字不可）")
  void shouldRejectBlankContent(String content) {
    ReviewFeedbackRelatedItem item =
        new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L));

    assertThatThrownBy(() -> record(item, content)).isInstanceOf(IllegalArgumentException.class);
  }
}
