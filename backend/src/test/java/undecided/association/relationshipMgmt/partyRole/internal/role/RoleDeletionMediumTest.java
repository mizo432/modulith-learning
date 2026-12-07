package undecided.association.relationshipMgmt.partyRole.internal.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import undecided.TestcontainersConfiguration;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.association.relationshipMgmt.partyRole.spi.role.RoleAssignmentForEmp;
import undecided.supporting.snowflake.SnowflakeId;

/** Role の削除の Medium テスト（#1179）。割り当てが無い Role は削除でき、割り当てが残る Role は外部キー制約で削除できないことを確認する。 */
@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("Role の削除（Medium）")
class RoleDeletionMediumTest {

  @Autowired private RoleRepository roleRepository;

  @Autowired private PlatformTransactionManager transactionManager;

  @PersistenceContext private EntityManager entityManager;

  private Role role(long roleId, String roleCode) {
    return Role.create(
        SnowflakeId.of(roleId),
        roleCode,
        "削除テストロール",
        "EMPLOYEE",
        null,
        LocalDateTime.of(2026, 1, 1, 0, 0),
        null);
  }

  @Test
  @DisplayName("割り当てが無いロール定義を削除できる")
  void shouldDeleteRoleWithoutAssignments() {
    roleRepository.save(role(900601L, "ROLE1179A"));

    roleRepository.deleteById(SnowflakeId.of(900601L));

    assertThat(roleRepository.findById(SnowflakeId.of(900601L))).isEmpty();
  }

  @Test
  @DisplayName("deleteAll でロール定義を一括削除できる")
  void shouldDeleteAllRoles() {
    roleRepository.save(role(900602L, "ROLE1179B"));
    roleRepository.save(role(900603L, "ROLE1179C"));

    roleRepository.deleteAll();

    assertThat(roleRepository.count()).isZero();
  }

  @Test
  @DisplayName("割り当てが残っているロール定義は削除できない")
  void shouldFailToDeleteRoleWithAssignments() {
    roleRepository.save(role(900604L, "ROLE1179D"));
    SnowflakeId assignmentId = SnowflakeId.of(900605L);
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(
            status ->
                entityManager.persist(
                    RoleAssignmentForEmp.create(
                        assignmentId,
                        entityManager.find(Role.class, SnowflakeId.of(900604L)),
                        SnowflakeId.of(900606L))));

    assertThatThrownBy(() -> roleRepository.deleteById(SnowflakeId.of(900604L)))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThat(roleRepository.findById(SnowflakeId.of(900604L))).isPresent();

    new TransactionTemplate(transactionManager)
        .executeWithoutResult(
            status -> {
              RoleAssignmentForEmp assignment =
                  entityManager.find(RoleAssignmentForEmp.class, assignmentId);
              entityManager.remove(assignment);
            });
    roleRepository.deleteById(SnowflakeId.of(900604L));
    assertThat(roleRepository.findById(SnowflakeId.of(900604L))).isEmpty();
  }
}
