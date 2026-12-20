package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 優先順位スコアの状態の単体テスト（UC-PR-004・UC-PR-008）。
 *
 * <p>INF-PR-02 の状態遷移「未評価 → 評価中」のトリガーが UC-PR-004、「評価済み → 未決定」のトリガーが UC-PR-008。未評価はスコアが
 * ないことで表し（docs/plans/issue-1019-plan.md M5）、「評価済み」は持たず、計算すると評価中から未決定（UNDECIDED）にする
 * （docs/plans/issue-1023-plan.md M5）。
 */
@Tag("small")
@DisplayName("優先順位スコアの状態の単体テスト（UC-PR-004・UC-PR-008）")
class PriorityScoreStatusTest {

  @Test
  @DisplayName("コード値は評価中（EVALUATING）と未決定（UNDECIDED）で、英語コードで持つ（ADR-003、UC-PR-008 M5）")
  void shouldDefineEvaluatingAndUndecided() {
    assertThat(PriorityScoreStatus.values())
        .extracting(Enum::name)
        .containsExactly("EVALUATING", "UNDECIDED");
  }

  @Test
  @DisplayName("日本語ラベルはBUC-PR-02の状態名「評価中」と一致する")
  void shouldMapLabel() {
    assertThat(PriorityScoreStatus.EVALUATING.label()).isEqualTo("評価中");
  }

  @Test
  @DisplayName("未決定の日本語ラベルはINF-PR-02の状態名「未決定」と一致する（UC-PR-008）")
  void shouldMapUndecidedLabel() {
    assertThat(PriorityScoreStatus.UNDECIDED.label()).isEqualTo("未決定");
  }

  @Test
  @DisplayName("コード値はDBの状態列の最大文字数に収まる（ADR-002）")
  void codesShouldFitStatusColumn() {
    assertThat(PriorityScoreStatus.values())
        .allSatisfy(
            status ->
                assertThat(status.name().length())
                    .isLessThanOrEqualTo(PriorityScore.STATUS_MAX_LENGTH));
  }
}
