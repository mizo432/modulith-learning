package undecided.association.relationshipMgmt.personRole.spi.employees;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 従業員の状態を表す区分値です（ST-AS-PERSON-001／002）。
 *
 * <p>DB にはコード値（enum 定数名）のみを保持し、日本語ラベルはこの enum で対応付けます（ADR-003）。
 */
@Getter
@RequiredArgsConstructor
public enum EmployeeStatus {
  /** 有効（在籍中）。 */
  ACTIVE("有効"),
  /** 無効（退社）。 */
  INACTIVE("無効");

  /** DB の列長。 */
  public static final int MAX_LENGTH = 20;

  private final String label;
}
