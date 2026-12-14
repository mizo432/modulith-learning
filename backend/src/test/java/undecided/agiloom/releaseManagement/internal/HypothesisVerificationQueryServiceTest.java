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
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説検証の参照サービスの単体テスト（UC-AD-014 仮説検証結果を参照する）。
 *
 * <p>サービスの依存は仮説検証とリリース計画のリポジトリだけである。参照は UC-AD-014 の関連アクター（ACT-01・ACT-02・ACT-05）の
 * 全員に許すため、プロダクトでの役割を判定する {@code ReleasePlanningRoleCheck} を受け取らない。参照系のためイベントの発行者も
 * 受け取らない（コンストラクタの引数で確かめる）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("仮説検証の参照サービスの単体テスト（UC-AD-014）")
class HypothesisVerificationQueryServiceTest {

  private static final SnowflakeId PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);
  private static final SnowflakeId VERIFICATION_ID = SnowflakeId.of(9401L);

  @Mock private HypothesisVerificationRepository hypothesisVerificationRepository;
  @Mock private ReleasePlanRepository releasePlanRepository;

  private HypothesisVerificationQueryService service;

  @BeforeEach
  void setUp() {
    service =
        new HypothesisVerificationQueryService(
            hypothesisVerificationRepository, releasePlanRepository);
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

  private static HypothesisVerification verification(
      long id, LocalDateTime createdAt, String verificationResult) {
    return HypothesisVerification.record(
        SnowflakeId.of(id),
        PLAN_ID,
        "オンボーディング改善" + id,
        "チュートリアルを短くすると初週の継続率が上がる",
        "初週の継続率が 5 ポイント上がる",
        verificationResult,
        CREATED_BY,
        createdAt);
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は、作成日時の降順・同じ時刻ならIDの降順で取得したリポジトリの結果を、その順のまま返す（UC-AD-014 基本フロー2）")
  void shouldReturnAllVerificationsInRepositoryOrder() {
    // リポジトリが返す順（新しい順）と ID の大小を逆にし、サービスが並べ替えたり ID 順にしたりしないことを確かめる。
    // 状態も検証中と検証完了を混ぜ、状態で絞り込まないことを確かめる
    HypothesisVerification newer = verification(9401L, LocalDateTime.of(2026, 12, 14, 10, 0), null);
    HypothesisVerification older =
        verification(9402L, LocalDateTime.of(2026, 12, 1, 9, 0), "継続率が 6 ポイント上がった");
    when(hypothesisVerificationRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of(newer, older));

    List<HypothesisVerification> result = service.findAll();

    assertThat(result).containsExactly(newer, older);
  }

  @Test
  @DisplayName("仮説検証が1件もないとき、一覧は空のリストを返す")
  void shouldReturnEmptyListWhenNoVerifications() {
    when(hypothesisVerificationRepository.findAllByOrderByCreatedAtDescIdDesc())
        .thenReturn(List.of());

    assertThat(service.findAll()).isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("計画のIDと仮説検証のIDで参照すると、その計画に属する仮説検証を返す（UC-AD-014 基本フロー4）")
  void shouldReturnVerificationOfReleasePlan() {
    HypothesisVerification target =
        verification(9401L, LocalDateTime.of(2026, 12, 14, 10, 0), "継続率が 6 ポイント上がった");
    when(releasePlanRepository.findById(PLAN_ID)).thenReturn(Optional.of(plan()));
    when(hypothesisVerificationRepository.findByIdAndReleasePlanId(VERIFICATION_ID, PLAN_ID))
        .thenReturn(Optional.of(target));

    assertThat(service.getByReleasePlanIdAndId(PLAN_ID, VERIFICATION_ID)).isSameAs(target);
  }

  @Test
  @DisplayName("リリース計画が存在しないとき、計画が見つからない404の例外を投げ、仮説検証を照会しない")
  void shouldThrowNotFoundWhenPlanMissing() {
    when(releasePlanRepository.findById(PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getByReleasePlanIdAndId(PLAN_ID, VERIFICATION_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(NotFoundExceptions.releasePlan(PLAN_ID).getMessage());
    verifyNoInteractions(hypothesisVerificationRepository);
  }

  @Test
  @DisplayName("計画はあるが、その計画に指定したIDの仮説検証がない（存在しない・別の計画に属する）とき、仮説検証が見つからない404の例外を投げる（UC-AD-014 前置条件2）")
  void shouldThrowNotFoundWhenVerificationMissingInPlan() {
    when(releasePlanRepository.findById(PLAN_ID)).thenReturn(Optional.of(plan()));
    when(hypothesisVerificationRepository.findByIdAndReleasePlanId(VERIFICATION_ID, PLAN_ID))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getByReleasePlanIdAndId(PLAN_ID, VERIFICATION_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage(
            NotFoundExceptions.hypothesisVerificationOf(PLAN_ID, VERIFICATION_ID).getMessage());
  }

  @Test
  @DisplayName("仮説検証が見つからない404の文言は、計画が見つからない404の文言と区別でき、計画と仮説検証の両方のIDを含む")
  void shouldDistinguishVerificationNotFoundMessage() {
    String message =
        NotFoundExceptions.hypothesisVerificationOf(PLAN_ID, VERIFICATION_ID).getMessage();

    assertThat(message)
        .isNotEqualTo(NotFoundExceptions.releasePlan(PLAN_ID).getMessage())
        .contains(String.valueOf(PLAN_ID.value()))
        .contains(String.valueOf(VERIFICATION_ID.value()));
  }

  // ---- 既存の照会（POST の応答の読み直しで使う） ----

  @Test
  @DisplayName("IDで照会すると、リポジトリが返した仮説検証をそのまま返す（コマンドAPIが使う既存の findById を維持する）")
  void shouldKeepFindById() {
    HypothesisVerification target =
        verification(9401L, LocalDateTime.of(2026, 12, 14, 10, 0), null);
    when(hypothesisVerificationRepository.findById(VERIFICATION_ID))
        .thenReturn(Optional.of(target));

    assertThat(service.findById(VERIFICATION_ID)).containsSame(target);
  }
}
