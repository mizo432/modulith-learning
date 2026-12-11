package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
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
import org.springframework.test.util.ReflectionTestUtils;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackCategory;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackClassified;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipant;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("フィードバック分類コマンドサービスの単体テスト（UC-SR-008）")
class ClassifyReviewFeedbackCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(8501L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId OTHER_REVIEW_ID = SnowflakeId.of(7002L);
  private static final SnowflakeId FEEDBACK_1 = SnowflakeId.of(9501L);
  private static final SnowflakeId FEEDBACK_2 = SnowflakeId.of(9502L);
  private static final SnowflakeId FEEDBACK_3 = SnowflakeId.of(9503L);
  private static final SnowflakeId OTHER_REVIEW_FEEDBACK = SnowflakeId.of(9601L);
  private static final SnowflakeId MISSING_FEEDBACK = SnowflakeId.of(9999L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 15);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 13, 14, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewFeedbackRepository reviewFeedbackRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private ApplicationEventPublisher eventPublisher;

  private ClassifyReviewFeedbackCommandService service;
  private SprintReview review;
  /** リポジトリに保存済みのフィードバック（ID → フィードバック）。 */
  private final Map<SnowflakeId, ReviewFeedback> stored = new HashMap<>();

  @BeforeEach
  void setUp() {
    service =
        new ClassifyReviewFeedbackCommandService(
            sprintReviewRepository,
            reviewFeedbackRepository,
            reviewTargetSprintQuery,
            scrumTeamRoleCheck,
            eventPublisher,
            FIXED_CLOCK);
    // UC-SR-008 の前置条件は Sprint Review の状態を求めないため、開始直後（準備中）の Review を使う
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
    store(FEEDBACK_1, REVIEW_ID);
    store(FEEDBACK_2, REVIEW_ID);
    store(FEEDBACK_3, REVIEW_ID);
    store(OTHER_REVIEW_FEEDBACK, OTHER_REVIEW_ID);
    // 取得方法（1 件ずつか、まとめてか）と保存の有無は実装に任せるため、CrudRepository の契約どおりに振る舞う
    // テストダブルを lenient に用意する。findAllById は見つかったものだけを返す
    lenient()
        .when(reviewFeedbackRepository.findById(any()))
        .thenAnswer(i -> Optional.ofNullable(stored.get(i.<SnowflakeId>getArgument(0))));
    lenient()
        .when(reviewFeedbackRepository.findAllById(any()))
        .thenAnswer(
            i -> {
              List<ReviewFeedback> found = new ArrayList<>();
              for (SnowflakeId id : i.<Iterable<SnowflakeId>>getArgument(0)) {
                ReviewFeedback feedback = stored.get(id);
                if (feedback != null) {
                  found.add(feedback);
                }
              }
              return found;
            });
    lenient()
        .when(reviewFeedbackRepository.save(any(ReviewFeedback.class)))
        .thenAnswer(i -> i.getArgument(0));
    lenient()
        .when(reviewFeedbackRepository.saveAll(any()))
        .thenAnswer(i -> i.getArgument(0));
  }

  private void store(SnowflakeId feedbackId, SnowflakeId sprintReviewId) {
    stored.put(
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

  private ReviewFeedback feedback(SnowflakeId id) {
    return stored.get(id);
  }

  private static ClassifyReviewFeedbackCommand command(
      SnowflakeId actorId, List<SnowflakeId> feedbackIds, ReviewFeedbackCategory category) {
    return new ClassifyReviewFeedbackCommand(SPRINT_ID, actorId, feedbackIds, category);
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
  private void givenClassifiable() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(PO_ID, true);
  }

  private void assertAllUnclassified() {
    for (ReviewFeedback feedback : stored.values()) {
      assertThat(feedback.getCategory()).as("feedback %s", feedback.getId().value()).isNull();
      assertThat(feedback.getClassifiedAt()).isNull();
    }
  }

  private void assertNothingChangedOrPublished() {
    assertAllUnclassified();
    verifyNoInteractions(eventPublisher);
  }

  private List<ReviewFeedbackClassified> publishedEvents(int count) {
    ArgumentCaptor<ReviewFeedbackClassified> captor =
        ArgumentCaptor.forClass(ReviewFeedbackClassified.class);
    verify(eventPublisher, times(count)).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("POが1件を分類したとき、そのフィードバックに分類とClockの現在時刻を設定し、分類したIDを返す（基本フロー5〜7）")
  void shouldClassifySingleFeedback() {
    givenClassifiable();

    List<SnowflakeId> ids =
        service.execute(command(PO_ID, List.of(FEEDBACK_1), ReviewFeedbackCategory.BUG));

    assertThat(ids).containsExactly(FEEDBACK_1);
    assertThat(feedback(FEEDBACK_1).getCategory()).isEqualTo(ReviewFeedbackCategory.BUG);
    assertThat(feedback(FEEDBACK_1).getClassifiedAt()).isEqualTo(FIXED_TIME);
    // 指定しなかったフィードバックは未分類のまま
    assertThat(feedback(FEEDBACK_2).getCategory()).isNull();
    assertThat(feedback(FEEDBACK_3).getCategory()).isNull();
  }

  @Test
  @DisplayName("複数のフィードバックを指定したとき、すべてに同じ分類を適用し、指定した順にIDを返す（代替フロー2a 一括分類）")
  void shouldClassifyFeedbacksInBulk() {
    givenClassifiable();

    List<SnowflakeId> ids =
        service.execute(
            command(PO_ID, List.of(FEEDBACK_3, FEEDBACK_1), ReviewFeedbackCategory.UI_UX));

    assertThat(ids).containsExactly(FEEDBACK_3, FEEDBACK_1);
    assertThat(feedback(FEEDBACK_1).getCategory()).isEqualTo(ReviewFeedbackCategory.UI_UX);
    assertThat(feedback(FEEDBACK_3).getCategory()).isEqualTo(ReviewFeedbackCategory.UI_UX);
    assertThat(feedback(FEEDBACK_1).getClassifiedAt()).isEqualTo(FIXED_TIME);
    assertThat(feedback(FEEDBACK_3).getClassifiedAt()).isEqualTo(FIXED_TIME);
    assertThat(feedback(FEEDBACK_2).getCategory()).isNull();
  }

  @Test
  @DisplayName("分類済みのフィードバックを分類し直したとき、新しい分類と分類日時で上書きする（SR-04 操作1 分類変更）")
  void shouldReclassifyClassifiedFeedback() {
    feedback(FEEDBACK_1).classify(ReviewFeedbackCategory.BUG, RECORDED_AT);
    givenClassifiable();

    service.execute(command(PO_ID, List.of(FEEDBACK_1), ReviewFeedbackCategory.RULE_CHANGE));

    assertThat(feedback(FEEDBACK_1).getCategory()).isEqualTo(ReviewFeedbackCategory.RULE_CHANGE);
    assertThat(feedback(FEEDBACK_1).getClassifiedAt()).isEqualTo(FIXED_TIME);
  }

  @ParameterizedTest(name = "Sprint Reviewが {0} でも分類できる")
  @EnumSource(SprintReviewStatus.class)
  @DisplayName("Sprint Reviewの状態にかかわらず分類できる（前置条件はフィードバックの記録だけで、Reviewの状態を求めない）")
  void shouldClassifyRegardlessOfReviewStatus(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);
    givenClassifiable();

    service.execute(command(PO_ID, List.of(FEEDBACK_1), ReviewFeedbackCategory.QUESTION));

    assertThat(feedback(FEEDBACK_1).getCategory()).isEqualTo(ReviewFeedbackCategory.QUESTION);
  }

  @Test
  @DisplayName("1件を分類したとき、ReviewFeedbackClassified（EVT-SR-008）を1回発行し、feedbackId・分類・分類日時・分類者を持つ（後置条件2）")
  void shouldPublishReviewFeedbackClassified() {
    givenClassifiable();

    service.execute(command(PO_ID, List.of(FEEDBACK_1), ReviewFeedbackCategory.BUG));

    ReviewFeedbackClassified event = publishedEvents(1).get(0);
    assertThat(event.feedbackId()).isEqualTo(FEEDBACK_1);
    assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.category()).isEqualTo(ReviewFeedbackCategory.BUG);
    assertThat(event.classifiedBy()).isEqualTo(PO_ID);
    assertThat(event.classifiedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("一括分類したとき、分類したフィードバックごとにEVT-SR-008を1件ずつ発行する（代替フロー2a、後置条件2）")
  void shouldPublishEventPerFeedbackInBulk() {
    givenClassifiable();

    service.execute(
        command(
            PO_ID,
            List.of(FEEDBACK_1, FEEDBACK_2, FEEDBACK_3),
            ReviewFeedbackCategory.NEW_FEATURE));

    List<ReviewFeedbackClassified> events = publishedEvents(3);
    assertThat(events)
        .extracting(ReviewFeedbackClassified::feedbackId)
        .containsExactlyInAnyOrder(FEEDBACK_1, FEEDBACK_2, FEEDBACK_3);
    assertThat(events)
        .extracting(ReviewFeedbackClassified::category)
        .containsOnly(ReviewFeedbackCategory.NEW_FEATURE);
  }

  // ---- 404（対象の存在） ----

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、EntityNotFoundExceptionとなり何も変更・発行しない")
  void shouldThrowNotFoundWhenReviewNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(
            () -> service.execute(command(PO_ID, List.of(FEEDBACK_1), ReviewFeedbackCategory.BUG)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingChangedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり何も変更・発行しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(
            () -> service.execute(command(PO_ID, List.of(FEEDBACK_1), ReviewFeedbackCategory.BUG)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingChangedOrPublished();
  }

  @Test
  @DisplayName("指定したフィードバックが存在しないとき、EntityNotFoundExceptionとなり何も変更・発行しない")
  void shouldThrowNotFoundWhenFeedbackMissing() {
    givenClassifiable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(PO_ID, List.of(MISSING_FEEDBACK), ReviewFeedbackCategory.BUG)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingChangedOrPublished();
  }

  @Test
  @DisplayName("別のSprint Reviewのフィードバックを指定したとき、EntityNotFoundExceptionとなりそのフィードバックを変更しない")
  void shouldThrowNotFoundWhenFeedbackBelongsToOtherReview() {
    givenClassifiable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(PO_ID, List.of(OTHER_REVIEW_FEEDBACK), ReviewFeedbackCategory.BUG)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingChangedOrPublished();
  }

  @Test
  @DisplayName("一括分類で1件でも存在しないフィードバックが含まれるとき、存在する分も含めてどれも変更・発行しない（全件成功か全件失敗）")
  void shouldNotClassifyAnyWhenOneOfBulkIsMissing() {
    givenClassifiable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        List.of(FEEDBACK_1, FEEDBACK_2, MISSING_FEEDBACK),
                        ReviewFeedbackCategory.BUG)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingChangedOrPublished();
  }

  @Test
  @DisplayName("一括分類で別のSprint Reviewのフィードバックが含まれるとき、どれも変更・発行しない")
  void shouldNotClassifyAnyWhenOneOfBulkBelongsToOtherReview() {
    givenClassifiable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        List.of(FEEDBACK_1, OTHER_REVIEW_FEEDBACK),
                        ReviewFeedbackCategory.BUG)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingChangedOrPublished();
  }

  // ---- 403（PO のみ、制約2） ----

  @Test
  @DisplayName("操作者がチームのSMのとき、PO/SMの判定では許可される従業員でも権限エラーとなり何も変更・発行しない（制約2 POのみ）")
  void shouldRejectScrumMaster() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(SM_ID, false);
    // PO/SM 判定を流用する誤った実装を通さないよう、PO/SM 判定とメンバー判定では許可される状態にする
    lenient().when(scrumTeamRoleCheck.isProductOwnerOrScrumMaster(SCRUM_TEAM_ID, SM_ID)).thenReturn(true);
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, SM_ID)).thenReturn(true);

    assertThatThrownBy(
            () -> service.execute(command(SM_ID, List.of(FEEDBACK_1), ReviewFeedbackCategory.BUG)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingChangedOrPublished();
  }

  @Test
  @DisplayName("操作者がチームの開発者のとき、権限エラーとなり何も変更・発行しない")
  void shouldRejectDeveloper() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, DEVELOPER_ID)).thenReturn(true);

    assertThatThrownBy(
            () ->
                service.execute(
                    command(DEVELOPER_ID, List.of(FEEDBACK_1), ReviewFeedbackCategory.BUG)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingChangedOrPublished();
  }

  @Test
  @DisplayName("STAKEHOLDERとして参加者登録された従業員でも、POでなければ権限エラーとなる（記録とは権限が異なる）")
  void shouldRejectStakeholderParticipant() {
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.PREPARED);
    review.registerParticipants(
        List.of(
            ReviewParticipant.create(
                SnowflakeId.of(9101L),
                STAKEHOLDER_ID,
                "顧客 花子",
                ReviewParticipantRole.STAKEHOLDER,
                STARTED_AT)),
        STARTED_AT);
    givenReview();
    givenTarget();
    givenActorIsProductOwner(STAKEHOLDER_ID, false);

    assertThatThrownBy(
            () ->
                service.execute(
                    command(STAKEHOLDER_ID, List.of(FEEDBACK_1), ReviewFeedbackCategory.BUG)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingChangedOrPublished();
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
                    command(DEVELOPER_ID, List.of(MISSING_FEEDBACK), ReviewFeedbackCategory.BUG)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingChangedOrPublished();
  }

  // ---- 400（入力） ----

  @Test
  @DisplayName("フィードバックを1件も指定しないとき、IllegalArgumentExceptionとなり何も発行しない")
  void shouldRejectEmptyFeedbackIds() {
    givenClassifiable();

    assertThatThrownBy(
            () -> service.execute(command(PO_ID, List.of(), ReviewFeedbackCategory.BUG)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingChangedOrPublished();
  }

  @Test
  @DisplayName("同じフィードバックを重複して指定したとき、IllegalArgumentExceptionとなり何も変更・発行しない")
  void shouldRejectDuplicateFeedbackIds() {
    givenClassifiable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        List.of(FEEDBACK_1, FEEDBACK_2, FEEDBACK_1),
                        ReviewFeedbackCategory.BUG)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingChangedOrPublished();
  }

  @Test
  @DisplayName("POでない操作者が空の一覧を送ったとき、権限エラーを先に返す（判定順: 403 → 入力の400）")
  void shouldCheckPermissionBeforeInputValidation() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);

    assertThatThrownBy(
            () -> service.execute(command(DEVELOPER_ID, List.of(), ReviewFeedbackCategory.BUG)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    verifyNoInteractions(eventPublisher);
  }
}
