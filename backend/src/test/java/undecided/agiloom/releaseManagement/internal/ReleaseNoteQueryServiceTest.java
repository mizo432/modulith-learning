package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyIterable;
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
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノートの参照サービスの単体テスト（UC-AD-006 リリースノートを参照する）。
 *
 * <p>サービスの依存はリリースノートとリリース計画のリポジトリだけである。参照は UC-AD-006 の関連アクター（ACT-01 従業員・ACT-05
 * トラッキング担当を含む）の全員に許すため、プロダクトでの役割を判定する {@code ReleasePlanningRoleCheck} を受け取らない。参照系の
 * ためイベントの発行者も受け取らない（コンストラクタの引数で確かめる）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("リリースノートの参照サービスの単体テスト（UC-AD-006）")
class ReleaseNoteQueryServiceTest {

  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(9002L);

  @Mock private ReleaseNoteRepository releaseNoteRepository;
  @Mock private ReleasePlanRepository releasePlanRepository;

  private ReleaseNoteQueryService service;

  @BeforeEach
  void setUp() {
    service = new ReleaseNoteQueryService(releaseNoteRepository, releasePlanRepository);
  }

  private static ReleasePlan plan(SnowflakeId id, String name, String targetVersion) {
    return ReleasePlan.plan(
        id,
        SnowflakeId.of(1001L),
        name,
        targetVersion,
        LocalDate.of(2027, 1, 15),
        null,
        SnowflakeId.of(8001L),
        LocalDateTime.of(2026, 12, 1, 9, 0));
  }

  private static ReleaseNote note(long id, SnowflakeId releasePlanId, LocalDateTime createdAt) {
    return ReleaseNote.create(
        SnowflakeId.of(id),
        releasePlanId,
        "ログイン画面を改善した",
        null,
        null,
        SnowflakeId.of(8001L),
        createdAt);
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は、作成日時の降順・同じ時刻ならIDの降順で取得したリポジトリの結果を、その順のまま返す（UC-AD-006 基本フロー2）")
  void shouldReturnAllNotesInRepositoryOrder() {
    // リポジトリが返す順（新しい順）と ID の大小を逆にし、サービスが並べ替えたり ID 順にしたりしないことを確かめる
    ReleaseNote newer = note(9101L, PLAN_A_ID, LocalDateTime.of(2026, 12, 13, 10, 0));
    ReleaseNote older = note(9102L, PLAN_B_ID, LocalDateTime.of(2026, 12, 1, 9, 0));
    when(releaseNoteRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of(newer, older));
    when(releasePlanRepository.findAllById(anyIterable()))
        .thenReturn(
            List.of(plan(PLAN_A_ID, "2027年2月リリース", "1.3.0"), plan(PLAN_B_ID, "2027年1月リリース", "1.2.0")));

    List<ReleaseNoteView> result = service.findAll();

    assertThat(result).extracting(ReleaseNoteView::note).containsExactly(newer, older);
  }

  @Test
  @DisplayName("一覧の各要素は、ノートの releasePlanId と同じIDの計画（リリース名・バージョンの取得元）と組になる")
  void shouldPairEachNoteWithItsOwnPlan() {
    // 計画の取得結果の順をノートの順と逆にし、位置で組にする誤りを区別する
    ReleaseNote noteOfA = note(9101L, PLAN_A_ID, LocalDateTime.of(2026, 12, 13, 10, 0));
    ReleaseNote noteOfB = note(9102L, PLAN_B_ID, LocalDateTime.of(2026, 12, 1, 9, 0));
    ReleasePlan planA = plan(PLAN_A_ID, "2027年2月リリース", "1.3.0");
    ReleasePlan planB = plan(PLAN_B_ID, "2027年1月リリース", "1.2.0");
    when(releaseNoteRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of(noteOfA, noteOfB));
    when(releasePlanRepository.findAllById(anyIterable())).thenReturn(List.of(planB, planA));

    List<ReleaseNoteView> result = service.findAll();

    assertThat(result).hasSize(2);
    assertThat(result.get(0).note()).isSameAs(noteOfA);
    assertThat(result.get(0).plan()).isSameAs(planA);
    assertThat(result.get(1).note()).isSameAs(noteOfB);
    assertThat(result.get(1).plan()).isSameAs(planB);
  }

  @Test
  @DisplayName("リリースノートが1件もないとき、一覧は空のリストを返す")
  void shouldReturnEmptyListWhenNoNotes() {
    when(releaseNoteRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());

    assertThat(service.findAll()).isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("リリース計画のIDで参照すると、その計画のリリースノートと計画の組を返す（UC-AD-006 基本フロー4）")
  void shouldReturnNoteAndPlanOfReleasePlan() {
    ReleasePlan planA = plan(PLAN_A_ID, "2027年2月リリース", "1.3.0");
    ReleaseNote noteOfA = note(9101L, PLAN_A_ID, LocalDateTime.of(2026, 12, 13, 10, 0));
    when(releasePlanRepository.findById(PLAN_A_ID)).thenReturn(Optional.of(planA));
    when(releaseNoteRepository.findByReleasePlanId(PLAN_A_ID)).thenReturn(Optional.of(noteOfA));

    ReleaseNoteView result = service.getByReleasePlanId(PLAN_A_ID);

    assertThat(result.note()).isSameAs(noteOfA);
    assertThat(result.plan()).isSameAs(planA);
  }

  @Test
  @DisplayName("リリース計画が存在しないとき、計画が見つからない404の例外を投げる（UC-AD-006 前置条件）")
  void shouldThrowNotFoundWhenPlanMissing() {
    when(releasePlanRepository.findById(PLAN_A_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getByReleasePlanId(PLAN_A_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(NotFoundExceptions.releasePlan(PLAN_A_ID).getMessage());
  }

  @Test
  @DisplayName("リリース計画はあるがリリースノートがないとき、リリースノートが見つからない404の例外を投げる（UC-AD-006 前置条件 INF-AD-02 の存在）")
  void shouldThrowNotFoundWhenNoteMissing() {
    when(releasePlanRepository.findById(PLAN_A_ID))
        .thenReturn(Optional.of(plan(PLAN_A_ID, "2027年2月リリース", "1.3.0")));
    when(releaseNoteRepository.findByReleasePlanId(PLAN_A_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getByReleasePlanId(PLAN_A_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(NotFoundExceptions.releaseNoteOf(PLAN_A_ID).getMessage());
  }

  // ---- 既存の照会（POST・PUT の応答の読み直しで使う） ----

  @Test
  @DisplayName("IDで参照すると、リポジトリが返したリリースノートをそのまま返す（既存の findById を維持する）")
  void shouldKeepFindById() {
    ReleaseNote noteOfA = note(9101L, PLAN_A_ID, LocalDateTime.of(2026, 12, 13, 10, 0));
    when(releaseNoteRepository.findById(SnowflakeId.of(9101L))).thenReturn(Optional.of(noteOfA));

    assertThat(service.findById(SnowflakeId.of(9101L))).containsSame(noteOfA);
  }
}
