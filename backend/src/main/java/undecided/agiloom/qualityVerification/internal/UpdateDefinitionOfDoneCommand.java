package undecided.agiloom.qualityVerification.internal;

import java.util.List;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done 更新コマンド（UC-QL-002）。タイトルは UC の修正対象ではないため持たない（docs/plans/issue-1034-plan.md D4）。
 *
 * @param scrumTeamId DoD を更新するスクラムチームの ID
 * @param criteria 更新後の完成基準の項目の内容（入力の順）
 * @param actorEmployeeId 更新を操作した従業員の ID（チームの SM または開発者であることを検証する）
 */
record UpdateDefinitionOfDoneCommand(
    SnowflakeId scrumTeamId, List<String> criteria, SnowflakeId actorEmployeeId) {}
