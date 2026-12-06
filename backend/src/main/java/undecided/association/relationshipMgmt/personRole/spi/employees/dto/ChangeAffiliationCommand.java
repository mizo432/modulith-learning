package undecided.association.relationshipMgmt.personRole.spi.employees.dto;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 従業員の所属組織を変更するコマンドです（UC-AS-PERSON-007）。 */
public interface ChangeAffiliationCommand {

  /**
   * 従業員の主所属を変更します。
   *
   * <p>現在の主所属を新しい有効開始日で終了し、新しい主所属を作成します。
   *
   * @param employeeId 対象従業員のID
   * @param organizationId 変更後の組織ID（部署も組織として扱う）
   * @param position 変更後の役職
   * @param validFrom 変更の有効開始日（過去日は不可）
   * @return 作成した所属のID
   */
  SnowflakeId change(
      SnowflakeId employeeId,
      SnowflakeId organizationId,
      @Nullable String position,
      LocalDate validFrom);
}
