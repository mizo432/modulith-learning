package undecided.association.relationshipMgmt.orgRole.internal.organization;

import org.jspecify.annotations.Nullable;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.supporting.snowflake.SnowflakeId;

/** 組織情報の変更（Command）を担当するインターフェースです。 */
public interface OrganizationCommand {

  /**
   * 組織の基本情報を更新します。
   *
   * @param organizationId 更新対象の組織ID
   * @param organization 更新後の組織情報
   */
  void update(SnowflakeId organizationId, Organization organization);

  /**
   * 組織を無効化します。
   *
   * @param organizationId 無効化する組織のID
   */
  void deactivate(SnowflakeId organizationId);

  /**
   * 組織の親組織を変更します（UC-AS-ORG-011）。
   *
   * @param organizationId 変更対象の組織ID
   * @param newParentOrganizationId 新しい親組織ID。null の場合はルート組織にします
   */
  void changeParent(SnowflakeId organizationId, @Nullable SnowflakeId newParentOrganizationId);
}
