package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDate;

/**
 * 利用状況確認コマンド（UC-AD-009）。操作者は受け取らない（INF-AD-04 に登録者の属性がなく、役割の判定もしない、
 * docs/plans/issue-782-plan.md W3）。
 *
 * @param featureName 利用状況を確認する機能名
 * @param periodStart 測定期間開始
 * @param periodEnd 測定期間終了
 */
record CheckUsageCommand(String featureName, LocalDate periodStart, LocalDate periodEnd) {}
