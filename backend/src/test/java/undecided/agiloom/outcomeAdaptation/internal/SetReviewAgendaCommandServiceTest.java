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
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgenda;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgendaSet;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgendaType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Review議題設定コマンドサービスの単体テスト（UC-SR-004）")
class SetReviewAgendaCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId AGENDA_ID_1 = SnowflakeId.of(9001L);
  private static final SnowflakeId AGENDA_ID_2 = SnowflakeId.of(9002L);
  private static final SnowflakeId AGENDA_ID_3 = SnowflakeId.of(9003L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 11, 15, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  private static final String GOAL = "Sprint Goalの確認";
  private static final String DEMO = "成果デモ";
  private static final String FEEDBACK = "フィードバック";

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private SetReviewAgendaCommandService service;
  private SprintReview review;

  @BeforeEach
  void setUp() {
    service =
        new SetReviewAgendaCommandService(
            sprintReviewRepository,
            reviewTargetSprintQuery,
            scrumTeamRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
  }

  private static SetReviewAgendaCommand.AgendaItem item(
      ReviewAgendaType type, String title, @Nullable String description) {
    return new SetReviewAgendaCommand.AgendaItem(type, title, description);
  }

  private static SetReviewAgendaCommand command(List<SetReviewAgendaCommand.AgendaItem> items) {
    return new SetReviewAgendaCommand(SPRINT_ID, ACTOR_ID, items);
  }

  /** 必須議題（Sprint Goalの確認・成果デモ）とその他の議題を並べた、受け付けられる議題一覧。 */
  private static SetReviewAgendaCommand validCommand() {
    return command(
        List.of(
            item(ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, "ゴールの達成度"),
            item(ReviewAgendaType.INCREMENT_DEMO, DEMO, null),
            item(ReviewAgendaType.OTHER, FEEDBACK, "意見交換")));
  }

  private void givenReview() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));
  }

  private void givenTarget() {
    when(reviewTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new ReviewTargetSprint(SPRINT_ID, SCRUM_TEAM_ID, true)));
  }

  private void givenActorIsPoOrSm(boolean poOrSm) {
    when(scrumTeamRoleCheck.isProductOwnerOrScrumMaster(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(poOrSm);
  }

  /** 状態と権限は満たし、入力の照合だけが結果を決める状態。 */
  private void givenSettable() {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(true);
  }

  private void givenSavable() {
    givenSettable();
    // 採番の回数（新しい議題だけか、全議題か）は実装に任せるため lenient にする
    lenient()
        .when(snowflakeIdGenerator.nextIdValue())
        .thenReturn(AGENDA_ID_1, AGENDA_ID_2, AGENDA_ID_3);
    when(sprintReviewRepository.save(any(SprintReview.class))).thenAnswer(i -> i.getArgument(0));
  }

  private void assertNothingSetSavedOrPublished() {
    assertThat(review.getAgendaItems()).isEmpty();
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("PO/SMが議題を設定したとき、議題を一覧の並び順（1から）で保存してReviewのIDを返す（基本フロー2〜6、後置条件1）")
  void shouldSaveAgendaInRequestOrder() {
    givenSavable();

    SnowflakeId id = service.execute(validCommand());

    assertThat(id).isEqualTo(REVIEW_ID);
    ArgumentCaptor<SprintReview> captor = ArgumentCaptor.forClass(SprintReview.class);
    verify(sprintReviewRepository).save(captor.capture());
    assertThat(captor.getValue().getAgendaItems())
        .extracting(
            ReviewAgenda::getAgendaType,
            ReviewAgenda::getTitle,
            ReviewAgenda::getDisplayOrder,
            ReviewAgenda::getDescription,
            ReviewAgenda::getCreatedAt)
        .containsExactly(
            tuple(ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 1, "ゴールの達成度", FIXED_TIME),
            tuple(ReviewAgendaType.INCREMENT_DEMO, DEMO, 2, null, FIXED_TIME),
            tuple(ReviewAgendaType.OTHER, FEEDBACK, 3, "意見交換", FIXED_TIME));
  }

  @Test
  @DisplayName("初めて議題を設定したとき、各議題のIDはSnowflake IDで採番する")
  void shouldAssignSnowflakeIdsToNewAgenda() {
    givenSavable();

    service.execute(validCommand());

    assertThat(review.getAgendaItems())
        .extracting(ReviewAgenda::getId)
        .containsExactlyInAnyOrder(AGENDA_ID_1, AGENDA_ID_2, AGENDA_ID_3);
  }

  @Test
  @DisplayName("議題を設定したとき、保存の後に議題1件ごとにReviewAgendaSet（EVT-SR-004）を1回発行する（後置条件2）")
  void shouldPublishReviewAgendaSetPerAgendaAfterSave() {
    givenSavable();

    service.execute(validCommand());

    InOrder order = inOrder(sprintReviewRepository, eventPublisher);
    order.verify(sprintReviewRepository).save(any(SprintReview.class));
    ArgumentCaptor<ReviewAgendaSet> captor = ArgumentCaptor.forClass(ReviewAgendaSet.class);
    order.verify(eventPublisher, times(3)).publishEvent(captor.capture());
    List<ReviewAgendaSet> events = captor.getAllValues();
    assertThat(events)
        .extracting(
            ReviewAgendaSet::agendaType,
            ReviewAgendaSet::title,
            ReviewAgendaSet::description,
            ReviewAgendaSet::displayOrder)
        .containsExactlyInAnyOrder(
            tuple(ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, "ゴールの達成度", 1),
            tuple(ReviewAgendaType.INCREMENT_DEMO, DEMO, null, 2),
            tuple(ReviewAgendaType.OTHER, FEEDBACK, "意見交換", 3));
    assertThat(events)
        .allSatisfy(
            event -> {
              assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
              assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
              assertThat(event.setBy()).isEqualTo(ACTOR_ID);
              assertThat(event.setAt()).isEqualTo(FIXED_TIME);
            });
    // イベントの agendaId は保存した議題の ID と一致する
    assertThat(events)
        .extracting(ReviewAgendaSet::agendaId)
        .containsExactlyInAnyOrderElementsOf(
            review.getAgendaItems().stream().map(ReviewAgenda::getId).toList());
  }

  @Test
  @DisplayName("設定済みの議題を並べ替えて再設定したとき、既存の議題のIDを保ち、イベントのagendaIdも既存のIDになる（代替フロー3a）")
  void shouldKeepExistingAgendaIdsOnReset() {
    SnowflakeId existingGoalId = SnowflakeId.of(8001L);
    SnowflakeId existingDemoId = SnowflakeId.of(8002L);
    review.setAgenda(
        List.of(
            ReviewAgenda.create(
                existingGoalId, ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 1, null, STARTED_AT),
            ReviewAgenda.create(
                existingDemoId, ReviewAgendaType.INCREMENT_DEMO, DEMO, 2, null, STARTED_AT)),
        STARTED_AT);
    givenSavable();

    service.execute(
        command(
            List.of(
                item(ReviewAgendaType.INCREMENT_DEMO, DEMO, null),
                item(ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, null))));

    assertThat(review.getAgendaItems())
        .extracting(ReviewAgenda::getTitle, ReviewAgenda::getDisplayOrder, ReviewAgenda::getId)
        .containsExactly(tuple(DEMO, 1, existingDemoId), tuple(GOAL, 2, existingGoalId));
    ArgumentCaptor<ReviewAgendaSet> captor = ArgumentCaptor.forClass(ReviewAgendaSet.class);
    verify(eventPublisher, times(2)).publishEvent(captor.capture());
    assertThat(captor.getAllValues())
        .extracting(ReviewAgendaSet::title, ReviewAgendaSet::displayOrder, ReviewAgendaSet::agendaId)
        .containsExactlyInAnyOrder(tuple(DEMO, 1, existingDemoId), tuple(GOAL, 2, existingGoalId));
  }

  @Test
  @DisplayName("準備完了のSprint Reviewにも議題を設定でき、状態は準備完了のまま")
  void shouldSetAgendaWhilePrepared() {
    review.prepare(null, List.of(), List.of(), STARTED_AT);
    givenSavable();

    service.execute(validCommand());

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARED);
    assertThat(review.getAgendaItems()).hasSize(3);
  }

  @Test
  @DisplayName("必須議題は区分で判定し、議題名が既定と異なっても区分があれば設定できる（ADR-003）")
  void shouldAcceptRequiredTypesWithDifferentTitles() {
    givenSavable();

    service.execute(
        command(
            List.of(
                item(ReviewAgendaType.SPRINT_GOAL_CHECK, "ゴールの振り返り", null),
                item(ReviewAgendaType.INCREMENT_DEMO, "インクリメントのデモ", null))));

    assertThat(review.getAgendaItems())
        .extracting(ReviewAgenda::getAgendaType)
        .containsExactly(ReviewAgendaType.SPRINT_GOAL_CHECK, ReviewAgendaType.INCREMENT_DEMO);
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
  @DisplayName("対象Sprintが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり何も保存しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSetSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がチームの開発者（PO/SMでないメンバー）のとき、権限エラーとなり何も保存しない（関連アクター ACT-02・ACT-03）")
  void shouldRejectDeveloper() {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(false);
    // チームのメンバーであっても、PO/SM でなければ設定できない
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, ACTOR_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSetSavedOrPublished();
  }

  @Test
  @DisplayName("PO/SMでない操作者が完了したReviewに議題を設定しようとしたとき、権限エラーを先に返す（判定順: 403 → 409）")
  void shouldCheckPermissionBeforeStatus() {
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.COMPLETED);
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(false);

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @ParameterizedTest(name = "{0} のSprint Reviewには議題を設定できない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "IN_PROGRESS", "COMPLETED"})
  @DisplayName("準備中・準備完了以外のReviewに議題を設定したとき、IllegalStateExceptionとなり何も保存しない")
  void shouldRejectWhenNotSettable(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);
    givenSettable();

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSetSavedOrPublished();
  }

  @Test
  @DisplayName("完了したReviewに必須議題のない一覧を送ったとき、状態不整合（409）を先に返す（判定順: 409 → 入力の400）")
  void shouldCheckStatusBeforeInputValidation() {
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.COMPLETED);
    givenSettable();

    assertThatThrownBy(
            () -> service.execute(command(List.of(item(ReviewAgendaType.OTHER, FEEDBACK, null)))))
        .isInstanceOf(IllegalStateException.class);
  }

  // ---- 入力の照合（400） ----

  @Test
  @DisplayName("Sprint Goalの確認（SPRINT_GOAL_CHECK）の議題がないとき、IllegalArgumentExceptionとなり何も保存しない（制約1）")
  void shouldRejectMissingSprintGoalCheck() {
    givenSettable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        List.of(
                            item(ReviewAgendaType.INCREMENT_DEMO, DEMO, null),
                            item(ReviewAgendaType.OTHER, FEEDBACK, null)))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSetSavedOrPublished();
  }

  @Test
  @DisplayName("成果デモ（INCREMENT_DEMO）の議題がないとき、IllegalArgumentExceptionとなり何も保存しない（制約1）")
  void shouldRejectMissingIncrementDemo() {
    givenSettable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        List.of(
                            item(ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, null),
                            item(ReviewAgendaType.OTHER, FEEDBACK, null)))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSetSavedOrPublished();
  }

  @Test
  @DisplayName("議題名が「Sprint Goalの確認」「成果デモ」でも区分がOTHERなら必須議題とみなさず、IllegalArgumentExceptionとなる（ADR-003 名前で判定しない）")
  void shouldNotTreatTitlesAsRequiredTypes() {
    givenSettable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        List.of(
                            item(ReviewAgendaType.OTHER, GOAL, null),
                            item(ReviewAgendaType.OTHER, DEMO, null)))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSetSavedOrPublished();
  }

  @Test
  @DisplayName("議題が1件もないとき、必須議題がないためIllegalArgumentExceptionとなり何も保存しない")
  void shouldRejectEmptyAgenda() {
    givenSettable();

    assertThatThrownBy(() -> service.execute(command(List.of())))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSetSavedOrPublished();
  }

  @Test
  @DisplayName("同じ議題名が重複するとき、IllegalArgumentExceptionとなり何も保存しない（INF-SR-03 の同一性）")
  void shouldRejectDuplicateTitle() {
    givenSettable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        List.of(
                            item(ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, null),
                            item(ReviewAgendaType.INCREMENT_DEMO, DEMO, null),
                            item(ReviewAgendaType.OTHER, FEEDBACK, "1回目"),
                            item(ReviewAgendaType.OTHER, FEEDBACK, "2回目")))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSetSavedOrPublished();
  }

  @Test
  @DisplayName("入力が不正なとき、設定済みの議題は変わらない（何も変更しない）")
  void shouldKeepExistingAgendaWhenInputInvalid() {
    review.setAgenda(
        List.of(
            ReviewAgenda.create(
                SnowflakeId.of(8001L), ReviewAgendaType.SPRINT_GOAL_CHECK, GOAL, 1, null, STARTED_AT),
            ReviewAgenda.create(
                SnowflakeId.of(8002L), ReviewAgendaType.INCREMENT_DEMO, DEMO, 2, null, STARTED_AT)),
        STARTED_AT);
    givenSettable();

    assertThatThrownBy(
            () -> service.execute(command(List.of(item(ReviewAgendaType.OTHER, FEEDBACK, null)))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(review.getAgendaItems())
        .extracting(ReviewAgenda::getTitle, ReviewAgenda::getDisplayOrder)
        .containsExactly(tuple(GOAL, 1), tuple(DEMO, 2));
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }
}
