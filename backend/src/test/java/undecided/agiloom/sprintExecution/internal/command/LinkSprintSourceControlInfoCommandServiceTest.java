package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidateQuery;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.internal.ActivityRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemSourceControlLinkRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLink;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLinked;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("ソース管理情報関連付けコマンドサービスの単体テスト（UC-SP-018）")
class LinkSprintSourceControlInfoCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(5001L);
  /** Sprint Backlog項目が参照する要求バックログ側の項目ID。ITEM_ID とは異なる値にして取り違えを検出する。 */
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(6001L);
  private static final SnowflakeId LINK_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime DELETED_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 11, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  private static final String COMMIT_SHA = "0123456789abcdef0123456789abcdef01234567";
  private static final String COMMIT_TITLE = "feat: ソース管理情報を関連付ける";
  private static final String COMMIT_URL =
      "https://github.com/mizo432/modulith-learning/commit/" + COMMIT_SHA;

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Mock private SprintBacklogItemSourceControlLinkRepository linkRepository;
  @Mock private ActivityRepository activityRepository;
  @Mock private SourceControlCandidateQuery sourceControlCandidateQuery;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private LinkSprintSourceControlInfoCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new LinkSprintSourceControlInfoCommandService(
            sprintRepository,
            sprintBacklogItemRepository,
            linkRepository,
            activityRepository,
            sourceControlCandidateQuery,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3000L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.ACTIVE)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  private SprintBacklogItem item(SnowflakeId sprintId, @Nullable LocalDateTime deletedAt) {
    return SprintBacklogItem.create(
        ITEM_ID,
        sprintId,
        BACKLOG_ITEM_ID,
        "作業",
        TaskStatus.IN_PROGRESS,
        null,
        CREATED_AT,
        CREATED_AT,
        deletedAt);
  }

  private static SourceControlCandidate commit(String sha, String title) {
    return new SourceControlCandidate(
        SourceControlLinkType.COMMIT,
        sha,
        title,
        "https://github.com/mizo432/modulith-learning/commit/" + sha);
  }

  private LinkSprintSourceControlInfoCommand.LinkSprintSourceControlInfoCommandBuilder
      validCommand() {
    return LinkSprintSourceControlInfoCommand.builder()
        .sprintId(SPRINT_ID)
        .sprintBacklogItemId(ITEM_ID)
        .linkType(SourceControlLinkType.COMMIT)
        .identifier(COMMIT_SHA)
        .actorEmployeeId(ACTOR_ID);
  }

  /** 関連付けできる状態（候補の先頭は別のコミットにして、先頭を選ぶ誤実装を検出する）。 */
  private void givenLinkable() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, null)));
    when(linkRepository.existsBySprintBacklogItemIdAndLinkTypeAndIdentifier(
            any(), any(), any()))
        .thenReturn(false);
    when(sourceControlCandidateQuery.fetchCandidates(BACKLOG_ITEM_ID, SourceControlLinkType.COMMIT))
        .thenReturn(
            List.of(
                commit("ffffffffffffffffffffffffffffffffffffffff", "chore: 別のコミット"),
                new SourceControlCandidate(
                    SourceControlLinkType.COMMIT, COMMIT_SHA, COMMIT_TITLE, COMMIT_URL)));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(LINK_ID, ACTIVITY_ID);
    when(linkRepository.save(any(SprintBacklogItemSourceControlLink.class)))
        .thenAnswer(i -> i.getArgument(0));
    when(activityRepository.save(any(Activity.class))).thenAnswer(i -> i.getArgument(0));
  }

  private SprintBacklogItemSourceControlLink capturedSavedLink() {
    ArgumentCaptor<SprintBacklogItemSourceControlLink> captor =
        ArgumentCaptor.forClass(SprintBacklogItemSourceControlLink.class);
    verify(linkRepository).save(captor.capture());
    return captor.getValue();
  }

  private List<Object> capturedEvents() {
    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher, times(2)).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  private void assertNothingSaved() {
    verify(linkRepository, never()).save(any(SprintBacklogItemSourceControlLink.class));
    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("関連付けたとき、ES-03から取得した候補のタイトル・URLとClock由来の日時で保存され、採番したIDを返す")
  void shouldLinkWithInformationFromEs03() {
    givenLinkable();

    SnowflakeId id = service.execute(validCommand().build());

    assertThat(id).isEqualTo(LINK_ID);
    SprintBacklogItemSourceControlLink saved = capturedSavedLink();
    assertThat(saved.getId()).isEqualTo(LINK_ID);
    assertThat(saved.getSprintBacklogItemId()).isEqualTo(ITEM_ID);
    assertThat(saved.getLinkType()).isEqualTo(SourceControlLinkType.COMMIT);
    assertThat(saved.getIdentifier()).isEqualTo(COMMIT_SHA);
    assertThat(saved.getTitle()).isEqualTo(COMMIT_TITLE);
    assertThat(saved.getUrl()).isEqualTo(COMMIT_URL);
    assertThat(saved.getLinkedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("関連付けたとき、ES-03へはSprint Backlog項目が参照するバックログ項目IDと選んだ種別で問い合わせる")
  void shouldQueryEs03WithBacklogItemIdAndLinkType() {
    givenLinkable();

    service.execute(validCommand().build());

    verify(sourceControlCandidateQuery)
        .fetchCandidates(BACKLOG_ITEM_ID, SourceControlLinkType.COMMIT);
  }

  @ParameterizedTest(name = "{0}")
  @EnumSource(SourceControlLinkType.class)
  @DisplayName("コミット・ブランチ・PRのいずれを選んでも、ES-03の候補と一致すれば関連付けできる")
  void shouldLinkEveryLinkType(SourceControlLinkType linkType) {
    givenLinkable();
    SourceControlCandidate candidate =
        switch (linkType) {
          case COMMIT -> new SourceControlCandidate(linkType, COMMIT_SHA, COMMIT_TITLE, COMMIT_URL);
          case BRANCH -> new SourceControlCandidate(linkType, "feature/sp-018", "feature/sp-018", null);
          case PULL_REQUEST ->
              new SourceControlCandidate(
                  linkType,
                  "1075",
                  "UC-SP-018 を実装する",
                  "https://github.com/mizo432/modulith-learning/pull/1075");
        };
    when(sourceControlCandidateQuery.fetchCandidates(BACKLOG_ITEM_ID, linkType))
        .thenReturn(List.of(candidate));

    service.execute(
        validCommand().linkType(linkType).identifier(candidate.identifier()).build());

    SprintBacklogItemSourceControlLink saved = capturedSavedLink();
    assertThat(saved.getLinkType()).isEqualTo(linkType);
    assertThat(saved.getIdentifier()).isEqualTo(candidate.identifier());
    assertThat(saved.getTitle()).isEqualTo(candidate.title());
    assertThat(saved.getUrl()).isEqualTo(candidate.url());
  }

  @Test
  @DisplayName("関連付けたとき、ソース管理情報関連付けのアクティビティを対象のSprint Backlog項目に対して記録する")
  void shouldRecordActivity() {
    givenLinkable();

    service.execute(validCommand().build());

    ArgumentCaptor<Activity> captor = ArgumentCaptor.forClass(Activity.class);
    verify(activityRepository).save(captor.capture());
    Activity activity = captor.getValue();
    assertThat(activity.getId()).isEqualTo(ACTIVITY_ID);
    assertThat(activity.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.SOURCE_CONTROL_LINKED);
    assertThat(activity.getTargetItemId()).isEqualTo(ITEM_ID);
    assertThat(activity.getCreatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("関連付けたとき、EVT-SP-014（保存した内容）、EVT-SP-016の順にイベントを発行する")
  void shouldPublishEvents() {
    givenLinkable();

    service.execute(validCommand().build());

    List<Object> events = capturedEvents();
    assertThat(events.get(0)).isInstanceOf(SprintBacklogItemSourceControlLinked.class);
    SprintBacklogItemSourceControlLinked linked =
        (SprintBacklogItemSourceControlLinked) events.get(0);
    assertThat(linked.linkId()).isEqualTo(LINK_ID);
    assertThat(linked.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(linked.sprintBacklogItemId()).isEqualTo(ITEM_ID);
    assertThat(linked.linkType()).isEqualTo(SourceControlLinkType.COMMIT);
    assertThat(linked.identifier()).isEqualTo(COMMIT_SHA);
    assertThat(linked.title()).isEqualTo(COMMIT_TITLE);
    assertThat(linked.url()).isEqualTo(COMMIT_URL);
    assertThat(linked.linkedBy()).isEqualTo(ACTOR_ID);
    assertThat(linked.occurredAt()).isEqualTo(FIXED_TIME);
    assertThat(events.get(1)).isInstanceOf(ActivityRecorded.class);
    ActivityRecorded recorded = (ActivityRecorded) events.get(1);
    assertThat(recorded.activityId()).isEqualTo(ACTIVITY_ID);
    assertThat(recorded.activityType()).isEqualTo(ActivityType.SOURCE_CONTROL_LINKED);
    assertThat(recorded.targetItemId()).isEqualTo(ITEM_ID);
    assertThat(recorded.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("必須項目（スプリント・項目・種別・識別子・操作者）が未指定のとき、IllegalArgumentExceptionとなりES-03へ問い合わせない")
  void shouldRejectMissingRequired() {
    givenLinkable();

    assertThatThrownBy(() -> service.execute(validCommand().sprintId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().sprintBacklogItemId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().linkType(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().identifier(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().actorEmployeeId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(sourceControlCandidateQuery);
    assertNothingSaved();
  }

  @Test
  @DisplayName("識別子が空白だけのとき、IllegalArgumentExceptionとなりES-03へ問い合わせない")
  void shouldRejectBlankIdentifier() {
    givenLinkable();

    assertThatThrownBy(() -> service.execute(validCommand().identifier("   ").build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(sourceControlCandidateQuery);
    assertNothingSaved();
  }

  @Test
  @DisplayName("識別子が最大文字数ちょうどのとき、関連付けできる")
  void shouldAcceptMaxLengthIdentifier() {
    givenLinkable();
    String branch = "b".repeat(SprintBacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH);
    when(sourceControlCandidateQuery.fetchCandidates(BACKLOG_ITEM_ID, SourceControlLinkType.BRANCH))
        .thenReturn(
            List.of(new SourceControlCandidate(SourceControlLinkType.BRANCH, branch, "b", null)));

    service.execute(
        validCommand().linkType(SourceControlLinkType.BRANCH).identifier(branch).build());

    assertThat(capturedSavedLink().getIdentifier())
        .hasSize(SprintBacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH);
  }

  @Test
  @DisplayName("識別子が最大文字数を超えるとき、IllegalArgumentExceptionとなりES-03へ問い合わせない")
  void shouldRejectTooLongIdentifier() {
    givenLinkable();
    String tooLong = "b".repeat(SprintBacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH + 1);

    assertThatThrownBy(
            () ->
                service.execute(
                    validCommand()
                        .linkType(SourceControlLinkType.BRANCH)
                        .identifier(tooLong)
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(sourceControlCandidateQuery);
    assertNothingSaved();
  }

  @Test
  @DisplayName("スプリントが存在しない・論理削除済みのとき、EntityNotFoundExceptionとなりES-03へ問い合わせない")
  void shouldThrowNotFoundWhenSprintMissingOrDeleted() {
    givenLinkable();
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("1001");

    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(DELETED_AT)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(sourceControlCandidateQuery);
    assertNothingSaved();
  }

  @Test
  @DisplayName("Sprint Backlog項目が存在しない・論理削除済み・別スプリント所属のとき、EntityNotFoundExceptionとなりES-03へ問い合わせない")
  void shouldThrowNotFoundWhenItemInvalid() {
    givenLinkable();
    when(sprintBacklogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("5001");

    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, DELETED_AT)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);

    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(OTHER_SPRINT_ID, null)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(sourceControlCandidateQuery);
    assertNothingSaved();
  }

  @Test
  @DisplayName("同じ項目・種別・識別子の関連付けが既にあるとき、IllegalStateExceptionとなりES-03へ問い合わせない")
  void shouldRejectDuplicate() {
    givenLinkable();
    when(linkRepository.existsBySprintBacklogItemIdAndLinkTypeAndIdentifier(
            ITEM_ID, SourceControlLinkType.COMMIT, COMMIT_SHA))
        .thenReturn(true);

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(IllegalStateException.class);
    verifyNoInteractions(sourceControlCandidateQuery);
    assertNothingSaved();
  }

  @Test
  @DisplayName("同じ識別子でも種別が異なる関連付けしかないとき、関連付けできる")
  void shouldLinkWhenOnlyOtherTypeHasSameIdentifier() {
    givenLinkable();
    String name = "release";
    when(linkRepository.existsBySprintBacklogItemIdAndLinkTypeAndIdentifier(
            ITEM_ID, SourceControlLinkType.BRANCH, name))
        .thenReturn(true);
    when(linkRepository.existsBySprintBacklogItemIdAndLinkTypeAndIdentifier(
            ITEM_ID, SourceControlLinkType.PULL_REQUEST, name))
        .thenReturn(false);
    when(sourceControlCandidateQuery.fetchCandidates(
            BACKLOG_ITEM_ID, SourceControlLinkType.PULL_REQUEST))
        .thenReturn(
            List.of(
                new SourceControlCandidate(
                    SourceControlLinkType.PULL_REQUEST, name, "release PR", "https://example.com/pr")));

    SnowflakeId id =
        service.execute(
            validCommand().linkType(SourceControlLinkType.PULL_REQUEST).identifier(name).build());

    assertThat(id).isEqualTo(LINK_ID);
    assertThat(capturedSavedLink().getLinkType()).isEqualTo(SourceControlLinkType.PULL_REQUEST);
  }

  @Test
  @DisplayName("指定した識別子がES-03から取得した候補に無いとき、IllegalArgumentExceptionとなり保存しない")
  void shouldRejectIdentifierNotInEs03() {
    givenLinkable();

    assertThatThrownBy(
            () ->
                service.execute(
                    validCommand()
                        .identifier("eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee")
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSaved();
  }

  @Test
  @DisplayName("ES-03への接続に失敗したとき、SourceControlExternalExceptionがそのまま伝わり、関連付け・アクティビティ・イベントを作らない（代替フロー4a）")
  void shouldPropagateEs03FailureWithoutSideEffects() {
    givenLinkable();
    SourceControlExternalException failure =
        new SourceControlExternalException("GitHub API error: 401 UNAUTHORIZED");
    when(sourceControlCandidateQuery.fetchCandidates(BACKLOG_ITEM_ID, SourceControlLinkType.COMMIT))
        .thenThrow(failure);

    assertThatThrownBy(() -> service.execute(validCommand().build())).isSameAs(failure);
    assertNothingSaved();
  }

  @Test
  @DisplayName("ES-03との連携設定が無い（IllegalStateException）とき、例外がそのまま伝わり保存しない")
  void shouldPropagateNotConnected() {
    givenLinkable();
    when(sourceControlCandidateQuery.fetchCandidates(BACKLOG_ITEM_ID, SourceControlLinkType.COMMIT))
        .thenThrow(new IllegalStateException("Source control repository setting not found"));

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSaved();
  }
}
