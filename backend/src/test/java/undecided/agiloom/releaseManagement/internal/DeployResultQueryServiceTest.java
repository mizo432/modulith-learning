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
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * デプロイ結果の参照サービスの単体テスト（UC-AD-008 デプロイ結果を参照する）。
 *
 * <p>サービスの依存はデプロイ結果のリポジトリだけである。参照は UC-AD-008 の関連アクター（ACT-02・ACT-04・ACT-05）の全員に許すため、
 * プロダクトでの役割を判定する {@code ReleasePlanningRoleCheck} を受け取らない。参照系のため ES-04 のクライアントもイベントの発行者も
 * 受け取らない（コンストラクタの引数で確かめる）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("デプロイ結果の参照サービスの単体テスト（UC-AD-008）")
class DeployResultQueryServiceTest {

  private static final SnowflakeId PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId EXECUTED_BY = SnowflakeId.of(8003L);
  private static final SnowflakeId DEPLOY_RESULT_ID = SnowflakeId.of(9201L);

  @Mock private DeployResultRepository deployResultRepository;

  private DeployResultQueryService service;

  @BeforeEach
  void setUp() {
    service = new DeployResultQueryService(deployResultRepository);
  }

  private static DeployResult deployResult(long id, LocalDateTime startedAt) {
    return DeployResult.start(
        SnowflakeId.of(id), PLAN_ID, "ステージング", "1.2.0", null, EXECUTED_BY, startedAt);
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は、作成日時の降順・同じ時刻ならIDの降順で取得したリポジトリの結果を、その順のまま返す（UC-AD-008 基本フロー2）")
  void shouldReturnAllDeployResultsInRepositoryOrder() {
    // リポジトリが返す順（新しい順）と ID の大小を逆にし、サービスが並べ替えたり ID 順にしたりしないことを確かめる
    DeployResult newer = deployResult(9201L, LocalDateTime.of(2026, 12, 14, 10, 0));
    DeployResult older = deployResult(9202L, LocalDateTime.of(2026, 12, 1, 9, 0));
    when(deployResultRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of(newer, older));

    List<DeployResult> result = service.findAll();

    assertThat(result).containsExactly(newer, older);
  }

  @Test
  @DisplayName("デプロイ結果が1件もないとき、一覧は空のリストを返す")
  void shouldReturnEmptyListWhenNoDeployResults() {
    when(deployResultRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());

    assertThat(service.findAll()).isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("デプロイ結果のIDで参照すると、そのデプロイ結果を返す（UC-AD-008 基本フロー4）")
  void shouldReturnDeployResultById() {
    DeployResult target = deployResult(9201L, LocalDateTime.of(2026, 12, 14, 10, 0));
    when(deployResultRepository.findById(DEPLOY_RESULT_ID)).thenReturn(Optional.of(target));

    assertThat(service.getById(DEPLOY_RESULT_ID)).isSameAs(target);
  }

  @Test
  @DisplayName("デプロイ結果が存在しないとき、デプロイ結果が見つからない404の例外を投げる")
  void shouldThrowNotFoundWhenDeployResultMissing() {
    when(deployResultRepository.findById(DEPLOY_RESULT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getById(DEPLOY_RESULT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(NotFoundExceptions.deployResult(DEPLOY_RESULT_ID).getMessage());
  }

  // ---- 既存の照会（POST の応答の読み直しで使う） ----

  @Test
  @DisplayName("IDで照会すると、リポジトリが返したデプロイ結果をそのまま返す（UC-AD-007 が使う既存の findById を維持する）")
  void shouldKeepFindById() {
    DeployResult target = deployResult(9201L, LocalDateTime.of(2026, 12, 14, 10, 0));
    when(deployResultRepository.findById(DEPLOY_RESULT_ID)).thenReturn(Optional.of(target));

    assertThat(service.findById(DEPLOY_RESULT_ID)).containsSame(target);
  }
}
