package undecided.agiloom.releaseManagement.internal;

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
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.agiloom.releaseManagement.spi.FeedbackCollected;
import undecided.agiloom.releaseManagement.spi.FeedbackStatus;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * フィードバック収集コマンドサービスの単体テスト（UC-AD-015）。
 *
 * <p>判定は計画の存在（404）→ ドメインの入力規則（400）の順。ACT-01 従業員・ACT-02 PO の誰でも収集できるため、プロダクトでの
 * 役割は判定しない（docs/plans/issue-788-plan.md F1）。保存の後に EVT-AD-010（{@link FeedbackCollected}）を 1 回だけ発行し、
 * 拒否したときは保存も発行もしない。一意制約を持たないため（F8）、保存は {@code save} で行う。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("フィードバック収集コマンドサービスの単体テスト（UC-AD-015）")
class CollectFeedbackCommandServiceTest {

  // 計画 ID・プロダクト ID・計画の作成者・フィードバック ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId PLAN_CREATED_BY = SnowflakeId.of(7001L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String USER_NAME = "山田 花子";
  private static final String CONTENT = "検索結果の並び順を保存できるようにしてほしい";
  private static final String CATEGORY = "FEATURE_REQUEST";
  private static final String IMPORTANCE = "HIGH";

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 15, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private ReleasePlanRepository releasePlanRepository;
  @Mock private ReleaseFeedbackRepository releaseFeedbackRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CollectFeedbackCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new CollectFeedbackCommandService(
            releasePlanRepository,
            releaseFeedbackRepository,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static ReleasePlan existingPlan() {
    return ReleasePlan.plan(
        RELEASE_PLAN_ID,
        PRODUCT_ID,
        RELEASE_NAME,
        TARGET_VERSION,
        PLANNED_DATE,
        null,
        PLAN_CREATED_BY,
        PLAN_CREATED_AT);
  }

  private static CollectFeedbackCommand command(
      String userName, String content, @Nullable String category, @Nullable String importance) {
    return new CollectFeedbackCommand(RELEASE_PLAN_ID, userName, content, category, importance);
  }

  private static CollectFeedbackCommand command() {
    return command(USER_NAME, CONTENT, CATEGORY, IMPORTANCE);
  }

  private void givenCollectable() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(existingPlan()));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(FEEDBACK_ID);
    when(releaseFeedbackRepository.save(any(Feedback.class))).thenAnswer(i -> i.getArgument(0));
  }

  /** 入力の検査を計画の確認や採番の前後どちらで行っても、拒否されることだけを確かめるための用意。 */
  private void givenLenientCollectable() {
    lenient()
        .when(releasePlanRepository.findById(RELEASE_PLAN_ID))
        .thenReturn(Optional.of(existingPlan()));
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(FEEDBACK_ID);
  }

  private Feedback savedFeedback() {
    ArgumentCaptor<Feedback> captor = ArgumentCaptor.forClass(Feedback.class);
    verify(releaseFeedbackRepository).save(captor.capture());
    return captor.getValue();
  }

  private FeedbackCollected publishedEvent() {
    ArgumentCaptor<FeedbackCollected> captor = ArgumentCaptor.forClass(FeedbackCollected.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(releaseFeedbackRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("収集したとき、Snowflake IDで採番し、入力内容・計画ID・Clockの時刻で新規として保存してIDを返す（基本フロー4・5、F4）")
  void shouldSaveNewFeedback() {
    givenCollectable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(FEEDBACK_ID);
    Feedback saved = savedFeedback();
    assertThat(saved.getId()).isEqualTo(FEEDBACK_ID);
    assertThat(saved.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(saved.getUserName()).isEqualTo(USER_NAME);
    assertThat(saved.getContent()).isEqualTo(CONTENT);
    assertThat(saved.getCategory()).isEqualTo(CATEGORY);
    assertThat(saved.getImportance()).isEqualTo(IMPORTANCE);
    assertThat(saved.getStatus()).isEqualTo(FeedbackStatus.NEW);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("分類・重要度を空白だけで収集したとき、未入力（null）として保存する（F5）")
  void shouldSaveBlankCategoryAndImportanceAsNull() {
    givenCollectable();

    service.execute(command(USER_NAME, CONTENT, "  ", " "));

    Feedback saved = savedFeedback();
    assertThat(saved.getCategory()).isNull();
    assertThat(saved.getImportance()).isNull();
  }

  @Test
  @DisplayName("収集したとき、保存の後にFeedbackCollected（EVT-AD-010）を1回だけ発行する（後置条件）")
  void shouldPublishCollectedAfterSave() {
    givenCollectable();

    service.execute(command());

    InOrder order = inOrder(releaseFeedbackRepository, eventPublisher);
    order.verify(releaseFeedbackRepository).save(any(Feedback.class));
    order.verify(eventPublisher).publishEvent(any(FeedbackCollected.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("FeedbackCollectedは、フィードバックID・計画ID・利用者名・内容・分類・重要度・作成日時（Clockの時刻）を持つ（EVT-AD-010 属性）")
  void shouldPublishCollectedValues() {
    givenCollectable();

    service.execute(command());

    FeedbackCollected event = publishedEvent();
    assertThat(event.feedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(event.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(event.userName()).isEqualTo(USER_NAME);
    assertThat(event.content()).isEqualTo(CONTENT);
    assertThat(event.category()).isEqualTo(CATEGORY);
    assertThat(event.importance()).isEqualTo(IMPORTANCE);
    assertThat(event.createdAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("分類・重要度を空白だけで収集したとき、FeedbackCollectedの分類・重要度はnullになる（保存した値を発行する）")
  void shouldPublishNormalizedOptionalValues() {
    givenCollectable();

    service.execute(command(USER_NAME, CONTENT, " ", null));

    FeedbackCollected event = publishedEvent();
    assertThat(event.category()).isNull();
    assertThat(event.importance()).isNull();
  }

  @Test
  @DisplayName("計画が存在しないとき、EntityNotFoundExceptionとなり、保存もイベント発行もしない（判定順: 404が先）")
  void shouldRejectWhenReleasePlanNotFound() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("計画が存在せず内容も空白のとき、404（EntityNotFoundException）を先に返す（判定順: 404 → 400）")
  void shouldCheckReleasePlanBeforeDomainRules() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(USER_NAME, " ", null, null)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("内容が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー3a・制約1）")
  void shouldRejectBlankContentWithoutSaving() {
    givenLenientCollectable();

    assertThatThrownBy(() -> service.execute(command(USER_NAME, " ", null, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("内容が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（制約2）")
  void shouldRejectTooLongContentWithoutSaving() {
    givenLenientCollectable();
    String over = "あ".repeat(Feedback.CONTENT_MAX_LENGTH + 1);

    assertThatThrownBy(() -> service.execute(command(USER_NAME, over, null, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("利用者名が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（INF-AD-07 必須、F2）")
  void shouldRejectBlankUserNameWithoutSaving() {
    givenLenientCollectable();

    assertThatThrownBy(() -> service.execute(command(" ", CONTENT, null, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("分類がコード値の形式でないとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（F5）")
  void shouldRejectInvalidCategoryWithoutSaving() {
    givenLenientCollectable();

    assertThatThrownBy(() -> service.execute(command(USER_NAME, CONTENT, "改善", null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }
}
