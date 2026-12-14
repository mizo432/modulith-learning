package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * デプロイ結果の状態（INF-AD-03 状態）の単体テスト（UC-AD-007）。
 *
 * <p>DB にはコード値だけを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。終端状態（成功・ロールバック）からの遷移の拒否は
 * DeployResultTest で確かめる。
 */
@Tag("small")
@DisplayName("デプロイ結果の状態の単体テスト（UC-AD-007、INF-AD-03）")
class DeployResultStatusTest {

  @Test
  @DisplayName("コード値はデプロイ中・成功・失敗・ロールバックの4つで、英語コードで持つ（INF-AD-03 状態、ADR-003）")
  void shouldDefineFourCodes() {
    assertThat(DeployResultStatus.values())
        .extracting(Enum::name)
        .containsExactly("DEPLOYING", "SUCCESS", "FAILED", "ROLLBACK");
  }

  @Test
  @DisplayName("日本語ラベルは項目辞書の状態名と一致する")
  void shouldMapLabels() {
    assertThat(DeployResultStatus.DEPLOYING.label()).isEqualTo("デプロイ中");
    assertThat(DeployResultStatus.SUCCESS.label()).isEqualTo("成功");
    assertThat(DeployResultStatus.FAILED.label()).isEqualTo("失敗");
    assertThat(DeployResultStatus.ROLLBACK.label()).isEqualTo("ロールバック");
  }
}
