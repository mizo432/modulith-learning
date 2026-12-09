package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.command.RegisterStakeholderCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterStakeholderCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateStakeholderCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateStakeholderCommandService;
import undecided.agiloom.productDiscovery.internal.query.StakeholderQueryService;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.agiloom.productDiscovery.spi.StakeholderRegistered;
import undecided.agiloom.productDiscovery.spi.StakeholderUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, StakeholderMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("ステークホルダー登録・更新の統合テスト")
class StakeholderMediumTest {

  static final List<StakeholderRegistered> RECORDED_EVENTS = new CopyOnWriteArrayList<>();
  static final List<StakeholderUpdated> RECORDED_UPDATED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    StakeholderRegisteredRecorder stakeholderRegisteredRecorder() {
      return new StakeholderRegisteredRecorder();
    }
  }

  static class StakeholderRegisteredRecorder {
    @EventListener
    void on(StakeholderRegistered event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(StakeholderUpdated event) {
      RECORDED_UPDATED_EVENTS.add(event);
    }
  }

  @Autowired private RegisterStakeholderCommandService registerStakeholderCommandService;
  @Autowired private UpdateStakeholderCommandService updateStakeholderCommandService;
  @Autowired private StakeholderQueryService stakeholderQueryService;
  @Autowired private StakeholderRepository stakeholderRepository;

  @BeforeEach
  void setUp() {
    stakeholderRepository.deleteAll();
    RECORDED_EVENTS.clear();
    RECORDED_UPDATED_EVENTS.clear();
  }

  private RegisterStakeholderCommand command() {
    return RegisterStakeholderCommand.builder()
        .name("佐藤花子")
        .organization("営業部")
        .interest("納期")
        .impactScope("PART")
        .contactMethod("CHAT")
        .build();
  }

  @Test
  @DisplayName("ステークホルダーを登録したとき、DBに保存され参照できる")
  void shouldPersistAndFindStakeholder() {
    SnowflakeId id = registerStakeholderCommandService.execute(command());

    Stakeholder found = stakeholderQueryService.findById(id).orElseThrow();
    assertThat(found.getName()).isEqualTo("佐藤花子");
    assertThat(found.getOrganization()).isEqualTo("営業部");
    assertThat(found.getInterest()).isEqualTo("納期");
    assertThat(found.getImpactScope()).isEqualTo("PART");
    assertThat(found.getContactMethod()).isEqualTo("CHAT");
    assertThat(found.getRegisteredAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("任意項目を省略して登録できる")
  void shouldPersistStakeholderWithoutOptionalFields() {
    SnowflakeId id =
        registerStakeholderCommandService.execute(
            RegisterStakeholderCommand.builder().name("鈴木一郎").contactMethod("MEETING").build());

    Stakeholder found = stakeholderQueryService.findById(id).orElseThrow();
    assertThat(found.getOrganization()).isNull();
    assertThat(found.getInterest()).isNull();
    assertThat(found.getImpactScope()).isNull();
  }

  @Test
  @DisplayName("ステークホルダーを登録したとき、StakeholderRegisteredイベントが発行される")
  void shouldPublishStakeholderRegisteredEvent() {
    SnowflakeId id = registerStakeholderCommandService.execute(command());

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).stakeholderId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).name()).isEqualTo("佐藤花子");
    assertThat(RECORDED_EVENTS.get(0).contactMethod()).isEqualTo("CHAT");
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("ステークホルダーを更新したとき、DBに反映され登録日時は変わらない")
  void shouldPersistUpdatedStakeholder() {
    SnowflakeId id = registerStakeholderCommandService.execute(command());
    Stakeholder registered = stakeholderQueryService.findById(id).orElseThrow();

    updateStakeholderCommandService.execute(
        UpdateStakeholderCommand.builder()
            .stakeholderId(id)
            .name("佐藤花子（更新）")
            .interest("品質")
            .impactScope("WHOLE")
            .contactMethod("EMAIL")
            .build());
    stakeholderRepository.flush();

    Stakeholder found = stakeholderQueryService.findById(id).orElseThrow();
    assertThat(found.getName()).isEqualTo("佐藤花子（更新）");
    assertThat(found.getOrganization()).isNull();
    assertThat(found.getInterest()).isEqualTo("品質");
    assertThat(found.getImpactScope()).isEqualTo("WHOLE");
    assertThat(found.getContactMethod()).isEqualTo("EMAIL");
    assertThat(found.getRegisteredAt()).isEqualTo(registered.getRegisteredAt());
  }

  @Test
  @DisplayName("ステークホルダーを更新したとき、StakeholderUpdatedイベントが発行される")
  void shouldPublishStakeholderUpdatedEvent() {
    SnowflakeId id = registerStakeholderCommandService.execute(command());

    updateStakeholderCommandService.execute(
        UpdateStakeholderCommand.builder()
            .stakeholderId(id)
            .name("佐藤花子")
            .contactMethod("EMAIL")
            .build());

    assertThat(RECORDED_UPDATED_EVENTS).hasSize(1);
    assertThat(RECORDED_UPDATED_EVENTS.get(0).stakeholderId()).isEqualTo(id);
    assertThat(RECORDED_UPDATED_EVENTS.get(0).contactMethod()).isEqualTo("EMAIL");
    assertThat(RECORDED_UPDATED_EVENTS.get(0).occurredAt()).isNotNull();
  }
}
