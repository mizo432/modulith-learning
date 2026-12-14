package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * リリースノートの状態の終端判定の単体テスト（UC-AD-005）。
 *
 * <p>ステートマシン図で公開（Published_AD）は {@code <<exit>>} であり、終端状態は完全に不変とする（docs/plans/issue-778-plan.md
 * C3）。
 */
@Tag("small")
@DisplayName("リリースノートの状態の終端判定の単体テスト（UC-AD-005）")
class ReleaseNoteStatusTerminalTest {

  @Test
  @DisplayName("公開（PUBLISHED）は終端状態である")
  void publishedShouldBeTerminal() {
    assertThat(ReleaseNoteStatus.PUBLISHED.isTerminal()).isTrue();
  }

  @Test
  @DisplayName("ドラフト（DRAFT）は終端状態ではない")
  void draftShouldNotBeTerminal() {
    assertThat(ReleaseNoteStatus.DRAFT.isTerminal()).isFalse();
  }
}
