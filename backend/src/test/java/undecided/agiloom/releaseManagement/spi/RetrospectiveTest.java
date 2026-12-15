package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブ（INF-AD-08）の単体テスト（UC-AD-017）。
 *
 * <p>UC-AD-017 の「振り返り内容」は Keep・Problem・Try の 3 項目とみなし、各項目は任意・2000 文字以内、ただし空白でない項目が
 * 1 つもなければ拒否する（UC-AD-017 制約1・制約2、docs/plans/issue-790-plan.md R1）。改善アクションの入力は Try 項目として記録する
 * （R2）。開催日時は必須（INF-AD-08、R5）、参加者数は任意で下限は定数（設計判断）。初期状態は記録済（R3）、更新日時は作成日時
 * （R9）。最大文字数・下限は Retrospective の定数を基準に組み立て、数値を直書きしない（ADR-002）。ただし UC 本文が明示する上限
 * （2000）だけは、定数がその値であることを直接確かめる。
 */
@Tag("small")
@DisplayName("レトロスペクティブの単体テスト（UC-AD-017、INF-AD-08）")
class RetrospectiveTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RETROSPECTIVE_ID = SnowflakeId.of(9601L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8002L);

  private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 12, 14, 15, 0);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);

  private static final String KEEP = "デイリースクラムを15分以内に終えられた";
  private static final String PROBLEM = "レビュー待ちのプルリクエストが滞留した";
  private static final String TRY = "レビュー担当を毎朝決める";
  private static final Integer PARTICIPANT_COUNT = 6;

  private static Retrospective record(
      @Nullable String keep,
      @Nullable String problem,
      @Nullable String tryItem,
      @Nullable Integer participantCount) {
    return Retrospective.record(
        RETROSPECTIVE_ID,
        SPRINT_ID,
        HELD_AT,
        keep,
        problem,
        tryItem,
        participantCount,
        CREATED_BY,
        CREATED_AT);
  }

  private static Retrospective recordWithParticipants(@Nullable Integer participantCount) {
    return record(KEEP, PROBLEM, TRY, participantCount);
  }

  @Nested
  @DisplayName("記録（基本フロー3〜5、状態）")
  class Record {

    @Test
    @DisplayName("記録したとき、入力値・スプリントID・作成者・作成日時を持ち、状態は記録済（初期状態）、更新日時は作成日時になる")
    void shouldRecordAsRecorded() {
      Retrospective retrospective = record(KEEP, PROBLEM, TRY, PARTICIPANT_COUNT);

      assertThat(retrospective.getId()).isEqualTo(RETROSPECTIVE_ID);
      assertThat(retrospective.getSprintId()).isEqualTo(SPRINT_ID);
      assertThat(retrospective.getHeldAt()).isEqualTo(HELD_AT);
      assertThat(retrospective.getKeep()).isEqualTo(KEEP);
      assertThat(retrospective.getProblem()).isEqualTo(PROBLEM);
      assertThat(retrospective.getTryItem()).isEqualTo(TRY);
      assertThat(retrospective.getParticipantCount()).isEqualTo(PARTICIPANT_COUNT);
      assertThat(retrospective.getStatus()).isEqualTo(RetrospectiveStatus.RECORDED);
      assertThat(retrospective.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(retrospective.getCreatedAt()).isEqualTo(CREATED_AT);
      assertThat(retrospective.getUpdatedAt()).isEqualTo(CREATED_AT);
      assertThat(retrospective.getVersion()).isNull();
    }

    @Test
    @DisplayName("参加者数が null のとき、未入力として null を持つ（INF-AD-08 参加者数は任意）")
    void shouldAcceptMissingParticipantCount() {
      assertThat(recordWithParticipants(null).getParticipantCount()).isNull();
    }
  }

  @Nested
  @DisplayName("振り返り内容は必須（UC-AD-017 制約1・代替フロー3a、R1）")
  class ReflectionRequired {

    @Test
    @DisplayName("Keepだけを入力したとき、記録でき、Problem・Tryは null になる")
    void shouldAcceptOnlyKeep() {
      Retrospective retrospective = record(KEEP, null, null, null);

      assertThat(retrospective.getKeep()).isEqualTo(KEEP);
      assertThat(retrospective.getProblem()).isNull();
      assertThat(retrospective.getTryItem()).isNull();
    }

    @Test
    @DisplayName("Problemだけを入力したとき、記録できる（Keepだけを必須にしない）")
    void shouldAcceptOnlyProblem() {
      Retrospective retrospective = record(null, PROBLEM, null, null);

      assertThat(retrospective.getKeep()).isNull();
      assertThat(retrospective.getProblem()).isEqualTo(PROBLEM);
      assertThat(retrospective.getTryItem()).isNull();
    }

    @Test
    @DisplayName("Try（改善アクション）だけを入力したとき、記録できる（3項目すべてを必須にしない、R2）")
    void shouldAcceptOnlyTry() {
      Retrospective retrospective = record(null, null, TRY, null);

      assertThat(retrospective.getKeep()).isNull();
      assertThat(retrospective.getProblem()).isNull();
      assertThat(retrospective.getTryItem()).isEqualTo(TRY);
    }

    @Test
    @DisplayName("空白だけの項目は未入力として null を持ち、空白をそのまま保存しない")
    void shouldTreatBlankItemsAsMissing() {
      Retrospective retrospective = record("   ", "", TRY, null);

      assertThat(retrospective.getKeep()).isNull();
      assertThat(retrospective.getProblem()).isNull();
      assertThat(retrospective.getTryItem()).isEqualTo(TRY);
    }

    @Test
    @DisplayName("Keep・Problem・Tryがすべて null のとき、IllegalArgumentExceptionとなる")
    void shouldRejectAllMissing() {
      assertThatThrownBy(() -> record(null, null, null, PARTICIPANT_COUNT))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Keep・Problem・Tryがすべて空文字・空白だけのとき、IllegalArgumentExceptionとなる")
    void shouldRejectAllBlank() {
      assertThatThrownBy(() -> record("", " ", "\t", PARTICIPANT_COUNT))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("必須の引数（INF-AD-08 必須）")
  class RequiredArguments {

    @Test
    @DisplayName("ID・スプリントID・開催日時・作成者・作成日時が null のとき、NullPointerExceptionとなる")
    void shouldRejectNullArguments() {
      assertThatThrownBy(
              () ->
                  Retrospective.record(
                      null, SPRINT_ID, HELD_AT, KEEP, null, null, null, CREATED_BY, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  Retrospective.record(
                      RETROSPECTIVE_ID, null, HELD_AT, KEEP, null, null, null, CREATED_BY,
                      CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  Retrospective.record(
                      RETROSPECTIVE_ID, SPRINT_ID, null, KEEP, null, null, null, CREATED_BY,
                      CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  Retrospective.record(
                      RETROSPECTIVE_ID, SPRINT_ID, HELD_AT, KEEP, null, null, null, null,
                      CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  Retrospective.record(
                      RETROSPECTIVE_ID, SPRINT_ID, HELD_AT, KEEP, null, null, null, CREATED_BY,
                      null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("最大文字数（UC-AD-017 制約2、ADR-002）")
  class MaxLength {

    @Test
    @DisplayName("Keep・Problem・Tryの上限は UC-AD-017 制約2 の2000文字である")
    void maxLengthsShouldBe2000() {
      assertThat(Retrospective.KEEP_MAX_LENGTH).isEqualTo(2000);
      assertThat(Retrospective.PROBLEM_MAX_LENGTH).isEqualTo(2000);
      assertThat(Retrospective.TRY_MAX_LENGTH).isEqualTo(2000);
    }

    @Test
    @DisplayName("3項目がそれぞれ最大文字数ちょうどなら記録できる（3項目の合計では数えない）")
    void shouldAcceptEachItemAtMax() {
      String keep = "あ".repeat(Retrospective.KEEP_MAX_LENGTH);
      String problem = "い".repeat(Retrospective.PROBLEM_MAX_LENGTH);
      String tryItem = "う".repeat(Retrospective.TRY_MAX_LENGTH);

      Retrospective retrospective = record(keep, problem, tryItem, null);

      assertThat(retrospective.getKeep()).isEqualTo(keep);
      assertThat(retrospective.getProblem()).isEqualTo(problem);
      assertThat(retrospective.getTryItem()).isEqualTo(tryItem);
    }

    @Test
    @DisplayName("Keepが最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる")
    void shouldRejectTooLongKeep() {
      String over = "あ".repeat(Retrospective.KEEP_MAX_LENGTH + 1);

      assertThatThrownBy(() -> record(over, null, null, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Problemが最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる")
    void shouldRejectTooLongProblem() {
      String over = "い".repeat(Retrospective.PROBLEM_MAX_LENGTH + 1);

      assertThatThrownBy(() -> record(KEEP, over, null, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Tryが最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる")
    void shouldRejectTooLongTry() {
      String over = "う".repeat(Retrospective.TRY_MAX_LENGTH + 1);

      assertThatThrownBy(() -> record(KEEP, null, over, null))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("参加者数の下限（設計判断、ADR-002）")
  class ParticipantCount {

    @Test
    @DisplayName("参加者数の下限は1人である")
    void minimumShouldBeOne() {
      assertThat(Retrospective.PARTICIPANT_COUNT_MIN).isEqualTo(1);
    }

    @Test
    @DisplayName("参加者数が下限ちょうどなら記録でき、下限を1下回るとIllegalArgumentExceptionとなる")
    void shouldBoundParticipantCount() {
      int min = Retrospective.PARTICIPANT_COUNT_MIN;

      assertThat(recordWithParticipants(min).getParticipantCount()).isEqualTo(min);
      assertThatThrownBy(() -> recordWithParticipants(min - 1))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
