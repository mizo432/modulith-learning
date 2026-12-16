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
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクションの参照サービスの単体テスト（UC-AD-021 改善アクションを参照する）。
 *
 * <p>サービスの依存は改善アクションとレトロスペクティブのリポジトリだけである。参照は UC-AD-021 の関連アクター（ACT-01〜ACT-05）の
 * 全員に許すため、プロダクトでの役割を判定する {@code ReleasePlanningRoleCheck} を受け取らない。参照系のためイベントの発行者も
 * 受け取らない（コンストラクタの引数で確かめる、docs/plans/issue-794-plan.md V2）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("改善アクションの参照サービスの単体テスト（UC-AD-021）")
class ImprovementActionQueryServiceTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RETROSPECTIVE_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(9101L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);
  private static final SnowflakeId IMPROVEMENT_ACTION_ID = SnowflakeId.of(9701L);

  @Mock private ImprovementActionRepository improvementActionRepository;
  @Mock private RetrospectiveRepository retrospectiveRepository;

  private ImprovementActionQueryService service;

  @BeforeEach
  void setUp() {
    service = new ImprovementActionQueryService(improvementActionRepository, retrospectiveRepository);
  }

  private static Retrospective retrospective() {
    return Retrospective.record(
        RETROSPECTIVE_ID,
        SPRINT_ID,
        LocalDateTime.of(2026, 12, 14, 15, 0),
        null,
        null,
        "レビュー担当を毎朝決める",
        null,
        CREATED_BY,
        LocalDateTime.of(2026, 12, 14, 16, 0));
  }

  private static ImprovementAction action(long id, LocalDateTime createdAt) {
    return ImprovementAction.record(
        SnowflakeId.of(id),
        RETROSPECTIVE_ID,
        "レビュー担当の輪番制" + id,
        "毎朝のデイリースクラムでレビュー担当を1人決める",
        "山田太郎",
        LocalDate.of(2027, 1, 15),
        CREATED_BY,
        createdAt);
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は、作成日時の降順・同じ時刻ならIDの降順で取得したリポジトリの結果を、その順のまま返す（UC-AD-021 基本フロー2）")
  void shouldReturnAllImprovementActionsInRepositoryOrder() {
    // リポジトリが返す順（新しい順）と ID の大小を逆にし、サービスが並べ替えたり ID 順にしたりしないことを確かめる
    ImprovementAction newer = action(9701L, LocalDateTime.of(2026, 12, 14, 10, 0));
    ImprovementAction older = action(9702L, LocalDateTime.of(2026, 12, 1, 9, 0));
    when(improvementActionRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of(newer, older));

    List<ImprovementAction> result = service.findAll();

    assertThat(result).containsExactly(newer, older);
  }

  @Test
  @DisplayName("改善アクションが1件もないとき、一覧は空のリストを返す")
  void shouldReturnEmptyListWhenNoImprovementActions() {
    when(improvementActionRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());

    assertThat(service.findAll()).isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("レトロスペクティブのIDと改善アクションのIDで参照すると、そのレトロスペクティブに属する改善アクションを返す（UC-AD-021 基本フロー4）")
  void shouldReturnImprovementActionOfRetrospective() {
    ImprovementAction target = action(9701L, LocalDateTime.of(2026, 12, 14, 10, 0));
    when(retrospectiveRepository.findById(RETROSPECTIVE_ID))
        .thenReturn(Optional.of(retrospective()));
    when(improvementActionRepository.findByIdAndRetrospectiveId(
            IMPROVEMENT_ACTION_ID, RETROSPECTIVE_ID))
        .thenReturn(Optional.of(target));

    assertThat(service.getByRetrospectiveIdAndId(RETROSPECTIVE_ID, IMPROVEMENT_ACTION_ID))
        .isSameAs(target);
  }

  @Test
  @DisplayName("レトロスペクティブが存在しないとき、レトロスペクティブが見つからない404の例外を投げ、改善アクションを照会しない")
  void shouldThrowNotFoundWhenRetrospectiveMissing() {
    when(retrospectiveRepository.findById(RETROSPECTIVE_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(
            () -> service.getByRetrospectiveIdAndId(RETROSPECTIVE_ID, IMPROVEMENT_ACTION_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(NotFoundExceptions.retrospective(RETROSPECTIVE_ID).getMessage());
    verifyNoInteractions(improvementActionRepository);
  }

  @Test
  @DisplayName("レトロスペクティブはあるが、そこに指定したIDの改善アクションがない（存在しない・別のレトロスペクティブに属する）とき、改善アクションが見つからない404の例外を投げる")
  void shouldThrowNotFoundWhenImprovementActionMissingInRetrospective() {
    when(retrospectiveRepository.findById(RETROSPECTIVE_ID))
        .thenReturn(Optional.of(retrospective()));
    when(improvementActionRepository.findByIdAndRetrospectiveId(
            IMPROVEMENT_ACTION_ID, RETROSPECTIVE_ID))
        .thenReturn(Optional.empty());

    assertThatThrownBy(
            () -> service.getByRetrospectiveIdAndId(RETROSPECTIVE_ID, IMPROVEMENT_ACTION_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(
            NotFoundExceptions.improvementActionOf(RETROSPECTIVE_ID, IMPROVEMENT_ACTION_ID)
                .getMessage());
  }

  // ---- 既存の照会（POST・PUT の応答の読み直しで使う） ----

  @Test
  @DisplayName("IDで照会すると、リポジトリが返した改善アクションをそのまま返す（コマンドAPIが使う既存の findById を維持する）")
  void shouldKeepFindById() {
    ImprovementAction target = action(9701L, LocalDateTime.of(2026, 12, 14, 10, 0));
    when(improvementActionRepository.findById(IMPROVEMENT_ACTION_ID))
        .thenReturn(Optional.of(target));

    assertThat(service.findById(IMPROVEMENT_ACTION_ID)).containsSame(target);
  }
}
