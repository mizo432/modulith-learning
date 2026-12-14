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
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標の参照サービスの単体テスト（UC-AD-012 成功指標を参照する）。
 *
 * <p>サービスの依存は成功指標とリリース計画のリポジトリだけである。参照は UC-AD-012 の関連アクター（ACT-01・ACT-02・ACT-05）の
 * 全員に許すため、プロダクトでの役割を判定する {@code ReleasePlanningRoleCheck} を受け取らない。参照系のためイベントの発行者も
 * 受け取らない（コンストラクタの引数で確かめる）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("成功指標の参照サービスの単体テスト（UC-AD-012）")
class ReleaseSuccessMetricQueryServiceTest {

  private static final SnowflakeId PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);
  private static final SnowflakeId METRIC_ID = SnowflakeId.of(9301L);

  @Mock private ReleaseSuccessMetricRepository releaseSuccessMetricRepository;
  @Mock private ReleasePlanRepository releasePlanRepository;

  private ReleaseSuccessMetricQueryService service;

  @BeforeEach
  void setUp() {
    service =
        new ReleaseSuccessMetricQueryService(releaseSuccessMetricRepository, releasePlanRepository);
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

  private static ReleaseSuccessMetric metric(long id, LocalDateTime createdAt) {
    return ReleaseSuccessMetric.define(
        SnowflakeId.of(id),
        PLAN_ID,
        "週次アクティブユーザー数" + id,
        1200L,
        "アクセスログから週ごとの一意なユーザー数を数える",
        "WEEKLY",
        "人",
        CREATED_BY,
        createdAt);
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は、作成日時の降順・同じ時刻ならIDの降順で取得したリポジトリの結果を、その順のまま返す（UC-AD-012 基本フロー2）")
  void shouldReturnAllMetricsInRepositoryOrder() {
    // リポジトリが返す順（新しい順）と ID の大小を逆にし、サービスが並べ替えたり ID 順にしたりしないことを確かめる
    ReleaseSuccessMetric newer = metric(9301L, LocalDateTime.of(2026, 12, 14, 10, 0));
    ReleaseSuccessMetric older = metric(9302L, LocalDateTime.of(2026, 12, 1, 9, 0));
    when(releaseSuccessMetricRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of(newer, older));

    List<ReleaseSuccessMetric> result = service.findAll();

    assertThat(result).containsExactly(newer, older);
  }

  @Test
  @DisplayName("成功指標が1件もないとき、一覧は空のリストを返す")
  void shouldReturnEmptyListWhenNoMetrics() {
    when(releaseSuccessMetricRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of());

    assertThat(service.findAll()).isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("計画のIDと成功指標のIDで参照すると、その計画に属する成功指標を返す（UC-AD-012 基本フロー4）")
  void shouldReturnMetricOfReleasePlan() {
    ReleaseSuccessMetric target = metric(9301L, LocalDateTime.of(2026, 12, 14, 10, 0));
    when(releasePlanRepository.findById(PLAN_ID)).thenReturn(Optional.of(plan()));
    when(releaseSuccessMetricRepository.findByIdAndReleasePlanId(METRIC_ID, PLAN_ID))
        .thenReturn(Optional.of(target));

    assertThat(service.getByReleasePlanIdAndId(PLAN_ID, METRIC_ID)).isSameAs(target);
  }

  @Test
  @DisplayName("リリース計画が存在しないとき、計画が見つからない404の例外を投げ、成功指標を照会しない")
  void shouldThrowNotFoundWhenPlanMissing() {
    when(releasePlanRepository.findById(PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getByReleasePlanIdAndId(PLAN_ID, METRIC_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(NotFoundExceptions.releasePlan(PLAN_ID).getMessage());
    verifyNoInteractions(releaseSuccessMetricRepository);
  }

  @Test
  @DisplayName("計画はあるが、その計画に指定したIDの成功指標がない（存在しない・別の計画に属する）とき、成功指標が見つからない404の例外を投げる（UC-AD-012 前置条件2）")
  void shouldThrowNotFoundWhenMetricMissingInPlan() {
    when(releasePlanRepository.findById(PLAN_ID)).thenReturn(Optional.of(plan()));
    when(releaseSuccessMetricRepository.findByIdAndReleasePlanId(METRIC_ID, PLAN_ID))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getByReleasePlanIdAndId(PLAN_ID, METRIC_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(NotFoundExceptions.successMetricOf(PLAN_ID, METRIC_ID).getMessage());
  }

  // ---- 既存の照会（POST・PUT の応答の読み直しで使う） ----

  @Test
  @DisplayName("IDで照会すると、リポジトリが返した成功指標をそのまま返す（コマンドAPIが使う既存の findById を維持する）")
  void shouldKeepFindById() {
    ReleaseSuccessMetric target = metric(9301L, LocalDateTime.of(2026, 12, 14, 10, 0));
    when(releaseSuccessMetricRepository.findById(METRIC_ID)).thenReturn(Optional.of(target));

    assertThat(service.findById(METRIC_ID)).containsSame(target);
  }
}
