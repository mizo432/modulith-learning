package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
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
import undecided.agiloom.productDiscovery.internal.PersonaRepository;
import undecided.agiloom.productDiscovery.spi.Persona;
import undecided.agiloom.productDiscovery.spi.PersonaCreated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("CreatePersonaCommandServiceのテスト")
class CreatePersonaCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 2, 12, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private PersonaRepository personaRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CreatePersonaCommandService service;
  private SnowflakeId personaId;

  @BeforeEach
  void setUp() {
    personaId = SnowflakeId.of(900L);
    service =
        new CreatePersonaCommandService(
            personaRepository, snowflakeIdGenerator, eventPublisher, FIXED_CLOCK);
  }

  private CreatePersonaCommand fullCommand() {
    return CreatePersonaCommand.builder()
        .name("開発リーダー像")
        .userProfile("開発チームのリーダー。品質と納期の両立に悩む")
        .needs("要求の全体像を把握したい")
        .usageContext("週次でプロダクトの状況を確認する")
        .assumptions("開発経験が豊富である")
        .rationale("インタビュー結果に基づく")
        .build();
  }

  private void stubSave() {
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(personaId);
    when(personaRepository.save(any(Persona.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  @DisplayName("ペルソナを作成したとき、全項目が保存されIDが返る")
  void shouldSavePersonaWithAllFields() {
    stubSave();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(personaId);
    ArgumentCaptor<Persona> captor = ArgumentCaptor.forClass(Persona.class);
    verify(personaRepository).save(captor.capture());
    Persona saved = captor.getValue();
    assertThat(saved.getId()).isEqualTo(personaId);
    assertThat(saved.getName()).isEqualTo("開発リーダー像");
    assertThat(saved.getUserProfile()).isEqualTo("開発チームのリーダー。品質と納期の両立に悩む");
    assertThat(saved.getNeeds()).isEqualTo("要求の全体像を把握したい");
    assertThat(saved.getUsageContext()).isEqualTo("週次でプロダクトの状況を確認する");
    assertThat(saved.getAssumptions()).isEqualTo("開発経験が豊富である");
    assertThat(saved.getRationale()).isEqualTo("インタビュー結果に基づく");
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("ペルソナを作成したとき、PersonaCreatedイベントが発行される")
  void shouldPublishPersonaCreatedEvent() {
    stubSave();

    service.execute(fullCommand());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            PersonaCreated.class,
            event -> {
              assertThat(event.personaId()).isEqualTo(personaId);
              assertThat(event.name()).isEqualTo("開発リーダー像");
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("任意項目が未入力でもペルソナを作成できる")
  void shouldCreatePersonaWithoutOptionalFields() {
    stubSave();
    CreatePersonaCommand command =
        CreatePersonaCommand.builder().name("最小ペルソナ").userProfile("像のみ").build();

    SnowflakeId result = service.execute(command);

    assertThat(result).isEqualTo(personaId);
    ArgumentCaptor<Persona> captor = ArgumentCaptor.forClass(Persona.class);
    verify(personaRepository).save(captor.capture());
    assertThat(captor.getValue().getNeeds()).isNull();
    assertThat(captor.getValue().getUsageContext()).isNull();
    assertThat(captor.getValue().getAssumptions()).isNull();
    assertThat(captor.getValue().getRationale()).isNull();
  }

  @Test
  @DisplayName("名前が空のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenNameIsEmpty() {
    CreatePersonaCommand command =
        CreatePersonaCommand.builder().name("").userProfile("像").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("名前が255文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenNameTooLong() {
    CreatePersonaCommand command =
        CreatePersonaCommand.builder().name("あ".repeat(256)).userProfile("像").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("ユーザー像が空のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenUserProfileIsEmpty() {
    CreatePersonaCommand command =
        CreatePersonaCommand.builder().name("名前").userProfile("").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("ユーザー像が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenUserProfileTooLong() {
    CreatePersonaCommand command =
        CreatePersonaCommand.builder().name("名前").userProfile("あ".repeat(1001)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("ニーズが2000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenNeedsTooLong() {
    CreatePersonaCommand command =
        CreatePersonaCommand.builder()
            .name("名前")
            .userProfile("像")
            .needs("あ".repeat(2001))
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("利用状況が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenUsageContextTooLong() {
    CreatePersonaCommand command =
        CreatePersonaCommand.builder()
            .name("名前")
            .userProfile("像")
            .usageContext("あ".repeat(1001))
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("前提が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenAssumptionsTooLong() {
    CreatePersonaCommand command =
        CreatePersonaCommand.builder()
            .name("名前")
            .userProfile("像")
            .assumptions("あ".repeat(1001))
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("根拠が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenRationaleTooLong() {
    CreatePersonaCommand command =
        CreatePersonaCommand.builder()
            .name("名前")
            .userProfile("像")
            .rationale("あ".repeat(1001))
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
