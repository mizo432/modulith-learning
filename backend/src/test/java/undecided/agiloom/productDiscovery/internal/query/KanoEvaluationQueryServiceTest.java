package undecided.agiloom.productDiscovery.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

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
import org.springframework.data.domain.Sort;
import undecided.agiloom.productDiscovery.internal.KanoEvaluationRepository;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("KanoEvaluationQueryServiceのテスト")
class KanoEvaluationQueryServiceTest {

  private static final Sort EXPECTED_SORT =
      Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

  private static final SnowflakeId REQUEST_ID = SnowflakeId.of(900L);

  @Mock private KanoEvaluationRepository kanoEvaluationRepository;

  private KanoEvaluationQueryService service;

  @BeforeEach
  void setUp() {
    service = new KanoEvaluationQueryService(kanoEvaluationRepository);
  }

  private KanoEvaluation kanoEvaluation(long id) {
    return KanoEvaluation.builder()
        .id(SnowflakeId.of(id))
        .requestId(REQUEST_ID)
        .functionalQuestion("機能的質問" + id)
        .nonFunctionalQuestion("非機能的質問" + id)
        .createdAt(LocalDateTime.of(2026, 12, 9, 10, 0))
        .updatedAt(LocalDateTime.of(2026, 12, 9, 10, 0))
        .build();
  }

  @Test
  @DisplayName("IDを指定したとき、findByIdで該当のKano評価を返す")
  void shouldFindById() {
    KanoEvaluation kanoEvaluation = kanoEvaluation(1L);
    when(kanoEvaluationRepository.findById(SnowflakeId.of(1L)))
        .thenReturn(Optional.of(kanoEvaluation));

    assertThat(service.findById(SnowflakeId.of(1L))).contains(kanoEvaluation);
  }

  @Test
  @DisplayName("条件を指定しないとき、全件を作成日時→IDの降順で返す")
  void shouldSearchAllWhenNoCondition() {
    List<KanoEvaluation> kanoEvaluations = List.of(kanoEvaluation(2L), kanoEvaluation(1L));
    when(kanoEvaluationRepository.findAll(EXPECTED_SORT)).thenReturn(kanoEvaluations);

    assertThat(service.search(null, null)).isEqualTo(kanoEvaluations);
  }

  @Test
  @DisplayName("要望IDのみ指定したとき、その要望のKano評価を作成日時→IDの降順で返す")
  void shouldSearchByRequestId() {
    List<KanoEvaluation> kanoEvaluations = List.of(kanoEvaluation(3L));
    when(kanoEvaluationRepository.findByRequestId(REQUEST_ID, EXPECTED_SORT))
        .thenReturn(kanoEvaluations);

    assertThat(service.search(REQUEST_ID, null)).isEqualTo(kanoEvaluations);
  }

  @Test
  @DisplayName("分類のみ指定したとき、その分類のKano評価を作成日時→IDの降順で返す")
  void shouldSearchByClassification() {
    List<KanoEvaluation> kanoEvaluations = List.of(kanoEvaluation(4L));
    when(kanoEvaluationRepository.findByClassification(
            KanoClassification.ATTRACTIVE, EXPECTED_SORT))
        .thenReturn(kanoEvaluations);

    assertThat(service.search(null, KanoClassification.ATTRACTIVE)).isEqualTo(kanoEvaluations);
  }

  @Test
  @DisplayName("要望IDと分類を指定したとき、両方に合致するKano評価を作成日時→IDの降順で返す")
  void shouldSearchByRequestIdAndClassification() {
    List<KanoEvaluation> kanoEvaluations = List.of(kanoEvaluation(5L));
    when(kanoEvaluationRepository.findByRequestIdAndClassification(
            REQUEST_ID, KanoClassification.MUST_BE, EXPECTED_SORT))
        .thenReturn(kanoEvaluations);

    assertThat(service.search(REQUEST_ID, KanoClassification.MUST_BE)).isEqualTo(kanoEvaluations);
  }
}
