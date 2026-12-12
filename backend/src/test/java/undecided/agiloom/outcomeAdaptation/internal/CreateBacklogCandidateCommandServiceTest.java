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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateCreated;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("バックログ候補作成コマンドサービスの単体テスト（UC-SR-010）")
class CreateBacklogCandidateCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(8501L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId OTHER_REVIEW_ID = SnowflakeId.of(7002L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final SnowflakeId OTHER_REVIEW_FEEDBACK = SnowflakeId.of(9601L);
  private static final SnowflakeId MISSING_FEEDBACK = SnowflakeId.of(9999L);
  private static final SnowflakeId DISPOSITION_ID = SnowflakeId.of(9701L);
  private static final SnowflakeId NEW_CANDIDATE_ID = SnowflakeId.of(9801L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 15);
  private static final LocalDateTime DECIDED_AT = LocalDateTime.of(2026, 12, 12, 16, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 13, 15, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  private static final String TITLE = "検索結果を関連度順に並べ替える";
  private static final String DESCRIPTION = "ステークホルダーの要望から作成した候補";
  private static final int PRIORITY = 2;

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewFeedbackRepository reviewFeedbackRepository;
  @Mock private ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository;
  @Mock private BacklogCandidateRepository backlogCandidateRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CreateBacklogCandidateCommandService service;
  private SprintReview review;
  /** リポジトリに保存済みのフィードバック（ID → フィードバック）。 */
  private final Map<SnowflakeId, ReviewFeedback> feedbacks = new HashMap<>();
  /** リポジトリに保存済みの対応方針（フィードバック ID → 対応方針）。 */
  private final Map<SnowflakeId, ReviewFeedbackDisposition> dispositions = new HashMap<>();
  /** 保存されたバックログ候補（保存の順）。 */
  private final List<BacklogCandidate> savedCandidates = new ArrayList<>();

  @BeforeEach
  void setUp() {
    service =
        new CreateBacklogCandidateCommandService(
            sprintReviewRepository,
            reviewFeedbackRepository,
            reviewFeedbackDispositionRepository,
            backlogCandidateRepository,
            reviewTargetSprintQuery,
            scrumTeamRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
    storeFeedback(FEEDBACK_ID, REVIEW_ID);
    storeFeedback(OTHER_REVIEW_FEEDBACK, OTHER_REVIEW_ID);
    // CrudRepository の契約どおりに振る舞うテストダブルを lenient に用意する
    lenient()
        .when(reviewFeedbackRepository.findById(any()))
        .thenAnswer(i -> Optional.ofNullable(feedbacks.get(i.<SnowflakeId>getArgument(0))));
    lenient()
        .when(reviewFeedbackDispositionRepository.findByFeedbackId(any()))
        .thenAnswer(i -> Optional.ofNullable(dispositions.get(i.<SnowflakeId>getArgument(0))));
    lenient()
        .when(backlogCandidateRepository.save(any(BacklogCandidate.class)))
        .thenAnswer(
            i -> {
              BacklogCandidate candidate = i.getArgument(0);
              savedCandidates.add(candidate);
              return candidate;
            });
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_CANDIDATE_ID);
  }

  private void storeFeedback(SnowflakeId feedbackId, SnowflakeId sprintReviewId) {
    feedbacks.put(
        feedbackId,
        ReviewFeedback.record(
            feedbackId,
            sprintReviewId,
            "検索結果の並び順を関連度順にしてほしい",
            "顧客 花子",
            null,
            List.of(),
            List.of(),
            STAKEHOLDER_ID,
            RECORDED_AT));
  }

  /** フィードバックに対応方針を決定済みにする（NEED_INFO なら確認項目をそろえる）。 */
  private void givenDisposition(SnowflakeId feedbackId, ReviewFeedbackDispositionType type) {
    boolean needInfo = type == ReviewFeedbackDispositionType.NEED_INFO;
    dispositions.put(
        feedbackId,
        ReviewFeedbackDisposition.decide(
            DISPOSITION_ID,
            feedbackId,
            type,
            "Product Goal の検索体験の改善に直結するため",
            needInfo ? "顧客 花子" : null,
            needInfo ? "利用場面" : null,
            PO_ID,
            DECIDED_AT));
  }

  private static CreateBacklogCandidateCommand command(
      SnowflakeId actorId,
      SnowflakeId feedbackId,
      BacklogCandidateType type,
      String title,
      @Nullable String description,
      int priority) {
    return new CreateBacklogCandidateCommand(
        SPRINT_ID, feedbackId, actorId, type, title, description, priority);
  }

  private static CreateBacklogCandidateCommand command(SnowflakeId actorId, SnowflakeId feedbackId) {
    return command(actorId, feedbackId, BacklogCandidateType.STORY, TITLE, DESCRIPTION, PRIORITY);
  }

  private void givenReview() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));
  }

  private void givenTarget() {
    when(reviewTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new ReviewTargetSprint(SPRINT_ID, SCRUM_TEAM_ID, true)));
  }

  private void givenActorIsProductOwner(SnowflakeId actorId, boolean productOwner) {
    when(scrumTeamRoleCheck.isProductOwner(SCRUM_TEAM_ID, actorId)).thenReturn(productOwner);
  }

  /** 対象の存在と権限を満たし、フィードバックの対応方針と入力だけが結果を決める状態。 */
  private void givenCreatable() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(PO_ID, true);
  }

  private void assertNothingSavedOrPublished() {
    assertThat(savedCandidates).isEmpty();
    verify(backlogCandidateRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  private List<BacklogCandidateCreated> publishedEvents(int count) {
    ArgumentCaptor<BacklogCandidateCreated> captor =
        ArgumentCaptor.forClass(BacklogCandidateCreated.class);
    verify(eventPublisher, times(count)).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("対応方針がADD_BACKLOGのフィードバックからPOが作成したとき、新しいIDで元のフィードバックID・種類・タイトル・説明・優先順位・Clockの現在時刻を保存し、そのIDを返す（基本フロー3〜9）")
  void shouldCreateCandidate() {
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG);
    givenCreatable();

    SnowflakeId id = service.execute(command(PO_ID, FEEDBACK_ID));

    assertThat(id).isEqualTo(NEW_CANDIDATE_ID);
    assertThat(savedCandidates).hasSize(1);
    BacklogCandidate saved = savedCandidates.get(0);
    assertThat(saved.getId()).isEqualTo(NEW_CANDIDATE_ID);
    assertThat(saved.getFeedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(saved.getType()).isEqualTo(BacklogCandidateType.STORY);
    assertThat(saved.getTitle()).isEqualTo(TITLE);
    assertThat(saved.getDescription()).isEqualTo(DESCRIPTION);
    assertThat(saved.getPriority()).isEqualTo(PRIORITY);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
  }

  @ParameterizedTest(name = "{0} の候補を作成できる")
  @EnumSource(BacklogCandidateType.class)
  @DisplayName("Story・Feature・Epicのいずれの種類でも作成でき、指定したenum定数のまま保存する（基本フロー3、代替フロー3a・3b）")
  void shouldCreateEveryType(BacklogCandidateType type) {
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG);
    givenCreatable();

    service.execute(command(PO_ID, FEEDBACK_ID, type, TITLE, null, PRIORITY));

    assertThat(savedCandidates).singleElement().extracting(BacklogCandidate::getType).isEqualTo(type);
  }

  @Test
  @DisplayName("同じフィードバックから2回作成したとき、候補は2件保存される（INF-SR-07 フィードバックとは多対1、計画R6）")
  void shouldAllowMultipleCandidatesFromSameFeedback() {
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG);
    givenCreatable();
    when(snowflakeIdGenerator.nextIdValue())
        .thenReturn(NEW_CANDIDATE_ID, SnowflakeId.of(9802L));

    service.execute(command(PO_ID, FEEDBACK_ID, BacklogCandidateType.EPIC, TITLE, null, 1));
    service.execute(command(PO_ID, FEEDBACK_ID, BacklogCandidateType.STORY, TITLE, null, 2));

    assertThat(savedCandidates)
        .extracting(BacklogCandidate::getId)
        .containsExactly(NEW_CANDIDATE_ID, SnowflakeId.of(9802L));
    assertThat(savedCandidates)
        .extracting(BacklogCandidate::getFeedbackId)
        .containsOnly(FEEDBACK_ID);
  }

  @Test
  @DisplayName("作成したとき、保存の後にBacklogCandidateCreated（EVT-SR-010）を1回発行し、候補ID・フィードバックID・Review・Sprint・種類・タイトル・説明・優先順位・作成日時を持つ（後置条件3）")
  void shouldPublishCandidateCreatedAfterSave() {
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG);
    givenCreatable();

    service.execute(
        command(PO_ID, FEEDBACK_ID, BacklogCandidateType.FEATURE, TITLE, DESCRIPTION, PRIORITY));

    InOrder order = inOrder(backlogCandidateRepository, eventPublisher);
    order.verify(backlogCandidateRepository).save(any(BacklogCandidate.class));
    order.verify(eventPublisher).publishEvent(any(BacklogCandidateCreated.class));
    BacklogCandidateCreated event = publishedEvents(1).get(0);
    assertThat(event.candidateId()).isEqualTo(NEW_CANDIDATE_ID);
    assertThat(event.feedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.type()).isEqualTo(BacklogCandidateType.FEATURE);
    assertThat(event.title()).isEqualTo(TITLE);
    assertThat(event.description()).isEqualTo(DESCRIPTION);
    assertThat(event.priority()).isEqualTo(PRIORITY);
    assertThat(event.createdAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("作成しても、フィードバックの対応方針は変更しない（対応方針の所有者はUC-SR-009）")
  void shouldNotModifyDisposition() {
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG);
    givenCreatable();

    service.execute(command(PO_ID, FEEDBACK_ID));

    verify(reviewFeedbackDispositionRepository, never()).save(any());
    verify(reviewFeedbackDispositionRepository, never()).saveAndFlush(any());
  }

  // ---- 409（対応方針が ADD_BACKLOG でない、前置条件2） ----

  @Test
  @DisplayName("対応方針が未決定のフィードバックのとき、IllegalStateExceptionとなり何も保存・発行しない（前置条件2）")
  void shouldRejectUndecidedFeedback() {
    givenCreatable();

    assertThatThrownBy(() -> service.execute(command(PO_ID, FEEDBACK_ID)))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
  }

  @ParameterizedTest(name = "対応方針が {0} なら拒否する")
  @EnumSource(
      value = ReviewFeedbackDispositionType.class,
      mode = EnumSource.Mode.EXCLUDE,
      names = "ADD_BACKLOG")
  @DisplayName("対応方針がADD_BACKLOG以外のとき、IllegalStateExceptionとなり何も保存・発行しない（前置条件2）")
  void shouldRejectOtherDisposition(ReviewFeedbackDispositionType type) {
    givenDisposition(FEEDBACK_ID, type);
    givenCreatable();

    assertThatThrownBy(() -> service.execute(command(PO_ID, FEEDBACK_ID)))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 400（入力） ----

  @Test
  @DisplayName("タイトルが空白のとき、IllegalArgumentExceptionとなり何も保存・発行しない（INF-SR-07 #4 必須）")
  void shouldRejectBlankTitle() {
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG);
    givenCreatable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(PO_ID, FEEDBACK_ID, BacklogCandidateType.STORY, " ", null, PRIORITY)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 404（対象の存在） ----

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenReviewNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(PO_ID, FEEDBACK_ID)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(PO_ID, FEEDBACK_ID)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("指定したフィードバックが存在しないとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenFeedbackMissing() {
    givenCreatable();

    assertThatThrownBy(() -> service.execute(command(PO_ID, MISSING_FEEDBACK)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("別のSprint Reviewのフィードバックを指定したとき、その対応方針がADD_BACKLOGでもEntityNotFoundExceptionとなり候補を保存しない")
  void shouldThrowNotFoundWhenFeedbackBelongsToOtherReview() {
    givenDisposition(OTHER_REVIEW_FEEDBACK, ReviewFeedbackDispositionType.ADD_BACKLOG);
    givenCreatable();

    assertThatThrownBy(() -> service.execute(command(PO_ID, OTHER_REVIEW_FEEDBACK)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 403（PO のみ、制約3） ----

  @Test
  @DisplayName("操作者がチームのSMのとき、PO/SMの判定では許可される従業員でも権限エラーとなり何も保存・発行しない（制約3 POのみ）")
  void shouldRejectScrumMaster() {
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG);
    givenReview();
    givenTarget();
    givenActorIsProductOwner(SM_ID, false);
    // PO/SM 判定やメンバー判定を流用する誤った実装を通さないよう、それらの判定では許可される状態にする
    lenient()
        .when(scrumTeamRoleCheck.isProductOwnerOrScrumMaster(SCRUM_TEAM_ID, SM_ID))
        .thenReturn(true);
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, SM_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(command(SM_ID, FEEDBACK_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がチームの開発者のとき、権限エラーとなり何も保存・発行しない（制約3）")
  void shouldRejectDeveloper() {
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG);
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, DEVELOPER_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(command(DEVELOPER_ID, FEEDBACK_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("ステークホルダー（チーム外）の従業員のとき、権限エラーとなり何も保存・発行しない（制約3）")
  void shouldRejectStakeholder() {
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG);
    givenReview();
    givenTarget();
    givenActorIsProductOwner(STAKEHOLDER_ID, false);

    assertThatThrownBy(() -> service.execute(command(STAKEHOLDER_ID, FEEDBACK_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 判定順（計画D6） ----

  @Test
  @DisplayName("POでない操作者が存在しないフィードバックを指定したとき、権限エラーを先に返す（判定順: 403 → フィードバックの404）")
  void shouldCheckPermissionBeforeFeedbackExistence() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);

    assertThatThrownBy(() -> service.execute(command(DEVELOPER_ID, MISSING_FEEDBACK)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("POでない操作者が対応方針未決定のフィードバックを指定したとき、権限エラーを先に返す（判定順: 403 → 状態の409）")
  void shouldCheckPermissionBeforeDisposition() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);

    assertThatThrownBy(() -> service.execute(command(DEVELOPER_ID, FEEDBACK_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("別のSprint Reviewの対応方針未決定のフィードバックを指定したとき、存在を明かさず404を先に返す（判定順: フィードバックの404 → 状態の409）")
  void shouldCheckFeedbackBeforeDisposition() {
    givenCreatable();

    assertThatThrownBy(() -> service.execute(command(PO_ID, OTHER_REVIEW_FEEDBACK)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("対応方針がADD_BACKLOGでないフィードバックに空白のタイトルを送ったとき、状態の不整合を先に返す（判定順: 409 → 入力の400）")
  void shouldCheckDispositionBeforeInputValidation() {
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.HOLD);
    givenCreatable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(PO_ID, FEEDBACK_ID, BacklogCandidateType.STORY, " ", null, PRIORITY)))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
  }
}
