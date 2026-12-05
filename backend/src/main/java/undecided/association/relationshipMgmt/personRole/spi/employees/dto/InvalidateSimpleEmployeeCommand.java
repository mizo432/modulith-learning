package undecided.association.relationshipMgmt.personRole.spi.employees.dto;

import undecided.supporting.snowflake.SnowflakeId;

/** 従業員を無効化（退社処理）するコマンドです（UC-AS-PERSON-003）。 */
public interface InvalidateSimpleEmployeeCommand {

  /**
   * 従業員を無効化します。
   *
   * @param employeeId 無効化する従業員のID
   */
  void invalidate(SnowflakeId employeeId);
}
