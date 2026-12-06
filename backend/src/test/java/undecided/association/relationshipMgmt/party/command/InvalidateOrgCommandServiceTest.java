package undecided.association.relationshipMgmt.party.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.association.relationshipMgmt.party.repository.OrgRepository;
import undecided.association.relationshipMgmt.spi.party.org.Org;
import undecided.association.relationshipMgmt.spi.party.org.OrgCode;
import undecided.association.relationshipMgmt.spi.party.org.OrgName;
import undecided.association.relationshipMgmt.spi.party.org.OrgStatus;
import undecided.association.relationshipMgmt.spi.party.org.OrgTypeCode;
import undecided.supporting.snowflake.SnowflakeId;

@ExtendWith(MockitoExtension.class)
@DisplayName("InvalidateOrgCommandServiceの単体テスト")
class InvalidateOrgCommandServiceTest {

  @Mock private OrgRepository orgRepository;

  private InvalidateOrgCommandService service;

  private final SnowflakeId partyId = SnowflakeId.of(2001L);

  @BeforeEach
  void setUp() {
    service = new InvalidateOrgCommandService(orgRepository);
  }

  private Org existingOrg(OrgStatus status) {
    return Org.create(
        partyId,
        "ORG001",
        LocalDateTime.of(2026, 1, 1, 0, 0),
        OrgName.of("テスト組織"),
        OrgCode.of("ORG001"),
        OrgTypeCode.COMPANY,
        null,
        status);
  }

  @Test
  @DisplayName("有効な組織を無効化すると、状態がINACTIVEになって保存されること")
  void shouldInvalidateOrg() {
    when(orgRepository.findById(partyId)).thenReturn(Optional.of(existingOrg(OrgStatus.ACTIVE)));

    service.invalidate(partyId);

    ArgumentCaptor<Org> captor = ArgumentCaptor.forClass(Org.class);
    verify(orgRepository).save(captor.capture());
    assertThat(captor.getValue().getStatus()).isEqualTo(OrgStatus.INACTIVE);
  }

  @Test
  @DisplayName("partyIdがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenPartyIdIsNull() {
    assertThatThrownBy(() -> service.invalidate(null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("partyIdは必須です");
  }

  @Test
  @DisplayName("対象のOrgが存在しない場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenOrgNotFound() {
    when(orgRepository.findById(partyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.invalidate(partyId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("指定されたOrgが存在しません");
  }

  @Test
  @DisplayName("既に無効化されている場合、IllegalStateExceptionをスローすること")
  void shouldThrowWhenOrgAlreadyInactive() {
    when(orgRepository.findById(partyId)).thenReturn(Optional.of(existingOrg(OrgStatus.INACTIVE)));
    assertThatThrownBy(() -> service.invalidate(partyId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("既に無効化されています");
  }
}
