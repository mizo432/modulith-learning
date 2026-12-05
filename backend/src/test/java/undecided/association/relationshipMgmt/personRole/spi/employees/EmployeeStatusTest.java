package undecided.association.relationshipMgmt.personRole.spi.employees;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** {@link EmployeeStatus} の単体テストです。コード値と日本語ラベルの対応を検証します（ADR-003）。 */
@Tag("small")
@DisplayName("EmployeeStatusの単体テスト")
class EmployeeStatusTest {

  @Test
  @DisplayName("ACTIVEとINACTIVEの2値を持ち、日本語ラベルが対応付くこと")
  void shouldMapCodesToLabels() {
    assertThat(EmployeeStatus.values())
        .containsExactly(EmployeeStatus.ACTIVE, EmployeeStatus.INACTIVE);
    assertThat(EmployeeStatus.ACTIVE.getLabel()).isEqualTo("有効");
    assertThat(EmployeeStatus.INACTIVE.getLabel()).isEqualTo("無効");
  }
}
