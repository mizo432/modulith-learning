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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション（INF-AD-09）の更新の単体テスト（UC-AD-020）。
 *
 * <p>修正できるのは進捗と状態だけで（UC-AD-020 基本フロー4、docs/plans/issue-793-plan.md P1・P4）、進捗は必須（制約1、代替フロー
 * 4a）、状態は遷移ルールに従う（制約2、INF-AD-09 状態遷移）。効果確認中（終端状態）の改善アクションはどの更新も拒否する。拒否した
 * ときは値を何も変えない。進捗の最大文字数は ImprovementAction の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("改善アクションの更新の単体テスト（UC-AD-020、INF-AD-09）")
class ImprovementActionUpdateTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId IMPROVEMENT_ACTION_ID = SnowflakeId.of(9701L);
  private static final SnowflakeId RETROSPECTIVE_ID = SnowflakeId.of(9601L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8002L);

  private static final String NAME = "レビュー担当の輪番制";
  private static final String CONTENT = "毎朝のデイリースクラムでレビュー担当を1人決める";
  private static final String ASSIGNEE = "山田太郎";
  private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);

  private static final String PROGRESS = "初週は3日だけ輪番が回った";
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 20, 9, 0);

  private static ImprovementAction recorded() {
    return ImprovementAction.record(
        IMPROVEMENT_ACTION_ID,
        RETROSPECTIVE_ID,
        NAME,
        CONTENT,
        ASSIGNEE,
        DUE_DATE,
        CREATED_BY,
        CREATED_AT);
  }

  /** 指定した状態の改善アクション。前提の状態を作るためだけに、フィールドを直接設定する。 */
  private static ImprovementAction in(ImprovementActionStatus status) {
    ImprovementAction action = recorded();
    ReflectionTestUtils.setField(action, "status", status);
    return action;
  }

  /** 値が記録したときのまま（進捗なし・更新日時は作成日時）で、状態が指定の値であることを確かめる。 */
  private static void assertUnchanged(ImprovementAction action, ImprovementActionStatus status) {
    assertThat(action.getProgress()).isNull();
    assertThat(action.getStatus()).isEqualTo(status);
    assertThat(action.getUpdatedAt()).isEqualTo(CREATED_AT);
  }

  @Nested
  @DisplayName("更新する（基本フロー4〜6）")
  class Update {

    @Test
    @DisplayName("記録した直後の改善アクションは進捗を持たない（記録では進捗を入力しない、P1）")
    void recordedActionShouldHaveNoProgress() {
      assertThat(recorded().getProgress()).isNull();
    }

    @Test
    @DisplayName("進捗と状態を新しい値にし、更新日時を記録する")
    void shouldReplaceProgressAndStatus() {
      ImprovementAction action = recorded();

      action.update(PROGRESS, ImprovementActionStatus.IN_PROGRESS, UPDATED_AT);

      assertThat(action.getProgress()).isEqualTo(PROGRESS);
      assertThat(action.getStatus()).isEqualTo(ImprovementActionStatus.IN_PROGRESS);
      assertThat(action.getUpdatedAt()).isEqualTo(UPDATED_AT);
    }

    @Test
    @DisplayName("更新しても、ID・レトロスペクティブID・アクション名・内容・担当者・期限・作成者・作成日時は変わらない（P4・P6）")
    void shouldKeepNonEditableFields() {
      ImprovementAction action = recorded();

      action.update(PROGRESS, ImprovementActionStatus.IN_PROGRESS, UPDATED_AT);

      assertThat(action.getId()).isEqualTo(IMPROVEMENT_ACTION_ID);
      assertThat(action.getRetrospectiveId()).isEqualTo(RETROSPECTIVE_ID);
      assertThat(action.getName()).isEqualTo(NAME);
      assertThat(action.getContent()).isEqualTo(CONTENT);
      assertThat(action.getAssignee()).isEqualTo(ASSIGNEE);
      assertThat(action.getDueDate()).isEqualTo(DUE_DATE);
      assertThat(action.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(action.getCreatedAt()).isEqualTo(CREATED_AT);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
      "NOT_STARTED, IN_PROGRESS",
      "IN_PROGRESS, COMPLETED",
      "COMPLETED, EFFECT_VERIFYING",
    })
    @DisplayName("INF-AD-09 の遷移表にある前進（未着手→実行中→完了→効果確認中）は更新できる（制約2）")
    void shouldAdvanceAlongTransitionTable(
        ImprovementActionStatus from, ImprovementActionStatus to) {
      ImprovementAction action = in(from);

      action.update(PROGRESS, to, UPDATED_AT);

      assertThat(action.getStatus()).isEqualTo(to);
      assertThat(action.getProgress()).isEqualTo(PROGRESS);
    }

    @Test
    @DisplayName("未着手から効果確認中まで、同じ改善アクションを順に更新できる")
    void shouldAdvanceStepByStepToEffectVerifying() {
      ImprovementAction action = recorded();

      action.update("着手した", ImprovementActionStatus.IN_PROGRESS, UPDATED_AT);
      action.update("輪番が定着した", ImprovementActionStatus.COMPLETED, UPDATED_AT.plusDays(1));
      action.update("効果を測っている", ImprovementActionStatus.EFFECT_VERIFYING, UPDATED_AT.plusDays(2));

      assertThat(action.getStatus()).isEqualTo(ImprovementActionStatus.EFFECT_VERIFYING);
      assertThat(action.getProgress()).isEqualTo("効果を測っている");
      assertThat(action.getUpdatedAt()).isEqualTo(UPDATED_AT.plusDays(2));
    }

    @ParameterizedTest
    @CsvSource({"NOT_STARTED", "IN_PROGRESS", "COMPLETED"})
    @DisplayName("終端状態でなければ、状態を変えずに進捗だけを修正できる（P3）")
    void shouldUpdateProgressOnlyKeepingStatus(ImprovementActionStatus status) {
      ImprovementAction action = in(status);

      action.update(PROGRESS, status, UPDATED_AT);

      assertThat(action.getStatus()).isEqualTo(status);
      assertThat(action.getProgress()).isEqualTo(PROGRESS);
      assertThat(action.getUpdatedAt()).isEqualTo(UPDATED_AT);
    }

    @Test
    @DisplayName("進捗が最大文字数ちょうどのとき、更新できる（ADR-002）")
    void shouldAcceptMaxLengthProgress() {
      ImprovementAction action = recorded();
      String progress = "い".repeat(ImprovementAction.PROGRESS_MAX_LENGTH);

      action.update(progress, ImprovementActionStatus.IN_PROGRESS, UPDATED_AT);

      assertThat(action.getProgress()).isEqualTo(progress);
    }
  }

  @Nested
  @DisplayName("状態遷移ルールに反する更新（制約2）は IllegalStateException で、何も変えない")
  class InvalidTransition {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
      "NOT_STARTED, COMPLETED",
      "NOT_STARTED, EFFECT_VERIFYING",
      "IN_PROGRESS, EFFECT_VERIFYING",
    })
    @DisplayName("飛び越しは拒否する")
    void shouldRejectSkipping(ImprovementActionStatus from, ImprovementActionStatus to) {
      ImprovementAction action = in(from);

      assertThatThrownBy(() -> action.update(PROGRESS, to, UPDATED_AT))
          .isInstanceOf(IllegalStateException.class);
      assertUnchanged(action, from);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
      "IN_PROGRESS, NOT_STARTED",
      "COMPLETED, IN_PROGRESS",
      "COMPLETED, NOT_STARTED",
    })
    @DisplayName("後戻りは拒否する")
    void shouldRejectGoingBack(ImprovementActionStatus from, ImprovementActionStatus to) {
      ImprovementAction action = in(from);

      assertThatThrownBy(() -> action.update(PROGRESS, to, UPDATED_AT))
          .isInstanceOf(IllegalStateException.class);
      assertUnchanged(action, from);
    }
  }

  @Nested
  @DisplayName("終端状態（効果確認中）は完全に不変（INF-AD-09 で効果確認中の遷移先は「-」）")
  class Terminal {

    @ParameterizedTest
    @CsvSource({"EFFECT_VERIFYING", "COMPLETED", "IN_PROGRESS", "NOT_STARTED"})
    @DisplayName("効果確認中の改善アクションは、同じ状態で進捗だけを修正する場合も含め、IllegalStateExceptionとなり何も変えない")
    void shouldRejectAnyUpdateOfTerminalAction(ImprovementActionStatus to) {
      ImprovementAction action = in(ImprovementActionStatus.EFFECT_VERIFYING);

      assertThatThrownBy(() -> action.update(PROGRESS, to, UPDATED_AT))
          .isInstanceOf(IllegalStateException.class);
      assertUnchanged(action, ImprovementActionStatus.EFFECT_VERIFYING);
    }

    @Test
    @DisplayName("効果確認中の改善アクションを空白の進捗で更新したときも、入力の検証より先に終端状態として拒否する（IllegalStateException）")
    void shouldRejectTerminalBeforeValidatingProgress() {
      ImprovementAction action = in(ImprovementActionStatus.EFFECT_VERIFYING);

      assertThatThrownBy(
              () -> action.update("  ", ImprovementActionStatus.EFFECT_VERIFYING, UPDATED_AT))
          .isInstanceOf(IllegalStateException.class);
      assertUnchanged(action, ImprovementActionStatus.EFFECT_VERIFYING);
    }
  }

  @Nested
  @DisplayName("進捗の検証（代替フロー4a、制約1、ADR-002）。拒否したときは何も変えない")
  class Validation {

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　\t"})
    @DisplayName("進捗が空・空白だけのとき、IllegalArgumentExceptionとなり、状態も書き換えない（制約1）")
    void shouldRejectBlankProgress(String progress) {
      ImprovementAction action = recorded();

      assertThatThrownBy(
              () -> action.update(progress, ImprovementActionStatus.IN_PROGRESS, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(action, ImprovementActionStatus.NOT_STARTED);
    }

    @Test
    @DisplayName("進捗が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなり、状態も書き換えない（ADR-002）")
    void shouldRejectTooLongProgress() {
      ImprovementAction action = recorded();
      String over = "い".repeat(ImprovementAction.PROGRESS_MAX_LENGTH + 1);

      assertThatThrownBy(() -> action.update(over, ImprovementActionStatus.IN_PROGRESS, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(action, ImprovementActionStatus.NOT_STARTED);
    }

    @Test
    @DisplayName("進捗・状態・更新日時がnullのとき、NullPointerExceptionとなり何も変えない")
    void shouldRejectNulls() {
      ImprovementAction action = recorded();

      assertThatThrownBy(() -> update(action, null, ImprovementActionStatus.IN_PROGRESS, UPDATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> update(action, PROGRESS, null, UPDATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> update(action, PROGRESS, ImprovementActionStatus.IN_PROGRESS, null))
          .isInstanceOf(NullPointerException.class);
      assertUnchanged(action, ImprovementActionStatus.NOT_STARTED);
    }

    private static void update(
        ImprovementAction action,
        @Nullable String progress,
        @Nullable ImprovementActionStatus status,
        @Nullable LocalDateTime now) {
      action.update(progress, status, now);
    }
  }
}
