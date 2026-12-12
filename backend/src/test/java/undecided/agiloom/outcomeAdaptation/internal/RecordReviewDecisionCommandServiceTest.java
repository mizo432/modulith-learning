package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAction;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecisionRecorded;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipant;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Reviewの決定事項記録コマンドサービスの単体テスト（UC-SR-012）")
class RecordReviewDecisionCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(8501L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId ID_1 = SnowflakeId.of(9901L);
  private static final SnowflakeId ID_2 = SnowflakeId.of(9902L);
  private static final SnowflakeId ID_3 = SnowflakeId.of(9903L);
  private static final SnowflakeId ID_4 = SnowflakeId.of(9904L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 12, 11, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);
  private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 20);

  private static final String DECISION = "検索結果の並び順は関連度順を既定にする";
  private static final String REASON = "ステークホルダー3名が同じ要望を挙げたため";
  private static final String DISCUSSION = "更新日順を残すかを議論し、切り替えで残すことにした";
  private static final RecordReviewDecisionCommand.Action ACTION_WITH_ASSIGNEE =
      new RecordReviewDecisionCommand.Action("関連度の算出方法を確認する", "鈴木 開発者", DUE_DATE);
  private static final RecordReviewDecisionCommand.Action ACTION_WITHOUT_ASSIGNEE =
      new RecordReviewDecisionCommand.Action("顧客へ結果を共有する", null, null);

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewDecisionRepository reviewDecisionRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RecordReviewDecisionCommandService service;
  private SprintReview review;
  /** 保存された決定事項（保存の順）。 */
  private final List<ReviewDecision> savedDecisions = new ArrayList<>();

  @BeforeEach
  void setUp() {
    service =
        new RecordReviewDecisionCommandService(
            sprintReviewRepository,
            reviewDecisionRepository,
            reviewTargetSprintQuery,
            scrumTeamRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
    // 現在の公開操作では開催中へ遷移できないため、状態だけを直接設定する
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
    // CrudRepository の契約どおり、保存したエンティティを返すテストダブルを lenient に用意する
    lenient()
        .when(reviewDecisionRepository.save(any(ReviewDecision.class)))
        .thenAnswer(
            i -> {
              ReviewDecision decision = i.getArgument(0);
              savedDecisions.add(decision);
              return decision;
            });
    // 決定事項と継続確認事項の採番の順は実装に任せ、どの ID も生成器から払い出されたものであることだけを確かめる
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(ID_1, ID_2, ID_3, ID_4);
  }

  private static RecordReviewDecisionCommand command(
      SnowflakeId actorId,
      String decision,
      String reason,
      @Nullable String discussion,
      List<RecordReviewDecisionCommand.Action> actions) {
    return new RecordReviewDecisionCommand(
        SPRINT_ID, actorId, decision, reason, discussion, actions);
  }

  private static RecordReviewDecisionCommand validCommand(SnowflakeId actorId) {
    return command(
        actorId,
        DECISION,
        REASON,
        DISCUSSION,
        List.of(ACTION_WITH_ASSIGNEE, ACTION_WITHOUT_ASSIGNEE));
  }

  private void givenReview() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));
  }

  private void givenTarget() {
    when(reviewTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new ReviewTargetSprint(SPRINT_ID, SCRUM_TEAM_ID, true)));
  }

  private void givenActorIsPoOrSm(SnowflakeId actorId, boolean poOrSm) {
    when(scrumTeamRoleCheck.isProductOwnerOrScrumMaster(SCRUM_TEAM_ID, actorId))
        .thenReturn(poOrSm);
  }

  /** 対象の存在・権限・状態を満たし、入力だけが結果を決める状態。 */
  private void givenRecordable(SnowflakeId actorId) {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(actorId, true);
  }

  private void givenStatus(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);
  }

  private void assertNothingSavedOrPublished() {
    assertThat(savedDecisions).isEmpty();
    verify(reviewDecisionRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  private ReviewDecision savedDecision() {
    assertThat(savedDecisions).hasSize(1);
    return savedDecisions.get(0);
  }

  private List<ReviewDecisionRecorded> publishedEvents(int count) {
    ArgumentCaptor<ReviewDecisionRecorded> captor =
        ArgumentCaptor.forClass(ReviewDecisionRecorded.class);
    verify(eventPublisher, times(count)).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("POが記録したとき、決定事項・決定理由・議論内容・記録者・Clockの現在時刻をSprint Reviewに紐付けて保存し、決定事項のIDを返す（基本フロー2・3・6・7、後置条件1）")
  void shouldSaveDecisionLinkedToSprintReview() {
    givenRecordable(PO_ID);

    SnowflakeId id = service.execute(validCommand(PO_ID));

    ReviewDecision saved = savedDecision();
    assertThat(id).isEqualTo(saved.getId());
    assertThat(saved.getSprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(saved.getDecision()).isEqualTo(DECISION);
    assertThat(saved.getReason()).isEqualTo(REASON);
    assertThat(saved.getDiscussion()).isEqualTo(DISCUSSION);
    assertThat(saved.getRecordedBy()).isEqualTo(PO_ID);
    assertThat(saved.getRecordedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("継続確認事項を指定したとき、入力した順に、確認事項・担当者・期限とSprint Review ID・Clockの現在時刻を持つReviewアクションとして決定事項と一緒に保存する（基本フロー4・5、INF-SR-09）")
  void shouldSaveActionsInGivenOrder() {
    givenRecordable(PO_ID);

    service.execute(validCommand(PO_ID));

    List<ReviewAction> actions = savedDecision().getActions();
    assertThat(actions)
        .extracting(ReviewAction::getContent)
        .containsExactly("関連度の算出方法を確認する", "顧客へ結果を共有する");
    assertThat(actions).extracting(ReviewAction::getAssignee).containsExactly("鈴木 開発者", null);
    assertThat(actions).extracting(ReviewAction::getDueDate).containsExactly(DUE_DATE, null);
    assertThat(actions).extracting(ReviewAction::getSprintReviewId).containsOnly(REVIEW_ID);
    assertThat(actions).extracting(ReviewAction::getCreatedAt).containsOnly(FIXED_TIME);
  }

  @Test
  @DisplayName("決定事項と継続確認事項は、それぞれ生成器から払い出した別々のIDを持つ（INF-SR-08 #1・INF-SR-09 #1）")
  void shouldAssignDistinctGeneratedIds() {
    givenRecordable(PO_ID);

    service.execute(validCommand(PO_ID));

    ReviewDecision saved = savedDecision();
    List<SnowflakeId> ids =
        Stream.concat(
                Stream.of(saved.getId()), saved.getActions().stream().map(ReviewAction::getId))
            .toList();
    assertThat(ids).doesNotHaveDuplicates().isSubsetOf(ID_1, ID_2, ID_3);
  }

  @Test
  @DisplayName("SMが記録したとき、POと同じく保存できる（関連アクター ACT-03）")
  void shouldAllowScrumMaster() {
    givenRecordable(SM_ID);

    service.execute(validCommand(SM_ID));

    assertThat(savedDecision().getRecordedBy()).isEqualTo(SM_ID);
  }

  @Test
  @DisplayName("継続確認事項がないとき、継続確認事項なしとして決定事項だけを保存する（代替フロー4a）")
  void shouldSaveWithoutActions() {
    givenRecordable(PO_ID);

    service.execute(command(PO_ID, DECISION, REASON, null, List.of()));

    ReviewDecision saved = savedDecision();
    assertThat(saved.getActions()).isEmpty();
    assertThat(saved.getDiscussion()).isNull();
  }

  @Test
  @DisplayName("同じReviewに2回記録したとき、2件の決定事項が別々のIDで保存される（代替フロー2a 決定事項を順に追加する）")
  void shouldSaveEachDecisionSeparately() {
    givenRecordable(PO_ID);

    SnowflakeId first = service.execute(command(PO_ID, DECISION, REASON, null, List.of()));
    SnowflakeId second =
        service.execute(command(PO_ID, "2件目の決定", "2件目の理由", null, List.of()));

    assertThat(savedDecisions).extracting(ReviewDecision::getId).containsExactly(first, second);
    assertThat(first).isNotEqualTo(second);
    assertThat(savedDecisions)
        .extracting(ReviewDecision::getDecision)
        .containsExactly(DECISION, "2件目の決定");
  }

  @Test
  @DisplayName("記録しても、Sprint Review本体は保存し直さない（決定事項は別の集約）")
  void shouldNotSaveSprintReview() {
    givenRecordable(PO_ID);

    service.execute(validCommand(PO_ID));

    verify(sprintReviewRepository, never()).save(any());
  }

  @Test
  @DisplayName("記録したとき、保存の後にReviewDecisionRecorded（EVT-SR-012）を1回発行し、決定事項・継続確認事項（ID・確認事項・担当者・期限）・Review・Sprint・記録者・記録日時を持つ（後置条件2、制約2）")
  void shouldPublishDecisionRecordedAfterSave() {
    givenRecordable(PO_ID);

    SnowflakeId id = service.execute(validCommand(PO_ID));

    InOrder order = inOrder(reviewDecisionRepository, eventPublisher);
    order.verify(reviewDecisionRepository).save(any(ReviewDecision.class));
    order.verify(eventPublisher).publishEvent(any(ReviewDecisionRecorded.class));
    ReviewDecisionRecorded event = publishedEvents(1).get(0);
    ReviewDecision saved = savedDecision();
    assertThat(event.decisionId()).isEqualTo(id);
    assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.decision()).isEqualTo(DECISION);
    assertThat(event.reason()).isEqualTo(REASON);
    assertThat(event.discussion()).isEqualTo(DISCUSSION);
    assertThat(event.recordedBy()).isEqualTo(PO_ID);
    assertThat(event.recordedAt()).isEqualTo(FIXED_TIME);
    assertThat(event.actions())
        .containsExactly(
            new ReviewDecisionRecorded.Action(
                saved.getActions().get(0).getId(), "関連度の算出方法を確認する", "鈴木 開発者", DUE_DATE),
            new ReviewDecisionRecorded.Action(
                saved.getActions().get(1).getId(), "顧客へ結果を共有する", null, null));
  }

  @Test
  @DisplayName("継続確認事項がないとき、発行するイベントの継続確認事項は空になる（代替フロー4a）")
  void shouldPublishEmptyActionsWhenNone() {
    givenRecordable(PO_ID);

    service.execute(command(PO_ID, DECISION, REASON, null, List.of()));

    assertThat(publishedEvents(1).get(0).actions()).isEmpty();
  }

  // ---- 404（対象の存在） ----

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenReviewNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand(PO_ID)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand(PO_ID)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 403（PO・SM のみ） ----

  @Test
  @DisplayName("操作者がチームの開発者のとき、権限エラーとなり何も保存・発行しない（関連アクターはPO・SMのみ）")
  void shouldRejectDeveloper() {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(DEVELOPER_ID, false);
    // メンバー判定を流用する誤った実装を通さないよう、メンバー判定では許可される状態にする
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, DEVELOPER_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(validCommand(DEVELOPER_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("STAKEHOLDERとして参加者登録された従業員でも、PO・SMでなければ権限エラーとなる（UC-SR-007 と異なり ACT-05 は関連アクターでない）")
  void shouldRejectStakeholderParticipant() {
    // 参加者の登録は準備中・準備完了でしかできないため、登録の間だけ状態を戻す
    givenStatus(SprintReviewStatus.PREPARED);
    review.registerParticipants(
        List.of(
            ReviewParticipant.create(
                SnowflakeId.of(9101L),
                STAKEHOLDER_ID,
                "顧客 花子",
                ReviewParticipantRole.STAKEHOLDER,
                STARTED_AT)),
        STARTED_AT);
    givenStatus(SprintReviewStatus.IN_PROGRESS);
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(STAKEHOLDER_ID, false);

    assertThatThrownBy(() -> service.execute(validCommand(STAKEHOLDER_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 409（実施中でない、前置条件） ----

  @ParameterizedTest(name = "{0} のReviewには記録できない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "PREPARING", "PREPARED", "COMPLETED"})
  @DisplayName("開催中以外のReviewに記録したとき、IllegalStateExceptionとなり何も保存・発行しない（前置条件「実施中」）")
  void shouldRejectWhenNotInProgress(SprintReviewStatus status) {
    givenStatus(status);
    givenRecordable(PO_ID);

    assertThatThrownBy(() -> service.execute(validCommand(PO_ID)))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 400（入力） ----

  @Test
  @DisplayName("決定事項が空白のとき、IllegalArgumentExceptionとなり何も保存・発行しない（INF-SR-08 #3 必須）")
  void shouldRejectBlankDecision() {
    givenRecordable(PO_ID);

    assertThatThrownBy(() -> service.execute(command(PO_ID, " ", REASON, null, List.of())))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("決定理由が空白のとき、IllegalArgumentExceptionとなり何も保存・発行しない（制約1）")
  void shouldRejectBlankReason() {
    givenRecordable(PO_ID);

    assertThatThrownBy(() -> service.execute(command(PO_ID, DECISION, " ", null, List.of())))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("継続確認事項の確認事項が空白のとき、IllegalArgumentExceptionとなり決定事項も保存・発行しない（INF-SR-09 #3 必須）")
  void shouldRejectBlankActionContent() {
    givenRecordable(PO_ID);

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        DECISION,
                        REASON,
                        null,
                        List.of(
                            ACTION_WITH_ASSIGNEE,
                            new RecordReviewDecisionCommand.Action(" ", null, null)))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 判定順（404 → 403 → 409 → 400） ----

  @Test
  @DisplayName("PO・SMでない操作者が完了したReviewに記録しようとしたとき、権限エラーを先に返す（判定順: 403 → 409）")
  void shouldCheckPermissionBeforeStatus() {
    givenStatus(SprintReviewStatus.COMPLETED);
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(DEVELOPER_ID, false);

    assertThatThrownBy(() -> service.execute(validCommand(DEVELOPER_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("準備完了のReviewに空白の決定事項を送ったとき、状態不整合を先に返す（判定順: 409 → 入力の400）")
  void shouldCheckStatusBeforeInput() {
    givenStatus(SprintReviewStatus.PREPARED);
    givenRecordable(PO_ID);

    assertThatThrownBy(() -> service.execute(command(PO_ID, " ", " ", null, List.of())))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintが存在しないとき、PO・SMでない操作者でも404を先に返す（判定順: 404 → 403）")
  void shouldCheckSprintBeforePermission() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand(DEVELOPER_ID)))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(scrumTeamRoleCheck);
    assertNothingSavedOrPublished();
  }
}
