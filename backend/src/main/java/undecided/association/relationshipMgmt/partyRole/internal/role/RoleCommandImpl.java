package undecided.association.relationshipMgmt.partyRole.internal.role;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.association.relationshipMgmt.partyRole.spi.role.RoleChangeHistory;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** ロール定義の変更（Command）を担当するサービスクラスです。 */
@RequiredArgsConstructor
@Service
@Transactional
public class RoleCommandImpl implements RoleCommand {

  private final RoleRepository roleRepository;

  private final RoleChangeHistoryRepository historyRepository;

  private final SnowflakeIdGenerator snowflakeIdGenerator;

  private final Clock clock;

  @Override
  public void insert(Role role) {
    // RL-AS-PARTY-ROLE-02: 必須項目入力チェック
    if (role.getRoleCode() == null || role.getRoleCode().isEmpty()) {
      throw new IllegalArgumentException("roleCode is required");
    }
    if (role.getRoleName() == null || role.getRoleName().isEmpty()) {
      throw new IllegalArgumentException("roleName is required");
    }
    if (role.getRoleTypeCode() == null || role.getRoleTypeCode().isEmpty()) {
      throw new IllegalArgumentException("roleTypeCode is required");
    }
    if (role.getValidFrom() == null) {
      throw new IllegalArgumentException("validFrom is required");
    }
    // RL-AS-PARTY-ROLE-03: 有効期間の整合性
    if (role.getValidTo() != null && role.getValidTo().isBefore(role.getValidFrom())) {
      throw new IllegalArgumentException("validTo must not be before validFrom");
    }
    // RL-AS-PARTY-ROLE-01: ロール定義ID一意性（ロールコードの一意性もあわせて確認する）
    if (roleRepository.existsById(role.getRoleId())) {
      throw new IllegalStateException("Role id already exists: " + role.getRoleId());
    }
    if (roleRepository.existsByRoleCode(role.getRoleCode())) {
      throw new IllegalStateException("Role code already exists: " + role.getRoleCode());
    }
    roleRepository.save(role);
    recordHistory(role, RoleChangeHistory.CHANGE_TYPE_CREATE, "ロール定義を登録しました");
  }

  @Override
  public void update(SnowflakeId roleId, Role role) {
    Role current =
        roleRepository
            .findById(roleId)
            .orElseThrow(() -> new EntityNotFoundException("Role not found: " + roleId));
    // RL-AS-PARTY-ROLE-02: 必須項目入力チェック（更新でも登録と同じ項目を必須とする）
    if (role.getRoleCode() == null || role.getRoleCode().isEmpty()) {
      throw new IllegalArgumentException("roleCode is required");
    }
    if (role.getRoleName() == null || role.getRoleName().isEmpty()) {
      throw new IllegalArgumentException("roleName is required");
    }
    if (role.getRoleTypeCode() == null || role.getRoleTypeCode().isEmpty()) {
      throw new IllegalArgumentException("roleTypeCode is required");
    }
    if (role.getValidFrom() == null) {
      throw new IllegalArgumentException("validFrom is required");
    }
    // RL-AS-PARTY-ROLE-03: 有効期間の整合性
    if (role.getValidTo() != null && role.getValidTo().isBefore(role.getValidFrom())) {
      throw new IllegalArgumentException("validTo must not be before validFrom");
    }
    // RL-AS-PARTY-ROLE-01: ロールコードの一意性（コードを変更する場合のみ確認する）
    if (!role.getRoleCode().equals(current.getRoleCode())
        && roleRepository.existsByRoleCode(role.getRoleCode())) {
      throw new IllegalStateException("Role code already exists: " + role.getRoleCode());
    }
    current.update(
        role.getRoleCode(),
        role.getRoleName(),
        role.getRoleTypeCode(),
        role.getDescription(),
        role.getValidFrom(),
        role.getValidTo());
    roleRepository.save(current);
    recordHistory(current, RoleChangeHistory.CHANGE_TYPE_UPDATE, "ロール定義を更新しました");
  }

  /**
   * ロール変更履歴を1件記録します（UC-AS-PARTY-ROLE-008）。
   *
   * @param role 変更後のロール
   * @param changeType 変更タイプ
   * @param summary 変更内容の概要
   */
  private void recordHistory(Role role, String changeType, String summary) {
    historyRepository.save(
        new RoleChangeHistory(
            snowflakeIdGenerator.nextIdValue(),
            role.getRoleId(),
            role.getRoleName(),
            changeType,
            LocalDateTime.now(clock),
            null,
            summary));
  }
}
