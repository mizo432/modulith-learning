package undecided.association.relationshipMgmt.orgRole.internal.organization;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationChangeHistory;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationChangeHistoryQuery;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationQuery;
import undecided.association.relationshipMgmt.personRole.spi.Affiliation;
import undecided.association.relationshipMgmt.personRole.spi.AffiliationQuery;
import undecided.supporting.snowflake.SnowflakeId;

/** 組織に関連するAPIエンドポイントを提供するコントローラクラスです。 このクラスは組織データの取得およびIDを基にした検索機能を提供します。 */
@RestController
@RequestMapping("/api/organizations")
@RequiredArgsConstructor
public class OrganizationApi {
  private final OrganizationQuery organizationQuery;

  private final OrganizationChangeHistoryQuery historyQuery;

  private final AffiliationQuery affiliationQuery;

  /**
   * すべての組織データを取得します。
   *
   * @return 組織オブジェクトのリスト
   */
  @GetMapping()
  List<Organization> findAll() {
    return organizationQuery.findAll();
  }

  /**
   * 指定されたIDに基づいて組織を検索します。
   *
   * @param id 検索対象の組織を識別するID（文字列で受け取りSnowflakeIdに変換）
   * @return 指定されたIDに対応する組織オブジェクト
   * @throws EntityNotFoundException 指定されたIDに対応する組織が見つからない場合
   */
  @GetMapping("/{id}")
  Organization findById(@PathVariable("id") String id) {
    SnowflakeId snowflakeId = SnowflakeId.of(Long.parseLong(id));
    return organizationQuery
        .findById(snowflakeId)
        .orElseThrow(() -> new EntityNotFoundException("Organization not found: " + id));
  }

  /**
   * 組織変更履歴を検索します（UC-AS-ORG-013）。
   *
   * @param organizationId 対象組織ID（任意）
   * @param changeType 変更タイプ（任意）
   * @param from 変更日時の下限（任意）
   * @param to 変更日時の上限（任意）
   * @return 条件に一致する組織変更履歴のリスト（変更日時の新しい順）
   */
  @GetMapping("/history")
  List<OrganizationChangeHistory> findHistory(
      @RequestParam(name = "organizationId", required = false) @Nullable String organizationId,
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
    SnowflakeId organizationSnowflakeId =
        (organizationId == null || organizationId.isBlank())
            ? null
            : SnowflakeId.of(Long.parseLong(organizationId));
    return historyQuery.search(organizationSnowflakeId, changeType, from, to);
  }

  /**
   * 指定した組織の所属従業員一覧を取得します（UC-AS-ORG-014）。
   *
   * @param id 対象組織のID（文字列で受け取りSnowflakeIdに変換）
   * @return 所属の一覧（所属が無い場合は空リスト）
   */
  @GetMapping("/{id}/employees")
  List<Affiliation> findMembers(@PathVariable("id") String id) {
    SnowflakeId snowflakeId = SnowflakeId.of(Long.parseLong(id));
    return affiliationQuery.findByOrganizationId(snowflakeId);
  }
}
