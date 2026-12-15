package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバックの参照サービスの単体テスト（UC-AD-016 フィードバックを参照する）。
 *
 * <p>サービスの依存はフィードバックとリリース計画のリポジトリだけである。参照は UC-AD-016 の関連アクター（ACT-01・ACT-02・ACT-05）の
 * 全員に許すため、プロダクトでの役割を判定する {@code ReleasePlanningRoleCheck} を受け取らない。参照系のためイベントの発行者も
 * 受け取らない（コンストラクタの引数で確かめる）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("フィードバックの参照サービスの単体テスト（UC-AD-016）")
class ReleaseFeedbackQueryServiceTest {

  private static final SnowflakeId PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9601L);

  @Mock private ReleaseFeedbackRepository releaseFeedbackRepository;
  @Mock private ReleasePlanRepository releasePlanRepository;

  private ReleaseFeedbackQueryService service;

  @BeforeEach
  void setUp() {
    service = new ReleaseFeedbackQueryService(releaseFeedbackRepository, releasePlanRepository);
  }

  private static ReleasePlan plan() {
    return ReleasePlan.plan(
        PLAN_ID,
        SnowflakeId.of(1001L),
        "2027年1月リリース",
        "1.2.0",
        LocalDate.of(2027, 1, 15),
        null,
        CREATED_BY,
        LocalDateTime.of(2026, 12, 1, 9, 0));
  }

  private static Feedback feedback(long id, LocalDateTime createdAt) {
    return Feedback.collect(
        SnowflakeId.of(id),
        PLAN_ID,
        "山田 花子",
        "検索結果の並び順を保存できるようにしてほしい" + id,
        null,
        null,
        createdAt);
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は、作成日時の降順・同じ時刻ならIDの降順で取得したリポジトリの結果を、その順のまま返す（UC-AD-016 基本フロー2）")
  void shouldReturnAllFeedbacksInRepositoryOrder() {
    // リポジトリが返す順（新しい順）と ID の大小を逆にし、サービスが並べ替えたり ID 順にしたりしないことを確かめる
    Feedback newer = feedback(9601L, LocalDateTime.of(2026, 12, 14, 10, 0));
    Feedback older = feedback(9602L, LocalDateTime.of(2026, 12, 1, 9, 0));
    when(releaseFeedbackRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of(newer, older));

    List<Feedback> result = service.findAll();

    assertThat(result).containsExactly(newer, older);
  }

  @Test
  @DisplayName("フィードバックが1件もないとき、一覧は空のリストを返す")
  void shouldReturnEmptyListWhenNoFeedbacks() {
    when(releaseFeedbackRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());

    assertThat(service.findAll()).isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("計画のIDとフィードバックのIDで参照すると、その計画に属するフィードバックを返す（UC-AD-016 基本フロー4）")
  void shouldReturnFeedbackOfReleasePlan() {
    Feedback target = feedback(9601L, LocalDateTime.of(2026, 12, 14, 10, 0));
    when(releasePlanRepository.findById(PLAN_ID)).thenReturn(Optional.of(plan()));
    when(releaseFeedbackRepository.findByIdAndReleasePlanId(FEEDBACK_ID, PLAN_ID))
        .thenReturn(Optional.of(target));

    assertThat(service.getByReleasePlanIdAndId(PLAN_ID, FEEDBACK_ID)).isSameAs(target);
  }

  @Test
  @DisplayName("リリース計画が存在しないとき、計画が見つからない404の例外を投げ、フィードバックを照会しない")
  void shouldThrowNotFoundWhenPlanMissing() {
    when(releasePlanRepository.findById(PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getByReleasePlanIdAndId(PLAN_ID, FEEDBACK_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(NotFoundExceptions.releasePlan(PLAN_ID).getMessage());
    verifyNoInteractions(releaseFeedbackRepository);
  }

  @Test
  @DisplayName("計画はあるが、その計画に指定したIDのフィードバックがない（存在しない・別の計画に属する）とき、フィードバックが見つからない404の例外を投げる")
  void shouldThrowNotFoundWhenFeedbackMissingInPlan() {
    when(releasePlanRepository.findById(PLAN_ID)).thenReturn(Optional.of(plan()));
    when(releaseFeedbackRepository.findByIdAndReleasePlanId(FEEDBACK_ID, PLAN_ID))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getByReleasePlanIdAndId(PLAN_ID, FEEDBACK_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(NotFoundExceptions.feedbackOf(PLAN_ID, FEEDBACK_ID).getMessage());
  }

  @Test
  @DisplayName("フィードバックが見つからない404の文言は、計画が見つからない404の文言と区別でき、計画とフィードバックの両方のIDを含む")
  void shouldDistinguishFeedbackNotFoundMessage() {
    String message = NotFoundExceptions.feedbackOf(PLAN_ID, FEEDBACK_ID).getMessage();

    assertThat(message)
        .isNotEqualTo(NotFoundExceptions.releasePlan(PLAN_ID).getMessage())
        .contains(String.valueOf(PLAN_ID.value()))
        .contains(String.valueOf(FEEDBACK_ID.value()));
  }

  // ---- 既存の照会（POST の応答の読み直しで使う） ----

  @Test
  @DisplayName("IDで照会すると、リポジトリが返したフィードバックをそのまま返す（コマンドAPIが使う既存の findById を維持する）")
  void shouldKeepFindById() {
    Feedback target = feedback(9601L, LocalDateTime.of(2026, 12, 14, 10, 0));
    when(releaseFeedbackRepository.findById(FEEDBACK_ID)).thenReturn(Optional.of(target));

    assertThat(service.findById(FEEDBACK_ID)).containsSame(target);
  }
}
