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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.Decision;
import undecided.agiloom.requirementBacklog.spi.DecisionRecorded;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("RecordDecisionCommandServiceの単体テスト（UC-BL-022）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RecordDecisionCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId UNKNOWN_TEAM_ID = SnowflakeId.of(20L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId DECIDER_ID = SnowflakeId.of(200L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId NON_MEMBER_DECIDER_ID = SnowflakeId.of(888L);
  private static final SnowflakeId DECISION_ID = SnowflakeId.of(1000L);

  @Mock private DecisionRepository decisionRepository;

  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;

  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;

  @Mock private ApplicationEventPublisher eventPublisher;

  private RecordDecisionCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new RecordDecisionCommandService(
            decisionRepository,
            scrumTeamSubsetRepository,
            snowflakeIdGenerator,
            eventPublisher,
            Clock.systemDefaultZone());
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .poEmployeeId(PO_ID)
            .memberEmployeeIds(List.of(PO_ID, DECIDER_ID, MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(DECISION_ID);
    when(decisionRepository.save(any(Decision.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private RecordDecisionCommand command(
      String content, String rationale, SnowflakeId decider, String impactScope, SnowflakeId actor) {
    return RecordDecisionCommand.builder()
        .scrumTeamId(TEAM_ID)
        .content(content)
        .rationale(rationale)
        .deciderEmployeeId(decider)
        .impactScope(impactScope)
        .actorEmployeeId(actor)
        .build();
  }

  @Nested
  @DisplayName("記録")
  class RecordTest {

    @Test
    @DisplayName("POが決定内容・根拠・決定者・影響範囲を指定して記録したとき、意思決定が保存されEVT-BL-016が発行されること")
    void shouldRecordDecisionAndPublishEvent() {
      SnowflakeId id =
          service.execute(
              command("APIはRESTに統一する", "現行はRPC形式で全てPOSTのため", DECIDER_ID, "API全体", PO_ID));

      assertThat(id).isEqualTo(DECISION_ID);
      ArgumentCaptor<Decision> captor = ArgumentCaptor.forClass(Decision.class);
      verify(decisionRepository).save(captor.capture());
      Decision saved = captor.getValue();
      assertThat(saved.getId()).isEqualTo(DECISION_ID);
      assertThat(saved.getScrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(saved.getContent()).isEqualTo("APIはRESTに統一する");
      assertThat(saved.getRationale()).isEqualTo("現行はRPC形式で全てPOSTのため");
      assertThat(saved.getDeciderEmployeeId()).isEqualTo(DECIDER_ID);
      assertThat(saved.getImpactScope()).isEqualTo("API全体");
      assertThat(saved.getRecorderEmployeeId()).isEqualTo(PO_ID);
      assertThat(saved.getCreatedAt()).isNotNull();

      ArgumentCaptor<DecisionRecorded> eventCaptor =
          ArgumentCaptor.forClass(DecisionRecorded.class);
      verify(eventPublisher).publishEvent(eventCaptor.capture());
      DecisionRecorded event = eventCaptor.getValue();
      assertThat(event.decisionId()).isEqualTo(DECISION_ID);
      assertThat(event.scrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(event.content()).isEqualTo("APIはRESTに統一する");
      assertThat(event.deciderEmployeeId()).isEqualTo(DECIDER_ID);
      assertThat(event.recorderEmployeeId()).isEqualTo(PO_ID);
      assertThat(event.occurredAt()).isNotNull();
    }

    @Test
    @DisplayName("影響範囲を指定せずに記録したとき、影響範囲なしで保存されること")
    void shouldRecordDecisionWithoutImpactScope() {
      SnowflakeId id =
          service.execute(command("スプリント期間を2週間に固定する", "運用の安定のため", PO_ID, null, PO_ID));

      assertThat(id).isEqualTo(DECISION_ID);
      ArgumentCaptor<Decision> captor = ArgumentCaptor.forClass(Decision.class);
      verify(decisionRepository).save(captor.capture());
      assertThat(captor.getValue().getImpactScope()).isNull();
      assertThat(captor.getValue().getDeciderEmployeeId()).isEqualTo(PO_ID);
    }
  }

  @Nested
  @DisplayName("検証と権限")
  class ValidationTest {

    @Test
    @DisplayName("POでない従業員が記録したとき、権限エラーとなり保存されないこと")
    void shouldDenyNonPo() {
      assertThatThrownBy(
              () -> service.execute(command("内容", "根拠", DECIDER_ID, null, MEMBER_ID)))
          .isInstanceOf(BacklogItemPermissionDeniedException.class);
      verify(decisionRepository, never()).save(any());
    }

    @Test
    @DisplayName("スクラムチームが存在しないとき、エラーとなり保存されないこと")
    void shouldFailWhenTeamNotFound() {
      RecordDecisionCommand unknownTeamCommand =
          RecordDecisionCommand.builder()
              .scrumTeamId(UNKNOWN_TEAM_ID)
              .content("内容")
              .rationale("根拠")
              .deciderEmployeeId(DECIDER_ID)
              .actorEmployeeId(PO_ID)
              .build();
      assertThatThrownBy(() -> service.execute(unknownTeamCommand))
          .isInstanceOf(IllegalArgumentException.class);
      verify(decisionRepository, never()).save(any());
    }

    @Test
    @DisplayName("決定内容が空白のとき、エラーとなり保存されないこと")
    void shouldFailWhenContentBlank() {
      assertThatThrownBy(() -> service.execute(command(" ", "根拠", DECIDER_ID, null, PO_ID)))
          .isInstanceOf(IllegalArgumentException.class);
      verify(decisionRepository, never()).save(any());
    }

    @Test
    @DisplayName("決定内容が2000文字を超えるとき、エラーとなり保存されないこと")
    void shouldFailWhenContentTooLong() {
      String tooLong = "あ".repeat(Decision.CONTENT_MAX_LENGTH + 1);
      assertThatThrownBy(() -> service.execute(command(tooLong, "根拠", DECIDER_ID, null, PO_ID)))
          .isInstanceOf(IllegalArgumentException.class);
      verify(decisionRepository, never()).save(any());
    }

    @Test
    @DisplayName("根拠が空白のとき、エラーとなり保存されないこと")
    void shouldFailWhenRationaleBlank() {
      assertThatThrownBy(() -> service.execute(command("内容", "", DECIDER_ID, null, PO_ID)))
          .isInstanceOf(IllegalArgumentException.class);
      verify(decisionRepository, never()).save(any());
    }

    @Test
    @DisplayName("決定者がチームメンバーでないとき、エラーとなり保存されないこと")
    void shouldFailWhenDeciderNotTeamMember() {
      assertThatThrownBy(
              () -> service.execute(command("内容", "根拠", NON_MEMBER_DECIDER_ID, null, PO_ID)))
          .isInstanceOf(IllegalArgumentException.class);
      verify(decisionRepository, never()).save(any());
    }
  }
}
