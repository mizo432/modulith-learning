package undecided.association.relationshipMgmt.partyRole.internal.role;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.supporting.snowflake.SnowflakeId;

/** ロール定義の変更（Command）を担当するサービスクラスです。 */
@RequiredArgsConstructor
@Service
@Transactional
public class RoleCommandImpl implements RoleCommand {

  private final RoleRepository roleRepository;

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
  }
}
