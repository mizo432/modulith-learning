package undecided.association.relationshipMgmt.party.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("InvalidateOrgCommandServiceの統合テスト")
class InvalidateOrgCommandServiceMediumTest {

  @Autowired private InvalidateOrgCommandService service;

  @Autowired private OrgRepository repository;

  private final SnowflakeId partyId = SnowflakeId.of(900201L);

  @BeforeEach
  void setUp() {
    repository.deleteAll();
    repository.save(
        Org.create(
            partyId,
            "ORG804",
            LocalDateTime.of(2026, 1, 1, 0, 0),
            OrgName.of("テスト組織"),
            OrgCode.of("ORG804"),
            OrgTypeCode.COMPANY,
            null,
            OrgStatus.ACTIVE));
  }

  @Test
  @DisplayName("登録済みのOrgを無効化すると、データベースに反映されること")
  void shouldInvalidateOrgInDatabase() {
    service.invalidate(partyId);

    Org reloaded = repository.findById(partyId).orElseThrow();
    assertThat(reloaded.getStatus()).isEqualTo(OrgStatus.INACTIVE);
  }

  @Test
  @DisplayName("対象のOrgが存在しない場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenOrgNotFound() {
    SnowflakeId unknownId = SnowflakeId.of(999999L);
    assertThatThrownBy(() -> service.invalidate(unknownId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("指定されたOrgが存在しません");
  }
}
