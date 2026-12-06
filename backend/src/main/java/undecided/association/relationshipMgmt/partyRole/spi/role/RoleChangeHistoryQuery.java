package undecided.association.relationshipMgmt.partyRole.spi.role;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** ロール変更履歴を取得するためのクエリインターフェースです（UC-AS-PARTY-ROLE-008）。 */
public interface RoleChangeHistoryQuery {

  /**
   * 条件に一致するロール変更履歴を変更日時の新しい順に取得します。
   *
   * @param roleId 対象ロールID（null の場合は条件なし）
   * @param changeType 変更タイプ（null の場合は条件なし）
   * @param changedFrom 変更日時の下限（null の場合は条件なし）
   * @param changedTo 変更日時の上限（null の場合は条件なし）
   * @return 条件に一致するロール変更履歴のリスト
   */
  List<RoleChangeHistory> search(
      @Nullable SnowflakeId roleId,
      @Nullable String changeType,
      @Nullable LocalDateTime changedFrom,
      @Nullable LocalDateTime changedTo);
}
