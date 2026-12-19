package undecided.agiloom.qualityVerification.internal;

import java.util.List;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done 定義コマンド（UC-QL-001）。
 *
 * @param scrumTeamId DoD を定義するスクラムチームの ID
 * @param title タイトル
 * @param criteria 完成基準の項目の内容（入力の順）
 * @param actorEmployeeId 定義を操作した従業員の ID（チームの SM または開発者であることを検証する）
 */
record DefineDefinitionOfDoneCommand(
    SnowflakeId scrumTeamId, String title, List<String> criteria, SnowflakeId actorEmployeeId) {}
