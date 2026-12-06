package undecided.association.relationshipMgmt.orgRole.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link Organization} エンティティの単体テストです。UC-AS-ORG-002 の update の振る舞いを検証します。 */
@Tag("small")
@DisplayName("Organizationエンティティの単体テスト")
class OrganizationTest {

  private static final LocalDateTime VALID_FROM = LocalDateTime.of(2026, 1, 1, 0, 0);

  private Organization organization(
      String name, String status, LocalDateTime validFrom, LocalDateTime validTo) {
    Organization organization =
        new Organization(
            SnowflakeId.of(1L),
            SnowflakeId.of(2L),
            "ORG001",
            name,
            "DEPARTMENT",
            null,
            status,
            validFrom);
    setValidTo(organization, validTo);
    return organization;
  }

  private void setValidTo(Organization organization, LocalDateTime validTo) {
    try {
      Field field = Organization.class.getDeclaredField("validTo");
      field.setAccessible(true);
      field.set(organization, validTo);
    } catch (NoSuchFieldException | IllegalAccessException e) {
      throw new IllegalStateException(e);
    }
  }

  @Nested
  @DisplayName("updateメソッドのテスト")
  class UpdateMethodTest {

    @Test
    @DisplayName("更新可能な項目がコピーされ、識別項目は変わらないこと")
    void shouldCopyUpdatableFieldsAndKeepIdentity() {
      Organization current = organization("旧名称", "ACTIVE", VALID_FROM, null);
      Organization source =
          new Organization(
              SnowflakeId.of(999L),
              SnowflakeId.of(888L),
              "OTHER",
              "新名称",
              "COMPANY",
              SnowflakeId.of(3L),
              "INACTIVE",
              LocalDateTime.of(2026, 2, 1, 0, 0));
      setValidTo(source, LocalDateTime.of(2027, 1, 31, 0, 0));

      Organization updated = current.update(source);

      assertThat(updated.getName()).isEqualTo("新名称");
      assertThat(updated.getOrganizationTypeCode()).isEqualTo("COMPANY");
      assertThat(updated.getParentOrganizationId()).isEqualTo(SnowflakeId.of(3L));
      assertThat(updated.getStatus()).isEqualTo("INACTIVE");
      assertThat(updated.getValidFrom()).isEqualTo(LocalDateTime.of(2026, 2, 1, 0, 0));
      assertThat(updated.getValidTo()).isEqualTo(LocalDateTime.of(2027, 1, 31, 0, 0));
      assertThat(updated.getOrganizationId()).isEqualTo(SnowflakeId.of(1L));
      assertThat(updated.getPartyId()).isEqualTo(SnowflakeId.of(2L));
      assertThat(updated.getOrganizationCode()).isEqualTo("ORG001");
    }

    @Test
    @DisplayName("validToがnullの場合は有効期間の検証をしないこと")
    void shouldAcceptNullValidTo() {
      Organization current = organization("名称", "ACTIVE", VALID_FROM, null);
      Organization source = organization("名称2", "ACTIVE", VALID_FROM, null);

      Organization updated = current.update(source);

      assertThat(updated.getValidTo()).isNull();
      assertThat(updated.getName()).isEqualTo("名称2");
    }

    @Test
    @DisplayName("有効開始日と有効終了日が同じ場合は更新できること")
    void shouldAcceptEqualValidFromAndValidTo() {
      Organization current = organization("名称", "ACTIVE", VALID_FROM, null);
      Organization source = organization("名称2", "ACTIVE", VALID_FROM, VALID_FROM);

      Organization updated = current.update(source);

      assertThat(updated.getValidTo()).isEqualTo(VALID_FROM);
    }

    @Test
    @DisplayName("有効開始日が有効終了日より後の場合は例外になること（RL-AS-ORG-05）")
    void shouldRejectValidFromAfterValidTo() {
      Organization current = organization("名称", "ACTIVE", VALID_FROM, null);
      Organization source =
          organization(
              "名称2", "ACTIVE", LocalDateTime.of(2026, 3, 1, 0, 0), LocalDateTime.of(2026, 2, 1, 0, 0));

      assertThatThrownBy(() -> current.update(source))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("deactivateメソッドのテスト")
  class DeactivateMethodTest {

    @Test
    @DisplayName("状態がINACTIVEになり、他の項目は変わらないこと")
    void shouldSetStatusToInactive() {
      Organization current = organization("名称", "ACTIVE", VALID_FROM, null);

      Organization deactivated = current.deactivate();

      assertThat(deactivated.getStatus()).isEqualTo("INACTIVE");
      assertThat(deactivated.getName()).isEqualTo("名称");
      assertThat(deactivated.getOrganizationId()).isEqualTo(SnowflakeId.of(1L));
      assertThat(deactivated.getValidFrom()).isEqualTo(VALID_FROM);
      assertThat(deactivated.getValidTo()).isNull();
    }
  }

  @Nested
  @DisplayName("isActiveメソッドのテスト")
  class IsActiveMethodTest {

    @Test
    @DisplayName("状態がACTIVEの組織は有効であること")
    void shouldBeActiveWhenStatusIsActive() {
      assertThat(organization("組織", "ACTIVE", VALID_FROM, null).isActive()).isTrue();
    }

    @Test
    @DisplayName("廃止（無効化）した組織は有効でないこと")
    void shouldNotBeActiveAfterDeactivate() {
      Organization organization = organization("組織", "ACTIVE", VALID_FROM, null);

      organization.deactivate();

      assertThat(organization.isActive()).isFalse();
    }
  }
}
