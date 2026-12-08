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
import undecided.agiloom.productDiscovery.internal.HypothesisRepository;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("HypothesisQueryServiceのテスト")
class HypothesisQueryServiceTest {

  private static final Sort EXPECTED_SORT =
      Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

  private static final SnowflakeId ISSUE_ID = SnowflakeId.of(900L);

  @Mock private HypothesisRepository hypothesisRepository;

  private HypothesisQueryService service;

  @BeforeEach
  void setUp() {
    service = new HypothesisQueryService(hypothesisRepository);
  }

  private Hypothesis hypothesis(long id, HypothesisStatus status) {
    return Hypothesis.builder()
        .id(SnowflakeId.of(id))
        .issueId(ISSUE_ID)
        .title("仮説" + id)
        .verificationMethod("検証方法" + id)
        .status(status)
        .createdAt(LocalDateTime.of(2026, 12, 8, 10, 0))
        .updatedAt(LocalDateTime.of(2026, 12, 8, 10, 0))
        .build();
  }

  @Test
  @DisplayName("IDを指定したとき、findByIdで該当の仮説を返す")
  void shouldFindById() {
    Hypothesis hypothesis = hypothesis(1L, HypothesisStatus.UNVERIFIED);
    when(hypothesisRepository.findById(SnowflakeId.of(1L))).thenReturn(Optional.of(hypothesis));

    assertThat(service.findById(SnowflakeId.of(1L))).contains(hypothesis);
  }

  @Test
  @DisplayName("条件を指定しないとき、全件を作成日時→IDの降順で返す")
  void shouldSearchAllWhenNoCondition() {
    List<Hypothesis> hypotheses =
        List.of(hypothesis(2L, HypothesisStatus.VERIFYING), hypothesis(1L, HypothesisStatus.UNVERIFIED));
    when(hypothesisRepository.findAll(EXPECTED_SORT)).thenReturn(hypotheses);

    assertThat(service.search(null, null)).isEqualTo(hypotheses);
  }

  @Test
  @DisplayName("課題IDのみ指定したとき、その課題の仮説を作成日時→IDの降順で返す")
  void shouldSearchByIssueId() {
    List<Hypothesis> hypotheses = List.of(hypothesis(3L, HypothesisStatus.UNVERIFIED));
    when(hypothesisRepository.findByIssueId(ISSUE_ID, EXPECTED_SORT)).thenReturn(hypotheses);

    assertThat(service.search(ISSUE_ID, null)).isEqualTo(hypotheses);
  }

  @Test
  @DisplayName("状態のみ指定したとき、その状態の仮説を作成日時→IDの降順で返す")
  void shouldSearchByStatus() {
    List<Hypothesis> hypotheses = List.of(hypothesis(4L, HypothesisStatus.SUPPORTED));
    when(hypothesisRepository.findByStatus(HypothesisStatus.SUPPORTED, EXPECTED_SORT))
        .thenReturn(hypotheses);

    assertThat(service.search(null, HypothesisStatus.SUPPORTED)).isEqualTo(hypotheses);
  }

  @Test
  @DisplayName("課題IDと状態を指定したとき、両方に合致する仮説を作成日時→IDの降順で返す")
  void shouldSearchByIssueIdAndStatus() {
    List<Hypothesis> hypotheses = List.of(hypothesis(5L, HypothesisStatus.REFUTED));
    when(hypothesisRepository.findByIssueIdAndStatus(
            ISSUE_ID, HypothesisStatus.REFUTED, EXPECTED_SORT))
        .thenReturn(hypotheses);

    assertThat(service.search(ISSUE_ID, HypothesisStatus.REFUTED)).isEqualTo(hypotheses);
  }
}
