package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * 改善アクションの状態遷移ルール（UC-AD-020 制約2、INF-AD-09 状態遷移）の単体テスト。
 *
 * <p>INF-AD-09 の状態遷移表は 未着手 → 実行中 → 完了 → 効果確認中 で、各遷移のトリガーは UC-AD-020、効果確認中の遷移先は「-」
 * （終端状態）である。状態を進めずに進捗だけを修正できるよう、終端状態でなければ同じ状態のままの更新を許す
 * （docs/plans/issue-793-plan.md P3）。飛び越しと後戻りは許さない。判定は enum 定数で行う（ADR-003）。
 */
@Tag("small")
@DisplayName("改善アクションの状態遷移ルールの単体テスト（UC-AD-020 制約2、INF-AD-09）")
class ImprovementActionStatusTransitionTest {

  @Test
  @DisplayName("終端状態は効果確認中だけである（INF-AD-09 で効果確認中の遷移先は「-」）")
  void onlyEffectVerifyingShouldBeTerminal() {
    assertThat(
            Arrays.stream(ImprovementActionStatus.values())
                .filter(ImprovementActionStatus::isTerminal))
        .containsExactly(ImprovementActionStatus.EFFECT_VERIFYING);
  }

  @ParameterizedTest(name = "{0} → {1} は {2}")
  @CsvSource({
    // 隣の状態への前進（INF-AD-09 の遷移表）
    "NOT_STARTED, IN_PROGRESS, true",
    "IN_PROGRESS, COMPLETED, true",
    "COMPLETED, EFFECT_VERIFYING, true",
    // 同じ状態のまま（進捗だけの修正、P3）
    "NOT_STARTED, NOT_STARTED, true",
    "IN_PROGRESS, IN_PROGRESS, true",
    "COMPLETED, COMPLETED, true",
    // 飛び越し
    "NOT_STARTED, COMPLETED, false",
    "NOT_STARTED, EFFECT_VERIFYING, false",
    "IN_PROGRESS, EFFECT_VERIFYING, false",
    // 後戻り
    "IN_PROGRESS, NOT_STARTED, false",
    "COMPLETED, IN_PROGRESS, false",
    "COMPLETED, NOT_STARTED, false",
  })
  @DisplayName("終端状態でない状態からは、同じ状態と隣の状態への前進だけを許し、飛び越しと後戻りは許さない")
  void shouldFollowTransitionTable(
      ImprovementActionStatus from, ImprovementActionStatus to, boolean allowed) {
    assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
  }

  @ParameterizedTest
  @EnumSource(
      value = ImprovementActionStatus.class,
      names = {"NOT_STARTED", "IN_PROGRESS", "COMPLETED"})
  @DisplayName("効果確認中（終端状態）から他の状態へは遷移できない")
  void shouldNotLeaveTerminalStatus(ImprovementActionStatus to) {
    assertThat(ImprovementActionStatus.EFFECT_VERIFYING.canTransitionTo(to)).isFalse();
  }
}
