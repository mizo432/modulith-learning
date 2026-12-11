package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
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
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipant;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRegistered;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeam;
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeamQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Review参加者登録コマンドサービスの単体テスト（UC-SR-003）")
class RegisterReviewParticipantsCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(8999L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 12, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private ReviewScrumTeamQuery reviewScrumTeamQuery;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RegisterReviewParticipantsCommandService service;
  private SprintReview review;

  @BeforeEach
  void setUp() {
    service =
        new RegisterReviewParticipantsCommandService(
            sprintReviewRepository,
            reviewTargetSprintQuery,
            scrumTeamRoleCheck,
            reviewScrumTeamQuery,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
  }

  // ---- フィクスチャ ----

  private static RegisterReviewParticipantsCommand.Participant participant(
      @Nullable SnowflakeId employeeId, String name, ReviewParticipantRole role) {
    return new RegisterReviewParticipantsCommand.Participant(employeeId, name, role);
  }

  private static RegisterReviewParticipantsCommand.Participant po() {
    return participant(PO_ID, "山田 PO", ReviewParticipantRole.PRODUCT_OWNER);
  }

  private static RegisterReviewParticipantsCommand.Participant sm() {
    return participant(SM_ID, "佐藤 SM", ReviewParticipantRole.SCRUM_MASTER);
  }

  private static RegisterReviewParticipantsCommand.Participant developer() {
    return participant(DEVELOPER_ID, "鈴木 開発者", ReviewParticipantRole.DEVELOPER);
  }

  /** 従業員として選択せず新規に入力したステークホルダー（代替フロー2b）。 */
  private static RegisterReviewParticipantsCommand.Participant newStakeholder() {
    return participant(null, "顧客 花子", ReviewParticipantRole.STAKEHOLDER);
  }

  private static RegisterReviewParticipantsCommand command(
      SnowflakeId actorId, List<RegisterReviewParticipantsCommand.Participant> participants) {
    return new RegisterReviewParticipantsCommand(SPRINT_ID, actorId, participants);
  }

  /** Scrum Team 全員（PO・SM・開発者）とステークホルダー 1 人の、受け付けられる登録内容。 */
  private static RegisterReviewParticipantsCommand validCommand() {
    return command(PO_ID, List.of(po(), sm(), developer(), newStakeholder()));
  }

  /** PO・SM・開発者 1 人のチーム。メンバーリストには PO・SM も含まれる（実データの登録のされ方）。 */
  private static ReviewScrumTeam team() {
    return new ReviewScrumTeam(
        SCRUM_TEAM_ID, PO_ID, SM_ID, List.of(PO_ID, SM_ID, DEVELOPER_ID));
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

  /** 照合で使うチーム構成。判定順の確認で照合まで到達しないケースもあるため lenient にする。 */
  private void givenTeam(ReviewScrumTeam team) {
    lenient().when(reviewScrumTeamQuery.findById(SCRUM_TEAM_ID)).thenReturn(Optional.of(team));
  }

  /**
   * 参加者の ID を 9001 から順に採番する。照合の前に採番する実装もあり得るため、照合で拒否するケースでも
   * 採番できるよう lenient にする。
   */
  private void givenIdGenerator() {
    long[] next = {9001L};
    lenient()
        .when(snowflakeIdGenerator.nextIdValue())
        .thenAnswer(i -> SnowflakeId.of(next[0]++));
  }

  /** 操作者 actorId が PO または SM で、照合だけが結果を決める状態。 */
  private void givenRegistrableBy(SnowflakeId actorId, ReviewScrumTeam team) {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(actorId, true);
    givenTeam(team);
    givenIdGenerator();
  }

  /** 操作者が PO で、照合だけが結果を決める状態。 */
  private void givenRegistrable(ReviewScrumTeam team) {
    givenRegistrableBy(PO_ID, team);
  }

  private void givenSaveReturnsArgument() {
    when(sprintReviewRepository.save(any(SprintReview.class))).thenAnswer(i -> i.getArgument(0));
  }

  private void givenSavable(ReviewScrumTeam team) {
    givenRegistrable(team);
    givenSaveReturnsArgument();
  }

  private void assertNothingRegisteredSavedOrPublished() {
    assertThat(review.getParticipants()).isEmpty();
    assertThat(review.getUpdatedAt()).isEqualTo(STARTED_AT);
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  private void assertRejectedAsBadRequest(RegisterReviewParticipantsCommand command) {
    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingRegisteredSavedOrPublished();
  }

  private SprintReview savedReview() {
    ArgumentCaptor<SprintReview> captor = ArgumentCaptor.forClass(SprintReview.class);
    verify(sprintReviewRepository).save(captor.capture());
    return captor.getValue();
  }

  private List<ReviewParticipantRegistered> publishedEvents(int count) {
    ArgumentCaptor<ReviewParticipantRegistered> captor =
        ArgumentCaptor.forClass(ReviewParticipantRegistered.class);
    verify(eventPublisher, times(count)).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  // ---- 正常系（基本フロー・後置条件） ----

  @Test
  @DisplayName("POがScrum Team全員とステークホルダーを登録したとき、参加者名・役割・従業員ID・登録日時を保存してReviewのIDを返す（後置条件1）")
  void shouldSaveRegisteredParticipants() {
    givenSavable(team());

    SnowflakeId id = service.execute(validCommand());

    assertThat(id).isEqualTo(REVIEW_ID);
    SprintReview saved = savedReview();
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getParticipants())
        .extracting(
            ReviewParticipant::employeeId,
            ReviewParticipant::name,
            ReviewParticipant::role,
            ReviewParticipant::registeredAt)
        .containsExactly(
            tuple(
                PO_ID, "山田 PO", ReviewParticipantRole.PRODUCT_OWNER, FIXED_TIME),
            tuple(
                SM_ID, "佐藤 SM", ReviewParticipantRole.SCRUM_MASTER, FIXED_TIME),
            tuple(
                DEVELOPER_ID, "鈴木 開発者", ReviewParticipantRole.DEVELOPER, FIXED_TIME),
            tuple(
                null, "顧客 花子", ReviewParticipantRole.STAKEHOLDER, FIXED_TIME));
  }

  @Test
  @DisplayName("登録したとき、参加者のIDはSnowflake IDで参加者ごとに採番する")
  void shouldAssignSnowflakeIdToEachParticipant() {
    givenSavable(team());

    service.execute(validCommand());

    assertThat(savedReview().getParticipants())
        .extracting(ReviewParticipant::id)
        .containsExactly(
            SnowflakeId.of(9001L), SnowflakeId.of(9002L), SnowflakeId.of(9003L),
            SnowflakeId.of(9004L));
  }

  @Test
  @DisplayName("SMが操作しても登録できる（関連アクター ACT-03）")
  void shouldAllowScrumMasterToRegister() {
    givenRegistrableBy(SM_ID, team());
    givenSaveReturnsArgument();

    service.execute(command(SM_ID, List.of(po(), sm(), developer())));

    assertThat(savedReview().getParticipants()).hasSize(3);
  }

  @Test
  @DisplayName("準備完了のSprint Reviewにも参加者を登録できる（SR-02 から呼ばれる）")
  void shouldRegisterOnPreparedReview() {
    review.prepare(null, List.of(), List.of(), STARTED_AT);
    givenSavable(team());

    service.execute(validCommand());

    assertThat(savedReview().getParticipants()).hasSize(4);
    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARED);
  }

  @Test
  @DisplayName("チーム外の従業員を選択して、ステークホルダーとして登録できる（代替フロー2a）")
  void shouldRegisterOutsiderEmployeeAsStakeholder() {
    givenSavable(team());

    service.execute(
        command(
            PO_ID,
            List.of(
                po(),
                sm(),
                developer(),
                participant(OUTSIDER_ID, "社外 一郎", ReviewParticipantRole.STAKEHOLDER))));

    assertThat(savedReview().getParticipants())
        .filteredOn(p -> p.role() == ReviewParticipantRole.STAKEHOLDER)
        .singleElement()
        .satisfies(p -> assertThat(p.employeeId()).isEqualTo(OUTSIDER_ID));
  }

  @Test
  @DisplayName("Scrum Team全員が登録済みのとき、ステークホルダーだけを追加で登録でき、登録済みの参加者は残る（制約1は登録後の全体で判定）")
  void shouldAppendStakeholderWhenTeamAlreadyRegistered() {
    review.registerParticipants(
        List.of(
            ReviewParticipant.create(
                SnowflakeId.of(9101L), PO_ID, "山田 PO", ReviewParticipantRole.PRODUCT_OWNER,
                STARTED_AT),
            ReviewParticipant.create(
                SnowflakeId.of(9102L), SM_ID, "佐藤 SM", ReviewParticipantRole.SCRUM_MASTER,
                STARTED_AT),
            ReviewParticipant.create(
                SnowflakeId.of(9103L), DEVELOPER_ID, "鈴木 開発者", ReviewParticipantRole.DEVELOPER,
                STARTED_AT)),
        STARTED_AT);
    givenSavable(team());

    service.execute(command(PO_ID, List.of(newStakeholder())));

    assertThat(savedReview().getParticipants())
        .extracting(ReviewParticipant::name)
        .containsExactly("山田 PO", "佐藤 SM", "鈴木 開発者", "顧客 花子");
    assertThat(publishedEvents(1))
        .singleElement()
        .satisfies(event -> assertThat(event.name()).isEqualTo("顧客 花子"));
  }

  @Test
  @DisplayName("POとSMが同じ従業員のとき、その従業員はPOとしてもSMとしても登録できる（制約2）")
  void shouldAllowEitherRoleWhenPoIsAlsoSm() {
    ReviewScrumTeam poIsSm =
        new ReviewScrumTeam(SCRUM_TEAM_ID, PO_ID, PO_ID, List.of(PO_ID, DEVELOPER_ID));
    givenSavable(poIsSm);

    service.execute(
        command(
            PO_ID,
            List.of(
                participant(PO_ID, "山田 PO兼SM", ReviewParticipantRole.SCRUM_MASTER),
                developer())));

    assertThat(savedReview().getParticipants()).hasSize(2);
  }

  @Test
  @DisplayName("チームにPOが割り当てられていないとき、POなしでもSMと開発者がいれば登録できる（制約1）")
  void shouldNotRequireUnassignedProductOwner() {
    ReviewScrumTeam noPo =
        new ReviewScrumTeam(SCRUM_TEAM_ID, null, SM_ID, List.of(SM_ID, DEVELOPER_ID));
    givenRegistrableBy(SM_ID, noPo);
    givenSaveReturnsArgument();

    service.execute(command(SM_ID, List.of(sm(), developer())));

    assertThat(savedReview().getParticipants()).hasSize(2);
  }

  // ---- イベント（EVT-SR-003） ----

  @Test
  @DisplayName("登録したとき、保存の後に参加者ごとにReviewParticipantRegistered（EVT-SR-003）を発行し、内容は保存した参加者と一致する（後置条件2）")
  void shouldPublishEventPerParticipantAfterSave() {
    givenSavable(team());

    service.execute(validCommand());

    InOrder order = inOrder(sprintReviewRepository, eventPublisher);
    order.verify(sprintReviewRepository).save(any(SprintReview.class));
    order.verify(eventPublisher, times(4)).publishEvent(any(ReviewParticipantRegistered.class));
    List<ReviewParticipant> saved = savedReview().getParticipants();
    List<ReviewParticipantRegistered> events = publishedEvents(4);
    assertThat(events)
        .extracting(ReviewParticipantRegistered::participantId)
        .containsExactlyElementsOf(saved.stream().map(ReviewParticipant::id).toList());
    assertThat(events)
        .extracting(ReviewParticipantRegistered::name)
        .containsExactly("山田 PO", "佐藤 SM", "鈴木 開発者", "顧客 花子");
    assertThat(events)
        .extracting(ReviewParticipantRegistered::role)
        .containsExactly(
            ReviewParticipantRole.PRODUCT_OWNER,
            ReviewParticipantRole.SCRUM_MASTER,
            ReviewParticipantRole.DEVELOPER,
            ReviewParticipantRole.STAKEHOLDER);
    assertThat(events)
        .allSatisfy(
            event -> {
              assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
              assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
              assertThat(event.registeredBy()).isEqualTo(PO_ID);
              assertThat(event.registeredAt()).isEqualTo(FIXED_TIME);
            });
  }

  // ---- 404・403・409（判定順） ----

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、EntityNotFoundExceptionとなり何も保存しない（前置条件）")
  void shouldThrowNotFoundWhenReviewNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("1001");
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("対象Sprintが存在しないとき、EntityNotFoundExceptionとなり何も保存しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingRegisteredSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がチームの開発者（PO・SMでない）のとき、権限エラーとなり何も保存しない（関連アクターは PO・SM）")
  void shouldRejectDeveloperActor() {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(DEVELOPER_ID, false);

    assertThatThrownBy(
            () -> service.execute(command(DEVELOPER_ID, List.of(po(), sm(), developer()))))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingRegisteredSavedOrPublished();
  }

  @Test
  @DisplayName("PO・SMでない操作者が開催中のReviewに登録しようとしたとき、権限エラーを先に返す（判定順: 403 → 409）")
  void shouldCheckPermissionBeforeStatus() {
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(OUTSIDER_ID, false);

    assertThatThrownBy(() -> service.execute(command(OUTSIDER_ID, List.of(newStakeholder()))))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @ParameterizedTest(name = "{0} のSprint Reviewには登録できない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"IN_PROGRESS", "COMPLETED"})
  @DisplayName("開催中・完了のSprint Reviewに登録したとき、IllegalStateExceptionとなり何も保存しない")
  void shouldRejectWhenReviewIsNotRegistrable(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);
    givenRegistrable(team());

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(IllegalStateException.class);
    assertNothingRegisteredSavedOrPublished();
  }

  @Test
  @DisplayName("開催中のReviewにScrum Teamが欠けた内容を送ったとき、状態不整合（409）を先に返す（判定順: 409 → 照合の400）")
  void shouldCheckStatusBeforeReconciliation() {
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
    givenRegistrable(team());

    assertThatThrownBy(() -> service.execute(command(PO_ID, List.of(newStakeholder()))))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("対象SprintのScrum Teamが見つからないとき、EntityNotFoundExceptionとなり何も保存しない（制約1・2を照合できない）")
  void shouldThrowNotFoundWhenScrumTeamMissing() {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(PO_ID, true);
    when(reviewScrumTeamQuery.findById(SCRUM_TEAM_ID)).thenReturn(Optional.empty());
    givenIdGenerator();

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingRegisteredSavedOrPublished();
  }

  // ---- 制約1: Scrum Team は必須参加者（400） ----

  @Test
  @DisplayName("開発者が参加者に含まれないとき、IllegalArgumentExceptionとなり、欠けている従業員IDを示して何も保存しない（制約1）")
  void shouldRejectWhenDeveloperIsMissing() {
    givenRegistrable(team());

    assertThatThrownBy(() -> service.execute(command(PO_ID, List.of(po(), sm(), newStakeholder()))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("8003");
    assertNothingRegisteredSavedOrPublished();
  }

  @Test
  @DisplayName("SMが参加者に含まれないとき、IllegalArgumentExceptionとなり何も保存しない（制約1）")
  void shouldRejectWhenScrumMasterIsMissing() {
    givenRegistrable(team());

    assertRejectedAsBadRequest(command(PO_ID, List.of(po(), developer())));
  }

  @Test
  @DisplayName("メンバーリストに含まれないPOも必須参加者であり、欠けていればIllegalArgumentExceptionとなる（制約1）")
  void shouldRequireProductOwnerNotInMemberList() {
    givenRegistrable(new ReviewScrumTeam(SCRUM_TEAM_ID, PO_ID, SM_ID, List.of(DEVELOPER_ID)));

    assertRejectedAsBadRequest(command(PO_ID, List.of(sm(), developer())));
  }

  @Test
  @DisplayName("Scrum Teamの名前を名乗るだけで従業員IDのない参加者は、必須参加者を満たさない（制約1）")
  void shouldNotSatisfyRequiredTeamByNameOnly() {
    givenRegistrable(team());

    assertRejectedAsBadRequest(
        command(
            PO_ID,
            List.of(po(), sm(), participant(null, "鈴木 開発者", ReviewParticipantRole.STAKEHOLDER))));
  }

  // ---- 制約2: 役割を正しく設定する（400） ----

  @Test
  @DisplayName("POの従業員を開発者の役割で登録したとき、IllegalArgumentExceptionとなる（メンバーリストにPOが含まれていても制約2）")
  void shouldRejectProductOwnerAsDeveloper() {
    givenRegistrable(team());

    assertRejectedAsBadRequest(
        command(
            PO_ID,
            List.of(
                participant(PO_ID, "山田 PO", ReviewParticipantRole.DEVELOPER), sm(), developer())));
  }

  @Test
  @DisplayName("SMの従業員をPOの役割で登録したとき、IllegalArgumentExceptionとなる（制約2）")
  void shouldRejectScrumMasterAsProductOwner() {
    givenRegistrable(team());

    assertRejectedAsBadRequest(
        command(
            PO_ID,
            List.of(
                po(),
                participant(SM_ID, "佐藤 SM", ReviewParticipantRole.PRODUCT_OWNER),
                developer())));
  }

  @Test
  @DisplayName("開発者の従業員をステークホルダーの役割で登録したとき、IllegalArgumentExceptionとなる（制約2）")
  void shouldRejectDeveloperAsStakeholder() {
    givenRegistrable(team());

    assertRejectedAsBadRequest(
        command(
            PO_ID,
            List.of(
                po(), sm(), participant(DEVELOPER_ID, "鈴木 開発者", ReviewParticipantRole.STAKEHOLDER))));
  }

  @Test
  @DisplayName("チーム外の従業員を開発者の役割で登録したとき、IllegalArgumentExceptionとなる（制約2）")
  void shouldRejectOutsiderAsDeveloper() {
    givenRegistrable(team());

    assertRejectedAsBadRequest(
        command(
            PO_ID,
            List.of(
                po(),
                sm(),
                developer(),
                participant(OUTSIDER_ID, "社外 一郎", ReviewParticipantRole.DEVELOPER))));
  }

  @Test
  @DisplayName("従業員IDのない新規参加者をPOの役割で登録したとき、IllegalArgumentExceptionとなる（制約2）")
  void shouldRejectNewParticipantAsProductOwner() {
    givenRegistrable(team());

    assertRejectedAsBadRequest(
        command(
            PO_ID,
            List.of(
                po(),
                sm(),
                developer(),
                participant(null, "外部 PO", ReviewParticipantRole.PRODUCT_OWNER))));
  }

  // ---- 同一性（参加者名の重複・同じ従業員の重複）（400） ----

  @Test
  @DisplayName("同じ名前の参加者を一度に2人登録したとき、IllegalArgumentExceptionとなる（INF-SR-02 の同一性）")
  void shouldRejectDuplicateNameInRequest() {
    givenRegistrable(team());

    assertRejectedAsBadRequest(
        command(
            PO_ID,
            List.of(
                po(),
                sm(),
                developer(),
                newStakeholder(),
                participant(null, "顧客 花子", ReviewParticipantRole.STAKEHOLDER))));
  }

  @Test
  @DisplayName("登録済みの参加者と同じ名前の参加者を登録したとき、IllegalArgumentExceptionとなり登録済みの参加者は変わらない")
  void shouldRejectNameDuplicatedWithRegistered() {
    ReviewParticipant registered =
        ReviewParticipant.create(
            SnowflakeId.of(9101L), null, "顧客 花子", ReviewParticipantRole.STAKEHOLDER, STARTED_AT);
    review.registerParticipants(List.of(registered), STARTED_AT);
    givenRegistrable(team());

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(review.getParticipants()).containsExactly(registered);
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("同じ従業員を一度に2回登録したとき、IllegalArgumentExceptionとなる")
  void shouldRejectDuplicateEmployeeInRequest() {
    givenRegistrable(team());

    assertRejectedAsBadRequest(
        command(
            PO_ID,
            List.of(
                po(),
                sm(),
                developer(),
                participant(DEVELOPER_ID, "鈴木 開発者（再掲）", ReviewParticipantRole.DEVELOPER))));
  }

  @Test
  @DisplayName("登録済みの参加者と同じ従業員を別の名前で登録したとき、IllegalArgumentExceptionとなり登録済みの参加者は変わらない")
  void shouldRejectEmployeeDuplicatedWithRegistered() {
    List<ReviewParticipant> registered =
        List.of(
            ReviewParticipant.create(
                SnowflakeId.of(9101L), PO_ID, "山田 PO", ReviewParticipantRole.PRODUCT_OWNER,
                STARTED_AT),
            ReviewParticipant.create(
                SnowflakeId.of(9102L), SM_ID, "佐藤 SM", ReviewParticipantRole.SCRUM_MASTER,
                STARTED_AT),
            ReviewParticipant.create(
                SnowflakeId.of(9103L), DEVELOPER_ID, "鈴木 開発者", ReviewParticipantRole.DEVELOPER,
                STARTED_AT));
    review.registerParticipants(registered, STARTED_AT);
    givenRegistrable(team());

    // 名前は登録済みと異なり、役割もチーム内の立場と一致し、制約1も登録済みで満たしている。
    // 拒否する理由は「同じ従業員の重複」だけになる。
    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        List.of(
                            participant(
                                DEVELOPER_ID, "鈴木 一郎", ReviewParticipantRole.DEVELOPER)))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(review.getParticipants()).containsExactlyElementsOf(registered);
    assertThat(review.getUpdatedAt()).isEqualTo(STARTED_AT);
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }
}
