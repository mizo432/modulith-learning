package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.query.HypothesisQueryService;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("仮説参照の統合テスト")
class HypothesisQueryMediumTest {

  @Autowired private CreateHypothesisCommandService createHypothesisCommandService;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private HypothesisQueryService hypothesisQueryService;
  @Autowired private HypothesisRepository hypothesisRepository;

  private SnowflakeId issueA;
  private SnowflakeId issueB;

  @BeforeEach
  void setUp() {
    hypothesisRepository.deleteAll();
    issueA =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("見積もりの手戻りが多い").build());
    issueB =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("リリース後の不具合が多い").build());
  }

  private void saveHypothesis(
      long id,
      SnowflakeId issueId,
      String title,
      HypothesisStatus status,
      LocalDateTime createdAt) {
    hypothesisRepository.saveAndFlush(
        Hypothesis.builder()
            .id(SnowflakeId.of(id))
            .issueId(issueId)
            .title(title)
            .verificationMethod("検証方法")
            .status(status)
            .createdAt(createdAt)
            .updatedAt(createdAt)
            .build());
  }

  @Test
  @DisplayName("仮説を作成したとき、IDで詳細を参照できる")
  void shouldFindById() {
    SnowflakeId id =
        createHypothesisCommandService.execute(
            CreateHypothesisCommand.builder()
                .issueId(issueA)
                .title("見積もり前に要求を分割すれば手戻りが減る")
                .hypothesisContent("要求をINVEST基準で分割してから見積もる")
                .verificationMethod("2スプリント分の手戻り件数を比較する")
                .build());

    Hypothesis found = hypothesisQueryService.findById(id).orElseThrow();
    assertThat(found.getIssueId()).isEqualTo(issueA);
    assertThat(found.getTitle()).isEqualTo("見積もり前に要求を分割すれば手戻りが減る");
    assertThat(found.getHypothesisContent()).isEqualTo("要求をINVEST基準で分割してから見積もる");
    assertThat(found.getVerificationMethod()).isEqualTo("2スプリント分の手戻り件数を比較する");
    assertThat(found.getStatus()).isEqualTo(HypothesisStatus.UNVERIFIED);
  }

  @Test
  @DisplayName("存在しないIDを参照したとき、空を返す")
  void shouldReturnEmptyWhenMissing() {
    assertThat(hypothesisQueryService.findById(SnowflakeId.of(1L))).isEmpty();
  }

  @Test
  @DisplayName("条件なしで一覧を参照したとき、作成日時の降順（同時刻はIDの降順）で全件を返す")
  void shouldSearchAllNewestFirst() {
    LocalDateTime base = LocalDateTime.of(2026, 12, 8, 10, 0);
    saveHypothesis(101L, issueA, "古い仮説", HypothesisStatus.UNVERIFIED, base);
    saveHypothesis(102L, issueB, "新しい仮説", HypothesisStatus.VERIFYING, base.plusHours(1));
    saveHypothesis(103L, issueA, "同時刻でIDが大きい仮説", HypothesisStatus.UNVERIFIED, base);

    assertThat(hypothesisQueryService.search(null, null))
        .extracting(Hypothesis::getTitle)
        .containsExactly("新しい仮説", "同時刻でIDが大きい仮説", "古い仮説");
  }

  @Test
  @DisplayName("課題・状態で絞り込んだとき、条件に合致する仮説だけを返す")
  void shouldSearchByIssueIdAndStatus() {
    LocalDateTime base = LocalDateTime.of(2026, 12, 8, 10, 0);
    saveHypothesis(201L, issueA, "課題Aの未検証仮説", HypothesisStatus.UNVERIFIED, base);
    saveHypothesis(202L, issueA, "課題Aの支持仮説", HypothesisStatus.SUPPORTED, base.plusMinutes(1));
    saveHypothesis(203L, issueB, "課題Bの支持仮説", HypothesisStatus.SUPPORTED, base.plusMinutes(2));

    assertThat(hypothesisQueryService.search(issueA, null))
        .extracting(Hypothesis::getTitle)
        .containsExactly("課題Aの支持仮説", "課題Aの未検証仮説");
    assertThat(hypothesisQueryService.search(null, HypothesisStatus.SUPPORTED))
        .extracting(Hypothesis::getTitle)
        .containsExactly("課題Bの支持仮説", "課題Aの支持仮説");
    assertThat(hypothesisQueryService.search(issueA, HypothesisStatus.SUPPORTED))
        .extracting(Hypothesis::getTitle)
        .containsExactly("課題Aの支持仮説");
    assertThat(hypothesisQueryService.search(issueB, HypothesisStatus.REFUTED)).isEmpty();
  }
}
