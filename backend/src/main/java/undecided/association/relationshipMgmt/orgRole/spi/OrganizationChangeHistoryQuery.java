package undecided.association.relationshipMgmt.orgRole.spi;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 組織変更履歴を取得するためのクエリインターフェースです（UC-AS-ORG-013）。 */
public interface OrganizationChangeHistoryQuery {

  /**
   * 条件に一致する組織変更履歴を変更日時の新しい順に取得します。
   *
   * @param organizationId 対象組織ID（null の場合は条件なし）
   * @param changeType 変更タイプ（null の場合は条件なし）
   * @param changedFrom 変更日時の下限（null の場合は条件なし）
   * @param changedTo 変更日時の上限（null の場合は条件なし）
   * @return 条件に一致する組織変更履歴のリスト
   */
  List<OrganizationChangeHistory> search(
      @Nullable SnowflakeId organizationId,
      @Nullable String changeType,
      @Nullable LocalDateTime changedFrom,
      @Nullable LocalDateTime changedTo);
}
