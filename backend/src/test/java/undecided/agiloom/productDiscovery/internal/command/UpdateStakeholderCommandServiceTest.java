package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.productDiscovery.internal.StakeholderRepository;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.agiloom.productDiscovery.spi.StakeholderUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UpdateStakeholderCommandServiceのテスト")
class UpdateStakeholderCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime REGISTERED_AT = LocalDateTime.of(2026, 12, 1, 10, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 9, 17, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private StakeholderRepository stakeholderRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateStakeholderCommandService service;
  private SnowflakeId stakeholderId;

  @BeforeEach
  void setUp() {
    stakeholderId = SnowflakeId.of(850L);
    service = new UpdateStakeholderCommandService(stakeholderRepository, eventPublisher, FIXED_CLOCK);
  }

  private Stakeholder existing() {
    return Stakeholder.builder()
        .id(stakeholderId)
        .name("田中太郎")
        .organization("開発部")
        .interest("プロジェクト進捗")
        .impactScope("WHOLE")
        .contactMethod("EMAIL")
        .registeredAt(REGISTERED_AT)
        .updatedAt(REGISTERED_AT)
        .build();
  }

  private UpdateStakeholderCommand.UpdateStakeholderCommandBuilder validCommand() {
    return UpdateStakeholderCommand.builder()
        .stakeholderId(stakeholderId)
        .name("田中次郎")
        .contactMethod("CHAT");
  }

  private UpdateStakeholderCommand fullCommand() {
    return validCommand().organization("営業部").interest("納期").impactScope("PART_OF").build();
  }

  private void stubFindAndSave() {
    when(stakeholderRepository.findById(stakeholderId)).thenReturn(Optional.of(existing()));
    when(stakeholderRepository.save(any(Stakeholder.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private Stakeholder capturedSaved() {
    ArgumentCaptor<Stakeholder> captor = ArgumentCaptor.forClass(Stakeholder.class);
    verify(stakeholderRepository).save(captor.capture());
    return captor.getValue();
  }

  private void assertRejected(UpdateStakeholderCommand command) {
    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(stakeholderRepository, eventPublisher);
  }

  @Test
  @DisplayName("ステークホルダーを更新したとき、全項目と更新日時が保存されIDが返る")
  void shouldUpdateAllFields() {
    stubFindAndSave();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(stakeholderId);
    Stakeholder saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(stakeholderId);
    assertThat(saved.getName()).isEqualTo("田中次郎");
    assertThat(saved.getOrganization()).isEqualTo("営業部");
    assertThat(saved.getInterest()).isEqualTo("納期");
    assertThat(saved.getImpactScope()).isEqualTo("PART_OF");
    assertThat(saved.getContactMethod()).isEqualTo("CHAT");
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("ステークホルダーを更新しても、登録日時は変わらない")
  void shouldKeepRegisteredAt() {
    stubFindAndSave();

    service.execute(fullCommand());

    assertThat(capturedSaved().getRegisteredAt()).isEqualTo(REGISTERED_AT);
  }

  @Test
  @DisplayName("任意項目を省略または空白で更新したとき、nullで保存される")
  void shouldClearOptionalFieldsWhenOmittedOrBlank() {
    stubFindAndSave();

    service.execute(validCommand().organization("  ").interest("").build());

    Stakeholder saved = capturedSaved();
    assertThat(saved.getOrganization()).isNull();
    assertThat(saved.getInterest()).isNull();
    assertThat(saved.getImpactScope()).isNull();
  }

  @Test
  @DisplayName("ステークホルダーを更新したとき、StakeholderUpdatedイベントが発行される")
  void shouldPublishStakeholderUpdatedEvent() {
    stubFindAndSave();

    service.execute(fullCommand());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            StakeholderUpdated.class,
            event -> {
              assertThat(event.stakeholderId()).isEqualTo(stakeholderId);
              assertThat(event.name()).isEqualTo("田中次郎");
              assertThat(event.organization()).isEqualTo("営業部");
              assertThat(event.interest()).isEqualTo("納期");
              assertThat(event.impactScope()).isEqualTo("PART_OF");
              assertThat(event.contactMethod()).isEqualTo("CHAT");
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("存在しないステークホルダーを更新したとき、EntityNotFoundExceptionとなりイベントは発行されない")
  void shouldThrowWhenStakeholderNotFound() {
    when(stakeholderRepository.findById(stakeholderId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(fullCommand()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("名前がnullのとき、IllegalArgumentExceptionとなり更新されない")
  void shouldRejectNullName() {
    assertRejected(validCommand().name(null).build());
  }

  @Test
  @DisplayName("名前が空白のとき、IllegalArgumentExceptionとなり更新されない")
  void shouldRejectBlankName() {
    assertRejected(validCommand().name("  ").build());
  }

  @Test
  @DisplayName("連絡方法がnullのとき、IllegalArgumentExceptionとなり更新されない")
  void shouldRejectNullContactMethod() {
    assertRejected(validCommand().contactMethod(null).build());
  }

  @Test
  @DisplayName("連絡方法が空白のとき、IllegalArgumentExceptionとなり更新されない")
  void shouldRejectBlankContactMethod() {
    assertRejected(validCommand().contactMethod(" ").build());
  }

  @Test
  @DisplayName("名前が100文字のとき更新でき、101文字のとき拒否される")
  void shouldCheckNameMaxLength() {
    stubFindAndSave();
    service.execute(validCommand().name("あ".repeat(Stakeholder.NAME_MAX_LENGTH)).build());
    assertThat(capturedSaved().getName()).hasSize(100);

    assertThatThrownBy(() -> service.execute(validCommand().name("あ".repeat(101)).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("組織が100文字のとき更新でき、101文字のとき拒否される")
  void shouldCheckOrganizationMaxLength() {
    stubFindAndSave();
    service.execute(
        validCommand().organization("あ".repeat(Stakeholder.ORGANIZATION_MAX_LENGTH)).build());
    assertThat(capturedSaved().getOrganization()).hasSize(100);

    assertThatThrownBy(
            () -> service.execute(validCommand().organization("あ".repeat(101)).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("関心事が200文字のとき更新でき、201文字のとき拒否される")
  void shouldCheckInterestMaxLength() {
    stubFindAndSave();
    service.execute(validCommand().interest("あ".repeat(Stakeholder.INTEREST_MAX_LENGTH)).build());
    assertThat(capturedSaved().getInterest()).hasSize(200);

    assertThatThrownBy(() -> service.execute(validCommand().interest("あ".repeat(201)).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("連絡方法・影響範囲が50文字のとき更新でき、51文字のとき拒否される")
  void shouldCheckCategoryCodeMaxLength() {
    stubFindAndSave();
    String code50 = "A".repeat(Stakeholder.CATEGORY_CODE_MAX_LENGTH);
    service.execute(validCommand().contactMethod(code50).impactScope(code50).build());
    Stakeholder saved = capturedSaved();
    assertThat(saved.getContactMethod()).hasSize(50);
    assertThat(saved.getImpactScope()).hasSize(50);

    assertThatThrownBy(
            () -> service.execute(validCommand().contactMethod("A".repeat(51)).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().impactScope("A".repeat(51)).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("連絡方法が英大文字とアンダースコア以外を含むとき、拒否される")
  void shouldRejectContactMethodWithInvalidFormat() {
    assertRejected(validCommand().contactMethod("メール").build());
    assertRejected(validCommand().contactMethod("email").build());
  }

  @Test
  @DisplayName("影響範囲が英大文字とアンダースコア以外を含むとき、拒否される")
  void shouldRejectImpactScopeWithInvalidFormat() {
    assertRejected(validCommand().impactScope("全体").build());
  }
}
