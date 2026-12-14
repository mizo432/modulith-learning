package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 利用状況の状態（INF-AD-04 状態遷移）の単体テスト（UC-AD-009）。
 *
 * <p>DB にはコード値だけを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。終端状態（完了）からの遷移の拒否は UsageTest で
 * 確かめる。
 */
@Tag("small")
@DisplayName("利用状況の状態の単体テスト（UC-AD-009、INF-AD-04）")
class UsageStatusTest {

  @Test
  @DisplayName("コード値は測定中・完了の2つで、英語コードで持つ（INF-AD-04 状態遷移、ADR-003）")
  void shouldDefineTwoCodes() {
    assertThat(UsageStatus.values())
        .extracting(Enum::name)
        .containsExactly("MEASURING", "COMPLETED");
  }

  @Test
  @DisplayName("日本語ラベルは項目辞書の状態名と一致する")
  void shouldMapLabels() {
    assertThat(UsageStatus.MEASURING.label()).isEqualTo("測定中");
    assertThat(UsageStatus.COMPLETED.label()).isEqualTo("完了");
  }
}
