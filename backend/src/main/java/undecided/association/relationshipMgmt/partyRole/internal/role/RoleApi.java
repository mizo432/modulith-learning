package undecided.association.relationshipMgmt.partyRole.internal.role;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.association.relationshipMgmt.partyRole.spi.role.RoleChangeHistory;
import undecided.association.relationshipMgmt.partyRole.spi.role.RoleChangeHistoryQuery;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * RoleApiは、ロール情報を管理するためのREST APIコントローラーです。
 *
 * <p>主に以下の機能を提供します: - 指定されたエンドポイントへのリクエストに対して、ロール情報を返却します。
 *
 * <p>アノテーション: - `@RestController`: Spring FrameworkにおけるREST APIコントローラーとしての役割を示します。 -
 * `@RequestMapping`: 基本URLを設定し、このコントローラーが処理するリクエストを定義します。 - `@GetMapping`: HTTP
 * GETリクエストをこのメソッドにマッピングします。
 *
 * <p>エンドポイント: - `/api/roles`: 基本URLにマッピングされており、ロールデータを返却するために使用されます。
 *
 * <p>戻り値: - `Role`: システムで管理されるロールを表すオブジェクト。
 */
@RestController
@RequestMapping("/api/roles")
public class RoleApi {

  private final Clock clock;

  private final RoleChangeHistoryQuery historyQuery;

  public RoleApi(Clock clock, RoleChangeHistoryQuery historyQuery) {
    this.clock = clock;
    this.historyQuery = historyQuery;
  }
  @GetMapping
  Role get() {
    return Role.create(
        undecided.supporting.snowflake.SnowflakeId.EMPTY,
        "",
        "",
        "",
        null,
        LocalDateTime.now(clock),
        null);
  }

  /**
   * ロール変更履歴を検索します（UC-AS-PARTY-ROLE-008）。
   *
   * @param roleId 対象ロールID（任意）
   * @param changeType 変更タイプ（任意）
   * @param from 変更日時の下限（任意）
   * @param to 変更日時の上限（任意）
   * @return 条件に一致するロール変更履歴のリスト（変更日時の新しい順）
   */
  @GetMapping("/history")
  List<RoleChangeHistory> findHistory(
      @RequestParam(name = "roleId", required = false) @Nullable String roleId,
      @RequestParam(name = "changeType", required = false) @Nullable String changeType,
      @RequestParam(name = "from", required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          @Nullable
          LocalDateTime from,
      @RequestParam(name = "to", required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          @Nullable
          LocalDateTime to) {
    @Nullable
    SnowflakeId roleSnowflakeId =
        (roleId == null || roleId.isBlank()) ? null : SnowflakeId.of(Long.parseLong(roleId));
    return historyQuery.search(roleSnowflakeId, changeType, from, to);
  }
}
