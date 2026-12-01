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
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BusinessRuleRegistered;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("RegisterBusinessRuleCommandServiceの単体テスト（UC-BL-014）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RegisterBusinessRuleCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(1L);

  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RegisterBusinessRuleCommandService service;
  private BacklogItem item;

  @BeforeEach
  void setUp() {
    service =
        new RegisterBusinessRuleCommandService(
            backlogItemRepository, scrumTeamSubsetRepository, eventPublisher,
            Clock.systemDefaultZone());
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team));
    item =
        BacklogItem.builder()
            .id(ITEM_ID)
            .title("項目1")
            .creatorName("作成者")
            .scrumTeamId(TEAM_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item));
  }

  private RegisterBusinessRuleCommand command(String content, SnowflakeId actor) {
    return RegisterBusinessRuleCommand.builder()
        .backlogItemId(ITEM_ID)
        .content(content)
        .exception("例外の内容")
        .acceptanceCriteria("受入条件の内容")
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("チームメンバーが業務ルールを登録したとき、項目に内容・例外・受入条件が保存されEVT-BL-017が発行されること")
  void shouldRegisterBusinessRuleAndPublishEvent() {
    BacklogItem result = service.execute(command("業務ルールの内容", MEMBER_ID));

    assertThat(result.getBusinessRuleContent()).isEqualTo("業務ルールの内容");
    assertThat(result.getBusinessRuleException()).isEqualTo("例外の内容");
    assertThat(result.getBusinessRuleAcceptanceCriteria()).isEqualTo("受入条件の内容");
    verify(backlogItemRepository).save(item);

    ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    assertThat(eventCaptor.getValue()).isInstanceOf(BusinessRuleRegistered.class);
    BusinessRuleRegistered event = (BusinessRuleRegistered) eventCaptor.getValue();
    assertThat(event.backlogItemId()).isEqualTo(ITEM_ID);
    assertThat(event.rule()).isEqualTo("業務ルールの内容");
    assertThat(event.actorEmployeeId()).isEqualTo(MEMBER_ID);
    assertThat(event.occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("内容が未入力（null）のとき、登録が拒否され保存されないこと")
  void shouldRejectNullContent() {
    assertThatThrownBy(() -> service.execute(command(null, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(backlogItemRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("内容が空文字のとき、登録が拒否されること")
  void shouldRejectEmptyContent() {
    assertThatThrownBy(() -> service.execute(command("", MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("内容が2000文字を超えたとき、登録が拒否されること")
  void shouldRejectContentOverMaxLength() {
    String tooLong = "a".repeat(BacklogItem.BUSINESS_RULE_CONTENT_MAX_LENGTH + 1);
    assertThatThrownBy(() -> service.execute(command(tooLong, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("内容が2000文字ちょうどのとき、登録できること")
  void shouldAcceptContentAtMaxLength() {
    String maxLength = "a".repeat(BacklogItem.BUSINESS_RULE_CONTENT_MAX_LENGTH);
    BacklogItem result = service.execute(command(maxLength, MEMBER_ID));
    assertThat(result.getBusinessRuleContent()).isEqualTo(maxLength);
  }

  @Test
  @DisplayName("チームメンバーでない利用者が登録したとき、拒否されること")
  void shouldDenyNonMember() {
    assertThatThrownBy(() -> service.execute(command("業務ルールの内容", OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    verify(backlogItemRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("存在しない項目へ登録したとき、拒否されること")
  void shouldRejectWhenItemNotFound() {
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.execute(command("業務ルールの内容", MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("既に業務ルールが登録されている項目へ再登録したとき、新しい内容で上書きされること")
  void shouldOverwriteExistingRule() {
    item.registerBusinessRule("古い内容", "古い例外", "古い受入条件", LocalDateTime.now());

    BacklogItem result = service.execute(command("新しい内容", MEMBER_ID));

    assertThat(result.getBusinessRuleContent()).isEqualTo("新しい内容");
    assertThat(result.getBusinessRuleException()).isEqualTo("例外の内容");
    assertThat(result.getBusinessRuleAcceptanceCriteria()).isEqualTo("受入条件の内容");
  }
}
