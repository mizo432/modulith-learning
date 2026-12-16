package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 評価基準の状態（ST-PR-02）の単体テスト（UC-PR-001）。
 *
 * <p>ステート一覧の評価基準の状態は未定義（ST-PR-01）と定義済み（ST-PR-02）だけで、未定義は行がないことで表す
 * （docs/plans/issue-1016-plan.md）。UC-PR-001 が作るのは定義済みだけ。
 */
@Tag("small")
@DisplayName("評価基準の状態の単体テスト（UC-PR-001、ST-PR-02）")
class EvaluationCriteriaStatusTest {

  @Test
  @DisplayName("コード値は定義済み（DEFINED）だけで、英語コードで持つ（ADR-003）")
  void shouldDefineDefinedOnly() {
    assertThat(EvaluationCriteriaStatus.values()).extracting(Enum::name).containsExactly("DEFINED");
  }

  @Test
  @DisplayName("日本語ラベルはステート一覧の状態名「定義済み」と一致する")
  void shouldMapLabel() {
    assertThat(EvaluationCriteriaStatus.DEFINED.label()).isEqualTo("定義済み");
  }

  @Test
  @DisplayName("コード値はDBの状態列の最大文字数に収まる（ADR-002）")
  void codesShouldFitStatusColumn() {
    assertThat(EvaluationCriteriaStatus.values())
        .allSatisfy(
            status ->
                assertThat(status.name().length())
                    .isLessThanOrEqualTo(EvaluationCriteria.STATUS_MAX_LENGTH));
  }
}
