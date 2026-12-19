package undecided.agiloom.qualityVerification.spi;

import java.time.LocalDateTime;
import java.util.List;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-QL-001「Definition of Doneが定義された」（UC-QL-001 後置条件2）。
 *
 * <p>EVT-QL-001 の属性（ID・発生日時・完成基準・チーム）に対応する。情報一覧で INF-QL-01 の証跡要が Y のため、定義者も持つ
 * （docs/plans/issue-1033-plan.md D9・M9）。
 *
 * @param definitionOfDoneId 登録した DoD の ID
 * @param scrumTeamId DoD を定義したスクラムチームの ID
 * @param criteria 完成基準の項目の内容（入力の順）
 * @param definedBy 定義した従業員の ID（SM または開発者）
 * @param definedAt 定義日時
 */
public record DefinitionOfDoneDefined(
    SnowflakeId definitionOfDoneId,
    SnowflakeId scrumTeamId,
    List<String> criteria,
    SnowflakeId definedBy,
    LocalDateTime definedAt) {

  public DefinitionOfDoneDefined {
    criteria = List.copyOf(criteria);
  }
}
