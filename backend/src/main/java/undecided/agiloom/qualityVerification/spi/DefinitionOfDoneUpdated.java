package undecided.agiloom.qualityVerification.spi;

import java.time.LocalDateTime;
import java.util.List;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-QL-002「Definition of Doneが更新された」（UC-QL-002 後置条件2）。
 *
 * <p>EVT-QL-002 の属性（ID・発生日時・完成基準・チーム）に対応する。情報一覧で INF-QL-01 の証跡要が Y のため、更新者も持つ。履歴管理要が
 * Y のため、更新ごとにイベント発行ログに残す（docs/plans/issue-1034-plan.md D9・D10）。
 *
 * @param definitionOfDoneId 更新した DoD の ID
 * @param scrumTeamId DoD のスクラムチームの ID
 * @param criteria 更新後の完成基準の項目の内容（入力の順）
 * @param updatedBy 更新した従業員の ID（SM または開発者）
 * @param updatedAt 更新日時
 */
public record DefinitionOfDoneUpdated(
    SnowflakeId definitionOfDoneId,
    SnowflakeId scrumTeamId,
    List<String> criteria,
    SnowflakeId updatedBy,
    LocalDateTime updatedAt) {

  public DefinitionOfDoneUpdated {
    criteria = List.copyOf(criteria);
  }
}
