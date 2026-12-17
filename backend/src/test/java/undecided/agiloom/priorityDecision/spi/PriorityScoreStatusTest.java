package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 優先順位スコアの状態の単体テスト（UC-PR-004）。
 *
 * <p>INF-PR-02 の状態遷移「未評価 → 評価中」のトリガーが UC-PR-004。未評価はスコアがないことで表し、コード値は評価中だけを持つ
 * （docs/plans/issue-1019-plan.md M5）。
 */
@Tag("small")
@DisplayName("優先順位スコアの状態の単体テスト（UC-PR-004）")
class PriorityScoreStatusTest {

  @Test
  @DisplayName("コード値は評価中（EVALUATING）だけで、英語コードで持つ（ADR-003）")
  void shouldDefineEvaluatingOnly() {
    assertThat(PriorityScoreStatus.values()).extracting(Enum::name).containsExactly("EVALUATING");
  }

  @Test
  @DisplayName("日本語ラベルはBUC-PR-02の状態名「評価中」と一致する")
  void shouldMapLabel() {
    assertThat(PriorityScoreStatus.EVALUATING.label()).isEqualTo("評価中");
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
