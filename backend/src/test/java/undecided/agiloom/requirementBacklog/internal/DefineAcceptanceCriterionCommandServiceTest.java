package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.AcceptanceCriteriaDefined;
import undecided.agiloom.requirementBacklog.spi.AcceptanceCriterion;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("DefineAcceptanceCriterionCommandServiceの単体テスト（UC-BL-015）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DefineAcceptanceCriterionCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(1L);
  private static final SnowflakeId CRITERION_ID = SnowflakeId.of(500L);

  @Mock private AcceptanceCriterionRepository acceptanceCriterionRepository;
  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private DefineAcceptanceCriterionCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new DefineAcceptanceCriterionCommandService(
            acceptanceCriterionRepository,
            backlogItemRepository,
            scrumTeamSubsetRepository,
            snowflakeIdGenerator,
            eventPublisher,
            Clock.systemDefaultZone());
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team));
    BacklogItem item =
        BacklogItem.builder()
            .id(ITEM_ID)
            .title("項目1")
            .creatorName("作成者")
            .scrumTeamId(TEAM_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(CRITERION_ID);
    when(acceptanceCriterionRepository.save(any()))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private DefineAcceptanceCriterionCommand command(
      String conditionName, String description, SnowflakeId actor) {
    return DefineAcceptanceCriterionCommand.builder()
        .backlogItemId(ITEM_ID)
        .conditionName(conditionName)
        .description(description)
        .scenario("シナリオの内容")
        .expectedResult("期待結果の内容")
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("チームメンバーが受入条件を定義したとき、条件名・説明・シナリオ・期待結果と項目IDを持つ受入条件が保存されること")
  void shouldDefineAcceptanceCriterion() {
    AcceptanceCriterion result = service.execute(command("条件1", "説明1", MEMBER_ID));

    assertThat(result.getId()).isEqualTo(CRITERION_ID);
    assertThat(result.getBacklogItemId()).isEqualTo(ITEM_ID);
    assertThat(result.getConditionName()).isEqualTo("条件1");
    assertThat(result.getDescription()).isEqualTo("説明1");
    assertThat(result.getScenario()).isEqualTo("シナリオの内容");
    assertThat(result.getExpectedResult()).isEqualTo("期待結果の内容");
    assertThat(result.getCreatedAt()).isNotNull();
    assertThat(result.getUpdatedAt()).isNotNull();
    verify(acceptanceCriterionRepository).save(any());
  }

  @Test
  @DisplayName("受入条件を定義したとき、AcceptanceCriteriaDefinedイベントが1回発行されること")
  void shouldPublishEvent() {
    service.execute(command("条件1", "説明1", MEMBER_ID));

    ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    assertThat(eventCaptor.getValue()).isInstanceOf(AcceptanceCriteriaDefined.class);
    AcceptanceCriteriaDefined event = (AcceptanceCriteriaDefined) eventCaptor.getValue();
    assertThat(event.acceptanceCriterionId()).isEqualTo(CRITERION_ID);
    assertThat(event.backlogItemId()).isEqualTo(ITEM_ID);
    assertThat(event.conditionName()).isEqualTo("条件1");
    assertThat(event.actorEmployeeId()).isEqualTo(MEMBER_ID);
    assertThat(event.occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("シナリオと期待結果を省略したとき、nullのまま受入条件が保存されること")
  void shouldDefineWithoutOptionalFields() {
    DefineAcceptanceCriterionCommand command =
        DefineAcceptanceCriterionCommand.builder()
            .backlogItemId(ITEM_ID)
            .conditionName("条件1")
            .description("説明1")
            .actorEmployeeId(MEMBER_ID)
            .build();

    AcceptanceCriterion result = service.execute(command);

    assertThat(result.getScenario()).isNull();
    assertThat(result.getExpectedResult()).isNull();
  }

  @Test
  @DisplayName("条件名が空白のとき、IllegalArgumentExceptionとなり保存されないこと")
  void shouldRejectBlankConditionName() {
    assertThatThrownBy(() -> service.execute(command(" ", "説明1", MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(acceptanceCriterionRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("説明が空白のとき、IllegalArgumentExceptionとなり保存されないこと")
  void shouldRejectBlankDescription() {
    assertThatThrownBy(() -> service.execute(command("条件1", "", MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(acceptanceCriterionRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("条件名が501文字のとき、IllegalArgumentExceptionとなり保存されないこと")
  void shouldRejectConditionNameOverMaxLength() {
    String tooLong = "a".repeat(AcceptanceCriterion.TEXT_MAX_LENGTH + 1);
    assertThatThrownBy(() -> service.execute(command(tooLong, "説明1", MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(acceptanceCriterionRepository, never()).save(any());
  }

  @Test
  @DisplayName("説明が501文字のとき、IllegalArgumentExceptionとなり保存されないこと")
  void shouldRejectDescriptionOverMaxLength() {
    String tooLong = "a".repeat(AcceptanceCriterion.TEXT_MAX_LENGTH + 1);
    assertThatThrownBy(() -> service.execute(command("条件1", tooLong, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(acceptanceCriterionRepository, never()).save(any());
  }

  @Test
  @DisplayName("チームメンバーでない従業員が定義したとき、BacklogItemPermissionDeniedExceptionとなり保存されないこと")
  void shouldDenyNonMember() {
    assertThatThrownBy(() -> service.execute(command("条件1", "説明1", OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    verify(acceptanceCriterionRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("存在しないバックログ項目に定義したとき、IllegalArgumentExceptionとなり保存されないこと")
  void shouldRejectWhenItemNotFound() {
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.execute(command("条件1", "説明1", MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(acceptanceCriterionRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }
}
