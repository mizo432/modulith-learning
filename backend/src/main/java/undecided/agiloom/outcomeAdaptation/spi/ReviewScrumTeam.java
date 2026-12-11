package undecided.agiloom.outcomeAdaptation.spi;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Review 参加者の照合（UC-SR-003 制約1・2）と、デモを記録できる開発者の判定（UC-SR-006 関連アクター ACT-04）に使うスクラムチームの構成。
 *
 * @param scrumTeamId スクラムチームの ID
 * @param poEmployeeId PO の従業員 ID（割り当てがなければ null）
 * @param smEmployeeId SM の従業員 ID（割り当てがなければ null）
 * @param memberEmployeeIds メンバーの従業員 ID（PO・SM を含む登録もある）
 */
public record ReviewScrumTeam(
    SnowflakeId scrumTeamId,
    @Nullable SnowflakeId poEmployeeId,
    @Nullable SnowflakeId smEmployeeId,
    List<SnowflakeId> memberEmployeeIds) {

  public ReviewScrumTeam {
    memberEmployeeIds = List.copyOf(memberEmployeeIds);
  }

  /**
   * 従業員がこのチームの開発者か（メンバーに含まれ、PO でも SM でもないか）を返す。
   *
   * <p>PO・SM がメンバーとしても登録されている場合も、開発者とはみなさない。
   *
   * @param employeeId 従業員の ID
   * @return 開発者であれば true
   */
  public boolean isDeveloper(SnowflakeId employeeId) {
    return memberEmployeeIds.contains(employeeId)
        && !Objects.equals(employeeId, poEmployeeId)
        && !Objects.equals(employeeId, smEmployeeId);
  }
}
