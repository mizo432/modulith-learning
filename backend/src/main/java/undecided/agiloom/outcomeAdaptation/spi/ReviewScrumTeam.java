package undecided.agiloom.outcomeAdaptation.spi;

import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Review 参加者の照合（UC-SR-003 制約1・2）に使うスクラムチームの構成。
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
}
