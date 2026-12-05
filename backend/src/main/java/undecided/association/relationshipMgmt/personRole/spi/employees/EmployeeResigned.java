package undecided.association.relationshipMgmt.personRole.spi.employees;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 従業員退社完了イベント（EVT-AS-PERSON-003）。
 *
 * <p>従業員が無効化（退社処理）されたときに発行されます（UC-AS-PERSON-003）。
 *
 * @param employeeId 退社した従業員のID
 * @param resignedAt 退社処理を行った日時
 */
public record EmployeeResigned(SnowflakeId employeeId, LocalDateTime resignedAt) {}
