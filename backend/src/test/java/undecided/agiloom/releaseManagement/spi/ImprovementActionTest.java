package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション（INF-AD-09）の単体テスト（UC-AD-019）。
 *
 * <p>UC-AD-019 の「改善アクション」は内容として持ち、必須・1000 文字以内とする（UC-AD-019 制約1・制約2、
 * docs/plans/issue-792-plan.md R1）。アクション名は必須・255 文字以内（INF-AD-09 必須、R2）、担当者は名前の文字列で必須・255 文字
 * 以内（UC 制約1、R5）、期限は必須（BUC-AD-08 制約1、R4）。初期状態は未着手（INF-AD-09 状態遷移、R8）、更新日時は作成日時（R10）。
 * 最大文字数は ImprovementAction の定数を基準に組み立て、数値を直書きしない（ADR-002）。ただし UC 本文が明示する上限（1000）だけは、
 * 定数がその値であることを直接確かめる。
 */
@Tag("small")
@DisplayName("改善アクションの単体テスト（UC-AD-019、INF-AD-09）")
class ImprovementActionTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId IMPROVEMENT_ACTION_ID = SnowflakeId.of(9701L);
  private static final SnowflakeId RETROSPECTIVE_ID = SnowflakeId.of(9601L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8002L);

  private static final String NAME = "レビュー担当の輪番制";
  private static final String CONTENT = "毎朝のデイリースクラムでレビュー担当を1人決める";
  private static final String ASSIGNEE = "山田太郎";
  private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);

  private static ImprovementAction record(
      @Nullable String name, @Nullable String content, @Nullable String assignee) {
    return ImprovementAction.record(
        IMPROVEMENT_ACTION_ID,
        RETROSPECTIVE_ID,
        name,
        content,
        assignee,
        DUE_DATE,
        CREATED_BY,
        CREATED_AT);
  }

  @Nested
  @DisplayName("記録（基本フロー3〜5、状態）")
  class Record {

    @Test
    @DisplayName("記録したとき、入力値・レトロスペクティブID・作成者・作成日時を持ち、状態は未着手（初期状態）、更新日時は作成日時になる")
    void shouldRecordAsNotStarted() {
      ImprovementAction action = record(NAME, CONTENT, ASSIGNEE);

      assertThat(action.getId()).isEqualTo(IMPROVEMENT_ACTION_ID);
      assertThat(action.getRetrospectiveId()).isEqualTo(RETROSPECTIVE_ID);
      assertThat(action.getName()).isEqualTo(NAME);
      assertThat(action.getContent()).isEqualTo(CONTENT);
      assertThat(action.getAssignee()).isEqualTo(ASSIGNEE);
      assertThat(action.getDueDate()).isEqualTo(DUE_DATE);
      assertThat(action.getStatus()).isEqualTo(ImprovementActionStatus.NOT_STARTED);
      assertThat(action.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(action.getCreatedAt()).isEqualTo(CREATED_AT);
      assertThat(action.getUpdatedAt()).isEqualTo(CREATED_AT);
      assertThat(action.getVersion()).isNull();
    }
  }

  @Nested
  @DisplayName("必須の文字列項目（UC-AD-019 制約1・代替フロー3a、INF-AD-09 必須）")
  class RequiredText {

    @Test
    @DisplayName("アクション名が空文字・空白だけのとき、IllegalArgumentExceptionとなる（R2）")
    void shouldRejectBlankName() {
      assertThatThrownBy(() -> record("", CONTENT, ASSIGNEE))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> record("   ", CONTENT, ASSIGNEE))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("内容（UCの「改善アクション」）が空文字・空白だけのとき、IllegalArgumentExceptionとなる（制約1、R1）")
    void shouldRejectBlankContent() {
      assertThatThrownBy(() -> record(NAME, "", ASSIGNEE))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> record(NAME, " \t", ASSIGNEE))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("担当者が空文字・空白だけのとき、IllegalArgumentExceptionとなる（制約1）")
    void shouldRejectBlankAssignee() {
      assertThatThrownBy(() -> record(NAME, CONTENT, ""))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> record(NAME, CONTENT, "  "))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("必須の引数（INF-AD-09 必須、BUC-AD-08 制約1）")
  class RequiredArguments {

    @Test
    @DisplayName("ID・レトロスペクティブIDが null のとき、NullPointerExceptionとなる")
    void shouldRejectNullIds() {
      assertThatThrownBy(
              () ->
                  ImprovementAction.record(
                      null, RETROSPECTIVE_ID, NAME, CONTENT, ASSIGNEE, DUE_DATE, CREATED_BY,
                      CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  ImprovementAction.record(
                      IMPROVEMENT_ACTION_ID, null, NAME, CONTENT, ASSIGNEE, DUE_DATE, CREATED_BY,
                      CREATED_AT))
          .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("アクション名・内容・担当者が null のとき、NullPointerExceptionとなる")
    void shouldRejectNullTexts() {
      assertThatThrownBy(() -> record(null, CONTENT, ASSIGNEE))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> record(NAME, null, ASSIGNEE))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> record(NAME, CONTENT, null))
          .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("期限が null のとき、NullPointerExceptionとなる（期限は必須、R4）")
    void shouldRejectNullDueDate() {
      assertThatThrownBy(
              () ->
                  ImprovementAction.record(
                      IMPROVEMENT_ACTION_ID, RETROSPECTIVE_ID, NAME, CONTENT, ASSIGNEE, null,
                      CREATED_BY, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("作成者・作成日時が null のとき、NullPointerExceptionとなる")
    void shouldRejectNullAuditArguments() {
      assertThatThrownBy(
              () ->
                  ImprovementAction.record(
                      IMPROVEMENT_ACTION_ID, RETROSPECTIVE_ID, NAME, CONTENT, ASSIGNEE, DUE_DATE,
                      null, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  ImprovementAction.record(
                      IMPROVEMENT_ACTION_ID, RETROSPECTIVE_ID, NAME, CONTENT, ASSIGNEE, DUE_DATE,
                      CREATED_BY, null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("最大文字数（UC-AD-019 制約2、ADR-002）")
  class MaxLength {

    @Test
    @DisplayName("内容の上限は UC-AD-019 制約2 の1000文字である（EVT-AD-012 の2000文字は採らない、R1）")
    void contentMaxLengthShouldBe1000() {
      assertThat(ImprovementAction.CONTENT_MAX_LENGTH).isEqualTo(1000);
    }

    @Test
    @DisplayName("アクション名・内容・担当者がそれぞれ最大文字数ちょうどなら記録できる")
    void shouldAcceptEachItemAtMax() {
      String name = "あ".repeat(ImprovementAction.NAME_MAX_LENGTH);
      String content = "い".repeat(ImprovementAction.CONTENT_MAX_LENGTH);
      String assignee = "う".repeat(ImprovementAction.ASSIGNEE_MAX_LENGTH);

      ImprovementAction action = record(name, content, assignee);

      assertThat(action.getName()).isEqualTo(name);
      assertThat(action.getContent()).isEqualTo(content);
      assertThat(action.getAssignee()).isEqualTo(assignee);
    }

    @Test
    @DisplayName("内容が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる（制約2）")
    void shouldRejectTooLongContent() {
      String over = "い".repeat(ImprovementAction.CONTENT_MAX_LENGTH + 1);

      assertThatThrownBy(() -> record(NAME, over, ASSIGNEE))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("アクション名が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる（R2）")
    void shouldRejectTooLongName() {
      String over = "あ".repeat(ImprovementAction.NAME_MAX_LENGTH + 1);

      assertThatThrownBy(() -> record(over, CONTENT, ASSIGNEE))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("担当者が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる（R5）")
    void shouldRejectTooLongAssignee() {
      String over = "う".repeat(ImprovementAction.ASSIGNEE_MAX_LENGTH + 1);

      assertThatThrownBy(() -> record(NAME, CONTENT, over))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
