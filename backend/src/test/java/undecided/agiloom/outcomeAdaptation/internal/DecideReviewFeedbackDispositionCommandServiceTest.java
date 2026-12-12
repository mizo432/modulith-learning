package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionDecided;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("フィードバック対応方針決定コマンドサービスの単体テスト（UC-SR-009）")
class DecideReviewFeedbackDispositionCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId OTHER_PO_ID = SnowflakeId.of(8011L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(8501L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId OTHER_REVIEW_ID = SnowflakeId.of(7002L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final SnowflakeId OTHER_REVIEW_FEEDBACK = SnowflakeId.of(9601L);
  private static final SnowflakeId MISSING_FEEDBACK = SnowflakeId.of(9999L);
  private static final SnowflakeId NEW_DISPOSITION_ID = SnowflakeId.of(9701L);
  private static final SnowflakeId EXISTING_DISPOSITION_ID = SnowflakeId.of(9702L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 15);
  private static final LocalDateTime EARLIER_DECIDED_AT = LocalDateTime.of(2026, 12, 12, 16, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 13, 14, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  private static final String REASON = "Product Goal の検索体験の改善に直結するため";
  private static final String TARGET = "顧客 花子";
  private static final String ITEMS = "並び順の対象画面と、関連度の判断基準";

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewFeedbackRepository reviewFeedbackRepository;
  @Mock private ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private DecideReviewFeedbackDispositionCommandService service;
  private SprintReview review;
  /** リポジトリに保存済みのフィードバック（ID → フィードバック）。 */
  private final Map<SnowflakeId, ReviewFeedback> feedbacks = new HashMap<>();
  /** リポジトリに保存済みの対応方針（フィードバック ID → 対応方針）。 */
  private final Map<SnowflakeId, ReviewFeedbackDisposition> dispositions = new HashMap<>();

  @BeforeEach
  void setUp() {
    service =
        new DecideReviewFeedbackDispositionCommandService(
            sprintReviewRepository,
            reviewFeedbackRepository,
            reviewFeedbackDispositionRepository,
            reviewTargetSprintQuery,
            scrumTeamRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
    // UC-SR-009 の前置条件は Sprint Review の状態を求めないため、開始直後（準備中）の Review を使う
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
    // UC-SR-009 の前置条件は UC-SR-008（分類）の完了を求めないため、未分類のフィードバックを使う（設計判断D8）
    storeFeedback(FEEDBACK_ID, REVIEW_ID);
    storeFeedback(OTHER_REVIEW_FEEDBACK, OTHER_REVIEW_ID);
    // 取得方法と保存方法（save か saveAndFlush か）は実装に任せるため、CrudRepository の契約どおりに振る舞う
    // テストダブルを lenient に用意する
    lenient()
        .when(reviewFeedbackRepository.findById(any()))
        .thenAnswer(i -> Optional.ofNullable(feedbacks.get(i.<SnowflakeId>getArgument(0))));
    lenient()
        .when(reviewFeedbackDispositionRepository.findByFeedbackId(any()))
        .thenAnswer(i -> Optional.ofNullable(dispositions.get(i.<SnowflakeId>getArgument(0))));
    lenient()
        .when(reviewFeedbackDispositionRepository.save(any(ReviewFeedbackDisposition.class)))
        .thenAnswer(i -> storeDisposition(i.getArgument(0)));
    lenient()
        .when(reviewFeedbackDispositionRepository.saveAndFlush(any(ReviewFeedbackDisposition.class)))
        .thenAnswer(i -> storeDisposition(i.getArgument(0)));
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_DISPOSITION_ID);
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

  private ReviewFeedbackDisposition storeDisposition(ReviewFeedbackDisposition disposition) {
    dispositions.put(disposition.getFeedbackId(), disposition);
    return disposition;
  }

  /** 既に決定済みの対応方針（追加情報を確認、保留状態）を保存しておく。 */
  private ReviewFeedbackDisposition givenAlreadyDecidedAsNeedInfo() {
    return storeDisposition(
        ReviewFeedbackDisposition.decide(
            EXISTING_DISPOSITION_ID,
            FEEDBACK_ID,
            ReviewFeedbackDispositionType.NEED_INFO,
            "背景が不明なため",
            TARGET,
            ITEMS,
            OTHER_PO_ID,
            EARLIER_DECIDED_AT));
  }

  private static DecideReviewFeedbackDispositionCommand command(
      SnowflakeId actorId,
      SnowflakeId feedbackId,
      ReviewFeedbackDispositionType type,
      String reason,
      @Nullable String confirmationTarget,
      @Nullable String confirmationItems) {
    return new DecideReviewFeedbackDispositionCommand(
        SPRINT_ID, feedbackId, actorId, type, reason, confirmationTarget, confirmationItems);
  }

  private static DecideReviewFeedbackDispositionCommand command(
      SnowflakeId actorId, ReviewFeedbackDispositionType type) {
    return type == ReviewFeedbackDispositionType.NEED_INFO
        ? command(actorId, FEEDBACK_ID, type, REASON, TARGET, ITEMS)
        : command(actorId, FEEDBACK_ID, type, REASON, null, null);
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

  /** 対象の存在と権限を満たし、入力とフィードバックの照合だけが結果を決める状態。 */
  private void givenDecidable() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(PO_ID, true);
  }

  private void assertNothingSavedOrPublished() {
    assertThat(dispositions).isEmpty();
    verify(reviewFeedbackDispositionRepository, never()).save(any());
    verify(reviewFeedbackDispositionRepository, never()).saveAndFlush(any());
    verifyNoInteractions(eventPublisher);
  }

  private List<ReviewFeedbackDispositionDecided> publishedEvents(int count) {
    ArgumentCaptor<ReviewFeedbackDispositionDecided> captor =
        ArgumentCaptor.forClass(ReviewFeedbackDispositionDecided.class);
    verify(eventPublisher, times(count)).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  // ---- 正常系（初回の決定） ----

  @Test
  @DisplayName("POが対応方針を決定したとき、新しいIDで対応方針・判断理由・判断者・Clockの現在時刻を保存し、そのIDを返す（基本フロー6〜9）")
  void shouldDecideDisposition() {
    givenDecidable();

    SnowflakeId id =
        service.execute(
            command(
                PO_ID, FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG, REASON, null, null));

    assertThat(id).isEqualTo(NEW_DISPOSITION_ID);
    ReviewFeedbackDisposition saved = dispositions.get(FEEDBACK_ID);
    assertThat(saved).isNotNull();
    assertThat(saved.getId()).isEqualTo(NEW_DISPOSITION_ID);
    assertThat(saved.getFeedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(saved.getDisposition()).isEqualTo(ReviewFeedbackDispositionType.ADD_BACKLOG);
    assertThat(saved.getReason()).isEqualTo(REASON);
    assertThat(saved.getDecidedBy()).isEqualTo(PO_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isNull();
  }

  @ParameterizedTest(name = "{0} を決定できる")
  @EnumSource(ReviewFeedbackDispositionType.class)
  @DisplayName("6種類の対応方針はいずれも決定でき、指定したenum定数のまま保存する（基本フロー6、INF-SR-13）")
  void shouldDecideEveryType(ReviewFeedbackDispositionType type) {
    givenDecidable();

    service.execute(command(PO_ID, type));

    assertThat(dispositions.get(FEEDBACK_ID).getDisposition()).isEqualTo(type);
  }

  @Test
  @DisplayName("追加情報を確認（NEED_INFO）を決定したとき、確認対象者と確認事項を保存する（代替フロー6b 保留状態）")
  void shouldSaveConfirmationForNeedInfo() {
    givenDecidable();

    service.execute(
        command(PO_ID, FEEDBACK_ID, ReviewFeedbackDispositionType.NEED_INFO, REASON, TARGET, ITEMS));

    ReviewFeedbackDisposition saved = dispositions.get(FEEDBACK_ID);
    assertThat(saved.getDisposition()).isEqualTo(ReviewFeedbackDispositionType.NEED_INFO);
    assertThat(saved.getConfirmationTarget()).isEqualTo(TARGET);
    assertThat(saved.getConfirmationItems()).isEqualTo(ITEMS);
  }

  @ParameterizedTest(name = "Sprint Reviewが {0} でも決定できる")
  @EnumSource(SprintReviewStatus.class)
  @DisplayName("Sprint Reviewの状態にかかわらず決定できる（前置条件はフィードバックの記録だけで、Reviewの状態を求めない、設計判断D7）")
  void shouldDecideRegardlessOfReviewStatus(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);
    givenDecidable();

    service.execute(command(PO_ID, ReviewFeedbackDispositionType.HOLD));

    assertThat(dispositions.get(FEEDBACK_ID).getDisposition())
        .isEqualTo(ReviewFeedbackDispositionType.HOLD);
  }

  @Test
  @DisplayName("決定したとき、ReviewFeedbackDispositionDecided（EVT-SR-009）を1回発行し、対応方針ID・フィードバックID・Review・Sprint・方針・理由・判断者・決定日時を持つ（後置条件3）")
  void shouldPublishDispositionDecided() {
    givenDecidable();

    service.execute(
        command(PO_ID, FEEDBACK_ID, ReviewFeedbackDispositionType.INVESTIGATE, REASON, null, null));

    ReviewFeedbackDispositionDecided event = publishedEvents(1).get(0);
    assertThat(event.dispositionId()).isEqualTo(NEW_DISPOSITION_ID);
    assertThat(event.feedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.disposition()).isEqualTo(ReviewFeedbackDispositionType.INVESTIGATE);
    assertThat(event.reason()).isEqualTo(REASON);
    assertThat(event.decidedBy()).isEqualTo(PO_ID);
    assertThat(event.decidedAt()).isEqualTo(FIXED_TIME);
  }

  // ---- 決め直し（フィードバックごとに 1 件） ----

  @Test
  @DisplayName("決定済みのフィードバックに決め直したとき、既存の対応方針を同じIDのまま上書きし、新しいIDを採番しない（INF-SR-06 単一性、設計判断D2）")
  void shouldRedecideExistingDisposition() {
    givenAlreadyDecidedAsNeedInfo();
    givenDecidable();

    SnowflakeId id =
        service.execute(
            command(PO_ID, FEEDBACK_ID, ReviewFeedbackDispositionType.HOLD, REASON, null, null));

    assertThat(id).isEqualTo(EXISTING_DISPOSITION_ID);
    verify(snowflakeIdGenerator, never()).nextIdValue();
    assertThat(dispositions).hasSize(1);
    ReviewFeedbackDisposition current = dispositions.get(FEEDBACK_ID);
    assertThat(current.getId()).isEqualTo(EXISTING_DISPOSITION_ID);
    assertThat(current.getDisposition()).isEqualTo(ReviewFeedbackDispositionType.HOLD);
    assertThat(current.getReason()).isEqualTo(REASON);
    assertThat(current.getDecidedBy()).isEqualTo(PO_ID);
    assertThat(current.getCreatedAt()).isEqualTo(EARLIER_DECIDED_AT);
    assertThat(current.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("NEED_INFOから別の方針に決め直したとき、確認対象者と確認事項はnullになる（設計判断D6）")
  void shouldClearConfirmationWhenRedecided() {
    givenAlreadyDecidedAsNeedInfo();
    givenDecidable();

    service.execute(
        command(PO_ID, FEEDBACK_ID, ReviewFeedbackDispositionType.ADD_BACKLOG, REASON, null, null));

    ReviewFeedbackDisposition current = dispositions.get(FEEDBACK_ID);
    assertThat(current.getConfirmationTarget()).isNull();
    assertThat(current.getConfirmationItems()).isNull();
  }

  @Test
  @DisplayName("決め直したときも、EVT-SR-009を1回発行し、既存の対応方針IDと新しい方針・決定日時を持つ（後置条件3）")
  void shouldPublishEventWhenRedecided() {
    givenAlreadyDecidedAsNeedInfo();
    givenDecidable();

    service.execute(
        command(PO_ID, FEEDBACK_ID, ReviewFeedbackDispositionType.NO_ACTION, REASON, null, null));

    ReviewFeedbackDispositionDecided event = publishedEvents(1).get(0);
    assertThat(event.dispositionId()).isEqualTo(EXISTING_DISPOSITION_ID);
    assertThat(event.disposition()).isEqualTo(ReviewFeedbackDispositionType.NO_ACTION);
    assertThat(event.decidedBy()).isEqualTo(PO_ID);
    assertThat(event.decidedAt()).isEqualTo(FIXED_TIME);
  }

  // ---- 400（判断理由・確認項目） ----

  @ParameterizedTest(name = "{0} で判断理由が空白なら拒否する")
  @EnumSource(ReviewFeedbackDispositionType.class)
  @DisplayName("判断理由が空白のとき、どの対応方針でもIllegalArgumentExceptionとなり、何も保存・発行しない（基本フロー7、制約2）")
  void shouldRejectBlankReasonForEveryType(ReviewFeedbackDispositionType type) {
    givenDecidable();
    String target = type == ReviewFeedbackDispositionType.NEED_INFO ? TARGET : null;
    String items = type == ReviewFeedbackDispositionType.NEED_INFO ? ITEMS : null;

    assertThatThrownBy(
            () -> service.execute(command(PO_ID, FEEDBACK_ID, type, " ", target, items)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("対応しない（NO_ACTION）を判断理由なしで決定したとき、IllegalArgumentExceptionとなり何も保存・発行しない（代替フロー6a）")
  void shouldRejectNoActionWithoutReason() {
    givenDecidable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID, FEEDBACK_ID, ReviewFeedbackDispositionType.NO_ACTION, "", null, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("NEED_INFOで確認対象者がないとき、IllegalArgumentExceptionとなり何も保存・発行しない（代替フロー6b）")
  void shouldRejectNeedInfoWithoutTarget() {
    givenDecidable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        FEEDBACK_ID,
                        ReviewFeedbackDispositionType.NEED_INFO,
                        REASON,
                        null,
                        ITEMS)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("NEED_INFOで確認事項がないとき、IllegalArgumentExceptionとなり何も保存・発行しない（代替フロー6b）")
  void shouldRejectNeedInfoWithoutItems() {
    givenDecidable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        FEEDBACK_ID,
                        ReviewFeedbackDispositionType.NEED_INFO,
                        REASON,
                        TARGET,
                        null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("NEED_INFO以外の方針で確認対象者を指定したとき、IllegalArgumentExceptionとなり何も保存・発行しない（設計判断D6）")
  void shouldRejectConfirmationForOtherType() {
    givenDecidable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID, FEEDBACK_ID, ReviewFeedbackDispositionType.HOLD, REASON, TARGET, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("決め直しで判断理由が空白のとき、IllegalArgumentExceptionとなり、既存の対応方針は変わらず何も発行しない")
  void shouldKeepExistingDispositionWhenRedecideRejected() {
    givenAlreadyDecidedAsNeedInfo();
    givenDecidable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID, FEEDBACK_ID, ReviewFeedbackDispositionType.NO_ACTION, " ", null, null)))
        .isInstanceOf(IllegalArgumentException.class);
    ReviewFeedbackDisposition current = dispositions.get(FEEDBACK_ID);
    assertThat(current.getDisposition()).isEqualTo(ReviewFeedbackDispositionType.NEED_INFO);
    assertThat(current.getUpdatedAt()).isNull();
    verifyNoInteractions(eventPublisher);
  }

  // ---- 404（対象の存在） ----

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenReviewNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(PO_ID, ReviewFeedbackDispositionType.HOLD)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(PO_ID, ReviewFeedbackDispositionType.HOLD)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("指定したフィードバックが存在しないとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenFeedbackMissing() {
    givenDecidable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        MISSING_FEEDBACK,
                        ReviewFeedbackDispositionType.HOLD,
                        REASON,
                        null,
                        null)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("別のSprint Reviewのフィードバックを指定したとき、EntityNotFoundExceptionとなり対応方針を保存しない")
  void shouldThrowNotFoundWhenFeedbackBelongsToOtherReview() {
    givenDecidable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        OTHER_REVIEW_FEEDBACK,
                        ReviewFeedbackDispositionType.HOLD,
                        REASON,
                        null,
                        null)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 403（PO のみ、制約3） ----

  @Test
  @DisplayName("操作者がチームのSMのとき、PO/SMの判定では許可される従業員でも権限エラーとなり何も保存・発行しない（制約3 POのみ）")
  void shouldRejectScrumMaster() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(SM_ID, false);
    // PO/SM 判定やメンバー判定を流用する誤った実装を通さないよう、それらの判定では許可される状態にする
    lenient()
        .when(scrumTeamRoleCheck.isProductOwnerOrScrumMaster(SCRUM_TEAM_ID, SM_ID))
        .thenReturn(true);
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, SM_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(command(SM_ID, ReviewFeedbackDispositionType.HOLD)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がチームの開発者のとき、権限エラーとなり何も保存・発行しない")
  void shouldRejectDeveloper() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, DEVELOPER_ID)).thenReturn(true);

    assertThatThrownBy(
            () -> service.execute(command(DEVELOPER_ID, ReviewFeedbackDispositionType.HOLD)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("ステークホルダー（チーム外）の従業員のとき、権限エラーとなり何も保存・発行しない")
  void shouldRejectStakeholder() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(STAKEHOLDER_ID, false);

    assertThatThrownBy(
            () -> service.execute(command(STAKEHOLDER_ID, ReviewFeedbackDispositionType.HOLD)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("POでない操作者が存在しないフィードバックを指定したとき、権限エラーを先に返す（判定順: 403 → フィードバックの404）")
  void shouldCheckPermissionBeforeFeedbackExistence() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        DEVELOPER_ID,
                        MISSING_FEEDBACK,
                        ReviewFeedbackDispositionType.HOLD,
                        REASON,
                        null,
                        null)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("POでない操作者が判断理由のない決定を送ったとき、権限エラーを先に返す（判定順: 403 → 入力の400）")
  void shouldCheckPermissionBeforeInputValidation() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        DEVELOPER_ID,
                        FEEDBACK_ID,
                        ReviewFeedbackDispositionType.NO_ACTION,
                        " ",
                        null,
                        null)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 409（同時の初回決定） ----

  @Test
  @DisplayName("同時の初回決定で一意制約に違反したとき、対応方針の競合を示すIllegalStateExceptionに変換し、何も発行しない（設計判断D9）")
  void shouldConvertUniqueViolationToConflict() {
    givenDecidable();
    // 一意制約違反は flush のときに検出されるため、saveAndFlush が違反を返す（設計判断D9）。
    // setUp の lenient な応答を呼び出さないよう、doThrow で上書きする
    doThrow(
            new DataIntegrityViolationException(
                "duplicate key value violates unique constraint"
                    + " \"uk_sprint_review_feedback_dispositions_feedback\""))
        .when(reviewFeedbackDispositionRepository)
        .saveAndFlush(any(ReviewFeedbackDisposition.class));

    assertThatThrownBy(() -> service.execute(command(PO_ID, ReviewFeedbackDispositionType.HOLD)))
        .isInstanceOf(IllegalStateException.class)
        // 既存の DataIntegrityViolation の 409 の理由（Sprint Review の開始の重複）と区別できる
        .hasMessageContaining("disposition")
        .hasMessageNotContaining("Sprint Review is already started")
        // DB のメッセージは応答に含めない
        .hasMessageNotContaining("uk_sprint_review_feedback_dispositions_feedback");
    verifyNoInteractions(eventPublisher);
  }
}
