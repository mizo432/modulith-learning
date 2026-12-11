package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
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
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRecorded;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;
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
@DisplayName("ステークホルダーフィードバック記録コマンドサービスの単体テスト（UC-SR-007）")
class RecordReviewFeedbackCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId STAKEHOLDER_EMPLOYEE_ID = SnowflakeId.of(8501L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 12, 10, 15);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  private static final String CONTENT = "検索結果の並び順を関連度順にしてほしい";
  private static final String SPEAKER = "顧客 花子";
  private static final String SUPPLEMENT = "次のSprintで検討";
  private static final List<ReviewFeedbackRelatedItem> RELATED_ITEMS =
      List.of(
          new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L)),
          new ReviewFeedbackRelatedItem(
              ReviewFeedbackRelatedItemType.FEATURE, SnowflakeId.of(3101L)),
          new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.EPIC, SnowflakeId.of(3201L)));
  private static final List<String> ATTACHMENTS =
      List.of("https://example.com/slides.pdf", "/shared/review/memo.txt");

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewFeedbackRepository reviewFeedbackRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RecordReviewFeedbackCommandService service;
  private SprintReview review;

  @BeforeEach
  void setUp() {
    service =
        new RecordReviewFeedbackCommandService(
            sprintReviewRepository,
            reviewFeedbackRepository,
            reviewTargetSprintQuery,
            scrumTeamRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
    // 現在の公開操作では開催中へ遷移できないため、状態だけを直接設定する
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
  }

  private static RecordReviewFeedbackCommand command(
      SnowflakeId actorId,
      String content,
      String speaker,
      List<ReviewFeedbackRelatedItem> relatedItems) {
    return new RecordReviewFeedbackCommand(
        SPRINT_ID, actorId, content, speaker, SUPPLEMENT, relatedItems, ATTACHMENTS);
  }

  private static RecordReviewFeedbackCommand validCommand() {
    return command(ACTOR_ID, CONTENT, SPEAKER, RELATED_ITEMS);
  }

  private void givenReview() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));
  }

  private void givenTarget() {
    when(reviewTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new ReviewTargetSprint(SPRINT_ID, SCRUM_TEAM_ID, true)));
  }

  private void givenActorIsPoOrSm(SnowflakeId actorId, boolean poOrSm) {
    // PO/SM でなくても STAKEHOLDER の参加者なら記録できるため、判定の順序は実装に任せて lenient にする
    lenient()
        .when(scrumTeamRoleCheck.isProductOwnerOrScrumMaster(SCRUM_TEAM_ID, actorId))
        .thenReturn(poOrSm);
  }

  /** 権限と状態は満たし、入力の照合だけが結果を決める状態。 */
  private void givenRecordable() {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(ACTOR_ID, true);
  }

  private void givenSavable() {
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(FEEDBACK_ID);
    when(reviewFeedbackRepository.save(any(ReviewFeedback.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private void registerParticipant(SnowflakeId employeeId, ReviewParticipantRole role) {
    // 参加者の登録は準備中・準備完了でしかできないため、登録の間だけ状態を戻す
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.PREPARED);
    review.registerParticipants(
        List.of(
            ReviewParticipant.create(
                SnowflakeId.of(9101L), employeeId, "顧客 花子", role, STARTED_AT)),
        STARTED_AT);
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
  }

  private void assertNothingSavedOrPublished() {
    verify(reviewFeedbackRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("PO/SMが記録したとき、内容・発言者・補足・関連・添付・記録者・Clockの現在時刻をSprint Reviewに紐付けて保存し、フィードバックのIDを返す（基本フロー2〜8、後置条件1・2）")
  void shouldSaveFeedbackLinkedToSprintReview() {
    givenRecordable();
    givenSavable();

    SnowflakeId id = service.execute(validCommand());

    assertThat(id).isEqualTo(FEEDBACK_ID);
    ArgumentCaptor<ReviewFeedback> captor = ArgumentCaptor.forClass(ReviewFeedback.class);
    verify(reviewFeedbackRepository).save(captor.capture());
    ReviewFeedback saved = captor.getValue();
    assertThat(saved.getId()).isEqualTo(FEEDBACK_ID);
    assertThat(saved.getSprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(saved.getContent()).isEqualTo(CONTENT);
    assertThat(saved.getSpeaker()).isEqualTo(SPEAKER);
    assertThat(saved.getSupplement()).isEqualTo(SUPPLEMENT);
    assertThat(saved.getRelatedItems()).containsExactlyElementsOf(RELATED_ITEMS);
    assertThat(saved.getAttachments()).containsExactlyElementsOf(ATTACHMENTS);
    assertThat(saved.getRecordedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getRecordedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("記録したとき、Sprint Review本体（sprint_reviews）は保存し直さない（フィードバックは別の集約）")
  void shouldNotSaveSprintReview() {
    givenRecordable();
    givenSavable();

    service.execute(validCommand());

    verify(sprintReviewRepository, never()).save(any());
  }

  @Test
  @DisplayName("関連を指定しないとき、関連なしで保存できる（代替フロー4a、制約1）")
  void shouldSaveWithoutRelatedItems() {
    givenRecordable();
    givenSavable();

    service.execute(command(ACTOR_ID, CONTENT, SPEAKER, List.of()));

    ArgumentCaptor<ReviewFeedback> captor = ArgumentCaptor.forClass(ReviewFeedback.class);
    verify(reviewFeedbackRepository).save(captor.capture());
    assertThat(captor.getValue().getRelatedItems()).isEmpty();
  }

  @Test
  @DisplayName("記録したとき、保存の後にReviewFeedbackRecorded（EVT-SR-007）を1回発行し、feedbackIdは保存したIDと一致する（後置条件3）")
  void shouldPublishReviewFeedbackRecordedAfterSave() {
    givenRecordable();
    givenSavable();

    service.execute(validCommand());

    InOrder order = inOrder(reviewFeedbackRepository, eventPublisher);
    order.verify(reviewFeedbackRepository).save(any(ReviewFeedback.class));
    ArgumentCaptor<ReviewFeedbackRecorded> captor =
        ArgumentCaptor.forClass(ReviewFeedbackRecorded.class);
    order.verify(eventPublisher).publishEvent(captor.capture());
    ReviewFeedbackRecorded event = captor.getValue();
    assertThat(event.feedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.content()).isEqualTo(CONTENT);
    assertThat(event.speaker()).isEqualTo(SPEAKER);
    assertThat(event.relatedItems()).containsExactlyElementsOf(RELATED_ITEMS);
    assertThat(event.recordedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.recordedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("PO/SMでなくても、STAKEHOLDERとして登録されたReview参加者の従業員なら記録できる（関連アクター ACT-05 ステークホルダー）")
  void shouldAllowStakeholderParticipant() {
    registerParticipant(STAKEHOLDER_EMPLOYEE_ID, ReviewParticipantRole.STAKEHOLDER);
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(STAKEHOLDER_EMPLOYEE_ID, false);
    givenSavable();

    SnowflakeId id =
        service.execute(command(STAKEHOLDER_EMPLOYEE_ID, CONTENT, SPEAKER, RELATED_ITEMS));

    assertThat(id).isEqualTo(FEEDBACK_ID);
    ArgumentCaptor<ReviewFeedback> captor = ArgumentCaptor.forClass(ReviewFeedback.class);
    verify(reviewFeedbackRepository).save(captor.capture());
    assertThat(captor.getValue().getRecordedBy()).isEqualTo(STAKEHOLDER_EMPLOYEE_ID);
  }

  // ---- 404・403・409（判定順） ----

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、EntityNotFoundExceptionとなり何も保存しない")
  void shouldThrowNotFoundWhenReviewNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり何も保存しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がチームの開発者（PO/SMでもSTAKEHOLDER参加者でもない）のとき、権限エラーとなり何も保存しない")
  void shouldRejectDeveloper() {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(ACTOR_ID, false);
    // チームのメンバーであっても、PO/SM・ステークホルダーでなければ記録できない
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, ACTOR_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("Review参加者でも役割がSTAKEHOLDERでなければ、PO/SMでない限り権限エラーとなる（役割はenum定数で判定、ADR-003）")
  void shouldRejectNonStakeholderParticipant() {
    registerParticipant(ACTOR_ID, ReviewParticipantRole.DEVELOPER);
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(ACTOR_ID, false);

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("従業員IDを持たない（新規に入力した）ステークホルダー参加者がいても、操作者がその参加者とは判定されない")
  void shouldRejectWhenStakeholderParticipantHasNoEmployeeId() {
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.PREPARED);
    review.registerParticipants(
        List.of(
            ReviewParticipant.create(
                SnowflakeId.of(9101L),
                null,
                "顧客 花子",
                ReviewParticipantRole.STAKEHOLDER,
                STARTED_AT)),
        STARTED_AT);
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(ACTOR_ID, false);

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("権限のない操作者が完了したReviewに記録しようとしたとき、権限エラーを先に返す（判定順: 403 → 409）")
  void shouldCheckPermissionBeforeStatus() {
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.COMPLETED);
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(ACTOR_ID, false);

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @ParameterizedTest(name = "{0} のSprint Reviewにはフィードバックを記録できない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "PREPARING", "PREPARED", "COMPLETED"})
  @DisplayName("開催中以外のReviewに記録したとき、IllegalStateExceptionとなり何も保存しない（前置条件「実施中」）")
  void shouldRejectWhenNotInProgress(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);
    givenRecordable();

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("準備完了のReviewに内容が空白のフィードバックを送ったとき、状態不整合（409）を先に返す（判定順: 409 → 入力の400）")
  void shouldCheckStatusBeforeInputValidation() {
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.PREPARED);
    givenRecordable();

    assertThatThrownBy(() -> service.execute(command(ACTOR_ID, " ", SPEAKER, List.of())))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 入力の照合（400） ----

  @Test
  @DisplayName("内容が空白のとき、IllegalArgumentExceptionとなり何も保存しない")
  void shouldRejectBlankContent() {
    givenRecordable();

    assertThatThrownBy(() -> service.execute(command(ACTOR_ID, " ", SPEAKER, List.of())))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("発言者が空白のとき、IllegalArgumentExceptionとなり何も保存しない（制約3）")
  void shouldRejectBlankSpeaker() {
    givenRecordable();

    assertThatThrownBy(() -> service.execute(command(ACTOR_ID, CONTENT, " ", List.of())))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同じ種別・IDの関連が重複するとき、IllegalArgumentExceptionとなり何も保存しない")
  void shouldRejectDuplicateRelatedItems() {
    givenRecordable();
    ReviewFeedbackRelatedItem story =
        new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L));

    assertThatThrownBy(
            () -> service.execute(command(ACTOR_ID, CONTENT, SPEAKER, List.of(story, story))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }
}
