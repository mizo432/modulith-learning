package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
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
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブの参照サービスの単体テスト（UC-AD-018 レトロスペクティブを参照する）。
 *
 * <p>サービスの依存はレトロスペクティブのリポジトリだけである。参照は UC-AD-018 の関連アクター（ACT-01〜ACT-05）の全員に許すため、
 * プロダクトでの役割を判定する {@code ReleasePlanningRoleCheck} を受け取らない。前置条件はレトロスペクティブの存在だけのため、
 * スプリントを照会するポートも受け取らない。参照系のためイベントの発行者も受け取らない（コンストラクタの引数で確かめる）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("レトロスペクティブの参照サービスの単体テスト（UC-AD-018）")
class RetrospectiveQueryServiceTest {

  private static final SnowflakeId SPRINT_A_ID = SnowflakeId.of(9101L);
  private static final SnowflakeId SPRINT_B_ID = SnowflakeId.of(9102L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);

  @Mock private RetrospectiveRepository retrospectiveRepository;

  private RetrospectiveQueryService service;

  @BeforeEach
  void setUp() {
    service = new RetrospectiveQueryService(retrospectiveRepository);
  }

  private static Retrospective retrospective(long id, SnowflakeId sprintId, LocalDateTime createdAt) {
    return Retrospective.record(
        SnowflakeId.of(id),
        sprintId,
        LocalDateTime.of(2026, 12, 14, 15, 0),
        "デイリースクラムを15分以内に終えられた",
        null,
        "レビュー担当を毎朝決める",
        6,
        CREATED_BY,
        createdAt);
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は、作成日時の降順・同じ時刻ならIDの降順で取得したリポジトリの結果を、その順のまま返す（UC-AD-018 基本フロー2）")
  void shouldReturnAllRetrospectivesInRepositoryOrder() {
    // リポジトリが返す順（新しい順）と ID の大小を逆にし、サービスが並べ替えたり ID 順にしたりしないことを確かめる
    Retrospective newer = retrospective(9201L, SPRINT_A_ID, LocalDateTime.of(2026, 12, 14, 16, 0));
    Retrospective older = retrospective(9202L, SPRINT_B_ID, LocalDateTime.of(2026, 12, 1, 9, 0));
    when(retrospectiveRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of(newer, older));

    List<Retrospective> result = service.findAll();

    assertThat(result).containsExactly(newer, older);
  }

  @Test
  @DisplayName("レトロスペクティブが1件もないとき、一覧は空のリストを返す")
  void shouldReturnEmptyListWhenNoRetrospectives() {
    when(retrospectiveRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());

    assertThat(service.findAll()).isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("スプリントのIDで参照すると、そのスプリントのレトロスペクティブを返す（UC-AD-018 基本フロー4）")
  void shouldReturnRetrospectiveOfSprint() {
    Retrospective target = retrospective(9201L, SPRINT_B_ID, LocalDateTime.of(2026, 12, 14, 16, 0));
    when(retrospectiveRepository.findBySprintId(SPRINT_B_ID)).thenReturn(Optional.of(target));

    assertThat(service.getBySprintId(SPRINT_B_ID)).isSameAs(target);
  }

  @Test
  @DisplayName("スプリントにレトロスペクティブがないとき、レトロスペクティブが見つからない404の例外を投げる")
  void shouldThrowNotFoundWhenRetrospectiveMissing() {
    when(retrospectiveRepository.findBySprintId(SPRINT_A_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getBySprintId(SPRINT_A_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(NotFoundExceptions.retrospectiveOf(SPRINT_A_ID).getMessage());
  }

  @Test
  @DisplayName("レトロスペクティブが見つからない404の文言は、記録でスプリントが見つからない404の文言と区別でき、スプリントのIDを含む")
  void shouldDistinguishRetrospectiveNotFoundMessage() {
    String message = NotFoundExceptions.retrospectiveOf(SPRINT_A_ID).getMessage();

    assertThat(message)
        .isNotEqualTo(NotFoundExceptions.sprint(SPRINT_A_ID).getMessage())
        .startsWith("Retrospective not found")
        .contains(String.valueOf(SPRINT_A_ID.value()));
  }

  // ---- 既存の照会（POST の応答の読み直しで使う） ----

  @Test
  @DisplayName("IDで照会すると、リポジトリが返したレトロスペクティブをそのまま返す（記録のコマンドAPIが使う既存の findById を維持する）")
  void shouldKeepFindById() {
    Retrospective target = retrospective(9201L, SPRINT_A_ID, LocalDateTime.of(2026, 12, 14, 16, 0));
    when(retrospectiveRepository.findById(SnowflakeId.of(9201L))).thenReturn(Optional.of(target));

    assertThat(service.findById(SnowflakeId.of(9201L))).containsSame(target);
  }
}
