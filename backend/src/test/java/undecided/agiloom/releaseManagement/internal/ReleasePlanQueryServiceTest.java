package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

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
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース計画の参照サービスの単体テスト（UC-AD-001 作成した計画の照会・UC-AD-003 リリースを参照する）。
 *
 * <p>サービスの依存はリポジトリだけである。参照は UC-AD-003 の関連アクター（ACT-01 従業員を含む）の全員に許すため、
 * プロダクトでの役割を判定する {@code ReleasePlanningRoleCheck} を受け取らない（コンストラクタの引数で確かめる）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("リリース計画の参照サービスの単体テスト（UC-AD-001・UC-AD-003）")
class ReleasePlanQueryServiceTest {

  @Mock private ReleasePlanRepository releasePlanRepository;

  private ReleasePlanQueryService service;

  @BeforeEach
  void setUp() {
    service = new ReleasePlanQueryService(releasePlanRepository);
  }

  private static ReleasePlan plan(long id, String targetVersion, LocalDateTime createdAt) {
    return ReleasePlan.plan(
        SnowflakeId.of(id),
        SnowflakeId.of(1001L),
        "2027年1月リリース",
        targetVersion,
        LocalDate.of(2027, 1, 15),
        null,
        SnowflakeId.of(8001L),
        createdAt);
  }

  @Test
  @DisplayName("一覧は、作成日時の降順・同じ時刻ならIDの降順で取得したリポジトリの結果を、その順のまま返す（UC-AD-003 基本フロー2）")
  void shouldReturnAllPlansInRepositoryOrder() {
    // リポジトリが返す順（新しい順）と ID の大小を逆にし、サービスが並べ替えたり ID 順にしたりしないことを確かめる
    ReleasePlan newer = plan(9001L, "1.3.0", LocalDateTime.of(2026, 12, 13, 10, 0));
    ReleasePlan older = plan(9002L, "1.2.0", LocalDateTime.of(2026, 12, 1, 9, 0));
    when(releasePlanRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of(newer, older));

    List<ReleasePlan> result = service.findAll();

    assertThat(result).containsExactly(newer, older);
    verify(releasePlanRepository).findAllByOrderByCreatedAtDescIdDesc();
    verifyNoMoreInteractions(releasePlanRepository);
  }

  @Test
  @DisplayName("計画が1件もないとき、一覧は空のリストを返す")
  void shouldReturnEmptyListWhenNoPlans() {
    when(releasePlanRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());

    assertThat(service.findAll()).isEmpty();
  }

  @Test
  @DisplayName("IDで参照すると、リポジトリが返した計画をそのまま返す（UC-AD-003 基本フロー4、既存の照会）")
  void shouldReturnPlanById() {
    ReleasePlan plan = plan(9001L, "1.2.0", LocalDateTime.of(2026, 12, 1, 9, 0));
    when(releasePlanRepository.findById(SnowflakeId.of(9001L))).thenReturn(Optional.of(plan));

    assertThat(service.findById(SnowflakeId.of(9001L))).containsSame(plan);
  }

  @Test
  @DisplayName("IDの計画がないとき、空のOptionalを返す")
  void shouldReturnEmptyWhenMissing() {
    when(releasePlanRepository.findById(SnowflakeId.of(9001L))).thenReturn(Optional.empty());

    assertThat(service.findById(SnowflakeId.of(9001L))).isEmpty();
  }
}
