package undecided.association.relationshipMgmt.party.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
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
import undecided.association.relationshipMgmt.spi.party.org.dto.OrgDto;
import undecided.supporting.snowflake.SnowflakeId;

@ExtendWith(MockitoExtension.class)
@DisplayName("UpdateOrgCommandServiceの単体テスト")
class UpdateOrgCommandServiceTest {

  @Mock private OrgRepository orgRepository;

  private UpdateOrgCommandService service;

  private final SnowflakeId partyId = SnowflakeId.of(2001L);
  private final SnowflakeId parentOrgId = SnowflakeId.of(2002L);

  @BeforeEach
  void setUp() {
    service = new UpdateOrgCommandService(orgRepository);
  }

  private Org existingOrg(OrgStatus status) {
    return Org.create(
        partyId,
        "ORG001",
        LocalDateTime.of(2026, 1, 1, 0, 0),
        OrgName.of("旧組織名"),
        OrgCode.of("ORG001"),
        OrgTypeCode.COMPANY,
        null,
        status);
  }

  private OrgDto updateDto() {
    return new OrgDto(
        OrgName.of("新組織名"), OrgCode.of("ORG002"), OrgTypeCode.STORE, null, OrgStatus.ACTIVE);
  }

  @Test
  @DisplayName("有効なDTOが渡された場合、Orgが更新されて保存され、パーティーコードも同期すること")
  void shouldUpdateAndSaveOrg() {
    when(orgRepository.findById(partyId)).thenReturn(Optional.of(existingOrg(OrgStatus.ACTIVE)));

    service.update(partyId, updateDto());

    ArgumentCaptor<Org> captor = ArgumentCaptor.forClass(Org.class);
    verify(orgRepository).save(captor.capture());
    Org saved = captor.getValue();
    assertThat(saved.getPartyId()).isEqualTo(partyId);
    assertThat(saved.getOrgName()).isEqualTo(OrgName.of("新組織名"));
    assertThat(saved.getOrgCode()).isEqualTo(OrgCode.of("ORG002"));
    assertThat(saved.getCode()).isEqualTo("ORG002");
    assertThat(saved.getOrgTypeCode()).isEqualTo(OrgTypeCode.STORE);
    assertThat(saved.getStatus()).isEqualTo(OrgStatus.ACTIVE);
    assertThat(saved.getParentOrgId()).isNull();
  }

  @Test
  @DisplayName("親組織が存在する場合、親組織IDが設定されること")
  void shouldUpdateParentOrg() {
    when(orgRepository.findById(partyId)).thenReturn(Optional.of(existingOrg(OrgStatus.ACTIVE)));
    Org parent =
        Org.create(
            parentOrgId,
            "PARENT001",
            LocalDateTime.of(2026, 1, 1, 0, 0),
            OrgName.of("親組織"),
            OrgCode.of("PARENT001"),
            OrgTypeCode.COMPANY,
            null,
            OrgStatus.ACTIVE);
    when(orgRepository.findById(parentOrgId)).thenReturn(Optional.of(parent));
    OrgDto dto =
        new OrgDto(
            OrgName.of("新組織名"), OrgCode.of("ORG002"), OrgTypeCode.STORE, parentOrgId, OrgStatus.ACTIVE);

    service.update(partyId, dto);

    ArgumentCaptor<Org> captor = ArgumentCaptor.forClass(Org.class);
    verify(orgRepository).save(captor.capture());
    assertThat(captor.getValue().getParentOrgId()).isEqualTo(parentOrgId);
  }

  @Test
  @DisplayName("DTOがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenDtoIsNull() {
    assertThatThrownBy(() -> service.update(partyId, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("OrgDtoはnullであってはいけません");
  }

  @Test
  @DisplayName("orgNameが空の場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenOrgNameIsEmpty() {
    OrgDto dto =
        new OrgDto(OrgName.empty(), OrgCode.of("ORG002"), OrgTypeCode.STORE, null, OrgStatus.ACTIVE);
    assertThatThrownBy(() -> service.update(partyId, dto))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("orgNameは必須です");
  }

  @Test
  @DisplayName("対象のOrgが存在しない場合、NotFoundBusinessExceptionをスローすること")
  void shouldThrowWhenOrgNotFound() {
    when(orgRepository.findById(partyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.update(partyId, updateDto()))
        .isInstanceOf(NotFoundBusinessException.class);
  }

  @Test
  @DisplayName("無効化された組織は更新できないこと（RL-AS-PARTY-04）")
  void shouldThrowWhenOrgIsInactive() {
    when(orgRepository.findById(partyId)).thenReturn(Optional.of(existingOrg(OrgStatus.INACTIVE)));
    assertThatThrownBy(() -> service.update(partyId, updateDto()))
        .isInstanceOf(IllegalStateException.class);
    verify(orgRepository, never()).save(any());
  }

  @Test
  @DisplayName("親組織が存在しない場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenParentOrgNotFound() {
    when(orgRepository.findById(partyId)).thenReturn(Optional.of(existingOrg(OrgStatus.ACTIVE)));
    when(orgRepository.findById(parentOrgId)).thenReturn(Optional.empty());
    OrgDto dto =
        new OrgDto(
            OrgName.of("新組織名"), OrgCode.of("ORG002"), OrgTypeCode.STORE, parentOrgId, OrgStatus.ACTIVE);
    assertThatThrownBy(() -> service.update(partyId, dto))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("指定された親Orgが存在しません");
  }

  @Test
  @DisplayName("自分自身を親組織に指定した場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenParentIsSelf() {
    when(orgRepository.findById(partyId)).thenReturn(Optional.of(existingOrg(OrgStatus.ACTIVE)));
    OrgDto dto =
        new OrgDto(
            OrgName.of("新組織名"), OrgCode.of("ORG002"), OrgTypeCode.STORE, partyId, OrgStatus.ACTIVE);
    assertThatThrownBy(() -> service.update(partyId, dto))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("自分自身を親組織に指定することはできません");
  }
}
