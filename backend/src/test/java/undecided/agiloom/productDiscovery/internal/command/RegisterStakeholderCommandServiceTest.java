package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
import undecided.agiloom.productDiscovery.spi.StakeholderRegistered;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("RegisterStakeholderCommandServiceのテスト")
class RegisterStakeholderCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 8, 17, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private StakeholderRepository stakeholderRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RegisterStakeholderCommandService service;
  private SnowflakeId stakeholderId;

  @BeforeEach
  void setUp() {
    stakeholderId = SnowflakeId.of(849L);
    service =
        new RegisterStakeholderCommandService(
            stakeholderRepository, snowflakeIdGenerator, eventPublisher, FIXED_CLOCK);
  }

  private RegisterStakeholderCommand.RegisterStakeholderCommandBuilder validCommand() {
    return RegisterStakeholderCommand.builder().name("田中太郎").contactMethod("EMAIL");
  }

  private RegisterStakeholderCommand fullCommand() {
    return validCommand()
        .organization("開発部")
        .interest("プロジェクト進捗")
        .impactScope("WHOLE")
        .build();
  }

  private void stubSave() {
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(stakeholderId);
    when(stakeholderRepository.save(any(Stakeholder.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private Stakeholder capturedSaved() {
    ArgumentCaptor<Stakeholder> captor = ArgumentCaptor.forClass(Stakeholder.class);
    verify(stakeholderRepository).save(captor.capture());
    return captor.getValue();
  }

  private void assertRejected(RegisterStakeholderCommand command) {
    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(stakeholderRepository, eventPublisher);
  }

  @Test
  @DisplayName("ステークホルダーを登録したとき、全項目と登録日時が保存されIDが返る")
  void shouldSaveStakeholderWithAllFields() {
    stubSave();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(stakeholderId);
    Stakeholder saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(stakeholderId);
    assertThat(saved.getName()).isEqualTo("田中太郎");
    assertThat(saved.getOrganization()).isEqualTo("開発部");
    assertThat(saved.getInterest()).isEqualTo("プロジェクト進捗");
    assertThat(saved.getImpactScope()).isEqualTo("WHOLE");
    assertThat(saved.getContactMethod()).isEqualTo("EMAIL");
    assertThat(saved.getRegisteredAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("任意項目を省略したとき、nullで保存される")
  void shouldSaveStakeholderWithoutOptionalFields() {
    stubSave();

    service.execute(validCommand().build());

    Stakeholder saved = capturedSaved();
    assertThat(saved.getOrganization()).isNull();
    assertThat(saved.getInterest()).isNull();
    assertThat(saved.getImpactScope()).isNull();
  }

  @Test
  @DisplayName("任意項目が空白のとき、nullとして保存される")
  void shouldSaveBlankOptionalFieldsAsNull() {
    stubSave();

    service.execute(validCommand().organization("  ").interest("").impactScope(" ").build());

    Stakeholder saved = capturedSaved();
    assertThat(saved.getOrganization()).isNull();
    assertThat(saved.getInterest()).isNull();
    assertThat(saved.getImpactScope()).isNull();
  }

  @Test
  @DisplayName("ステークホルダーを登録したとき、StakeholderRegisteredイベントが発行される")
  void shouldPublishStakeholderRegisteredEvent() {
    stubSave();

    service.execute(fullCommand());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            StakeholderRegistered.class,
            event -> {
              assertThat(event.stakeholderId()).isEqualTo(stakeholderId);
              assertThat(event.name()).isEqualTo("田中太郎");
              assertThat(event.organization()).isEqualTo("開発部");
              assertThat(event.interest()).isEqualTo("プロジェクト進捗");
              assertThat(event.impactScope()).isEqualTo("WHOLE");
              assertThat(event.contactMethod()).isEqualTo("EMAIL");
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("名前がnullのとき、IllegalArgumentExceptionとなり保存されない")
  void shouldRejectNullName() {
    assertRejected(validCommand().name(null).build());
  }

  @Test
  @DisplayName("名前が空白のとき、IllegalArgumentExceptionとなり保存されない")
  void shouldRejectBlankName() {
    assertRejected(validCommand().name("  ").build());
  }

  @Test
  @DisplayName("連絡方法がnullのとき、IllegalArgumentExceptionとなり保存されない")
  void shouldRejectNullContactMethod() {
    assertRejected(validCommand().contactMethod(null).build());
  }

  @Test
  @DisplayName("連絡方法が空白のとき、IllegalArgumentExceptionとなり保存されない")
  void shouldRejectBlankContactMethod() {
    assertRejected(validCommand().contactMethod(" ").build());
  }

  @Test
  @DisplayName("名前が100文字のとき登録でき、101文字のとき拒否される")
  void shouldCheckNameMaxLength() {
    stubSave();
    service.execute(validCommand().name("あ".repeat(Stakeholder.NAME_MAX_LENGTH)).build());
    assertThat(capturedSaved().getName()).hasSize(100);

    assertThatThrownBy(() -> service.execute(validCommand().name("あ".repeat(101)).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("組織が100文字のとき登録でき、101文字のとき拒否される")
  void shouldCheckOrganizationMaxLength() {
    stubSave();
    service.execute(
        validCommand().organization("あ".repeat(Stakeholder.ORGANIZATION_MAX_LENGTH)).build());
    assertThat(capturedSaved().getOrganization()).hasSize(100);

    assertThatThrownBy(
            () -> service.execute(validCommand().organization("あ".repeat(101)).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("関心事が200文字のとき登録でき、201文字のとき拒否される")
  void shouldCheckInterestMaxLength() {
    stubSave();
    service.execute(validCommand().interest("あ".repeat(Stakeholder.INTEREST_MAX_LENGTH)).build());
    assertThat(capturedSaved().getInterest()).hasSize(200);

    assertThatThrownBy(() -> service.execute(validCommand().interest("あ".repeat(201)).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("連絡方法・影響範囲が50文字のとき登録でき、51文字のとき拒否される")
  void shouldCheckCategoryCodeMaxLength() {
    stubSave();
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
    assertRejected(validCommand().contactMethod("EMAIL1").build());
  }

  @Test
  @DisplayName("影響範囲が英大文字とアンダースコア以外を含むとき、拒否される")
  void shouldRejectImpactScopeWithInvalidFormat() {
    assertRejected(validCommand().impactScope("全体").build());
    assertRejected(validCommand().impactScope("WHOLE SCOPE").build());
  }

  @Test
  @DisplayName("アンダースコアを含むコードは登録できる")
  void shouldAcceptCodeWithUnderscore() {
    stubSave();

    service.execute(validCommand().contactMethod("ONLINE_MEETING").impactScope("PART_OF").build());

    Stakeholder saved = capturedSaved();
    assertThat(saved.getContactMethod()).isEqualTo("ONLINE_MEETING");
    assertThat(saved.getImpactScope()).isEqualTo("PART_OF");
  }
}
