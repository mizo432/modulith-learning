package undecided.association.relationshipMgmt.party.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import undecided.TestcontainersConfiguration;
import undecided.association.relationshipMgmt.party.repository.OrgRepository;
import undecided.association.relationshipMgmt.spi.party.org.Org;
import undecided.association.relationshipMgmt.spi.party.org.OrgCode;
import undecided.association.relationshipMgmt.spi.party.org.OrgName;
import undecided.association.relationshipMgmt.spi.party.org.OrgStatus;
import undecided.association.relationshipMgmt.spi.party.org.OrgTypeCode;
import undecided.association.relationshipMgmt.spi.party.org.dto.OrgDto;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("UpdateOrgCommandServiceの統合テスト")
class UpdateOrgCommandServiceMediumTest {

  @Autowired private UpdateOrgCommandService service;

  @Autowired private OrgRepository repository;

  private final SnowflakeId partyId = SnowflakeId.of(900101L);
  private final SnowflakeId inactiveOrgId = SnowflakeId.of(900102L);

  @BeforeEach
  void setUp() {
    repository.deleteAll();
    repository.save(
        Org.create(
            partyId,
            "ORG001",
            LocalDateTime.of(2026, 1, 1, 0, 0),
            OrgName.of("旧組織名"),
            OrgCode.of("ORG001"),
            OrgTypeCode.COMPANY,
            null,
            OrgStatus.ACTIVE));
    repository.save(
        Org.create(
            inactiveOrgId,
            "ORG_INACTIVE",
            LocalDateTime.of(2026, 1, 1, 0, 0),
            OrgName.of("無効な組織"),
            OrgCode.of("ORG_INACTIVE"),
            OrgTypeCode.COMPANY,
            null,
            OrgStatus.INACTIVE));
  }

  private OrgDto updateDto() {
    return new OrgDto(
        OrgName.of("新組織名"), OrgCode.of("ORG002"), OrgTypeCode.STORE, null, OrgStatus.ACTIVE);
  }

  @Test
  @DisplayName("登録済みのOrgを更新すると、データベースに反映され、パーティーコードも同期すること")
  void shouldUpdateOrgInDatabase() {
    service.update(partyId, updateDto());

    Org updated = repository.findById(partyId).orElseThrow();
    assertThat(updated.getOrgName()).isEqualTo(OrgName.of("新組織名"));
    assertThat(updated.getOrgCode()).isEqualTo(OrgCode.of("ORG002"));
    assertThat(updated.getCode()).isEqualTo("ORG002");
    assertThat(updated.getOrgTypeCode()).isEqualTo(OrgTypeCode.STORE);
    assertThat(updated.getStatus()).isEqualTo(OrgStatus.ACTIVE);
  }

  @Test
  @DisplayName("無効化された組織は更新できず、データも変更されないこと（RL-AS-PARTY-04）")
  void shouldThrowWhenOrgIsInactive() {
    assertThatThrownBy(() -> service.update(inactiveOrgId, updateDto()))
        .isInstanceOf(IllegalStateException.class);
    Org unchanged = repository.findById(inactiveOrgId).orElseThrow();
    assertThat(unchanged.getOrgName()).isEqualTo(OrgName.of("無効な組織"));
  }

  @Test
  @DisplayName("対象のOrgが存在しない場合、NotFoundBusinessExceptionをスローすること")
  void shouldThrowWhenOrgNotFound() {
    assertThatThrownBy(() -> service.update(SnowflakeId.of(999999999L), updateDto()))
        .isInstanceOf(NotFoundBusinessException.class);
  }
}
