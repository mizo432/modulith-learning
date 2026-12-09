package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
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
import undecided.agiloom.productDiscovery.internal.command.ConductKanoEvaluationCommand;
import undecided.agiloom.productDiscovery.internal.command.ConductKanoEvaluationCommandService;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommandService;
import undecided.agiloom.productDiscovery.internal.query.KanoEvaluationQueryService;
import undecided.agiloom.productDiscovery.spi.KanoAnswer;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.agiloom.productDiscovery.spi.KanoResponse;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Kano評価結果参照の統合テスト")
class KanoEvaluationQueryMediumTest {

  @Autowired private CreateKanoQuestionnaireCommandService createKanoQuestionnaireCommandService;
  @Autowired private ConductKanoEvaluationCommandService conductKanoEvaluationCommandService;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private RegisterRequestCommandService registerRequestCommandService;
  @Autowired private KanoEvaluationQueryService kanoEvaluationQueryService;
  @Autowired private KanoEvaluationRepository kanoEvaluationRepository;

  private SnowflakeId requestA;
  private SnowflakeId requestB;

  @BeforeEach
  void setUp() {
    kanoEvaluationRepository.deleteAll();
    SnowflakeId issueId =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("週次報告の作成に時間がかかる").build());
    requestA = registerRequest(issueId, "バックログをCSVで出力したい");
    requestB = registerRequest(issueId, "バーンダウンチャートを画像で保存したい");
  }

  private SnowflakeId registerRequest(SnowflakeId issueId, String title) {
    return registerRequestCommandService.execute(
        RegisterRequestCommand.builder().issueId(issueId).title(title).content(title).build());
  }

  /** 分類を指定した場合はその分類になる回答で評価済み、null の場合は未評価の Kano評価を保存する。 */
  private void saveKanoEvaluation(
      long id,
      SnowflakeId requestId,
      String questionId,
      @Nullable KanoClassification classification,
      LocalDateTime createdAt) {
    KanoEvaluation kanoEvaluation =
        KanoEvaluation.builder()
            .id(SnowflakeId.of(id))
            .requestId(requestId)
            .questionId(questionId)
            .functionalQuestion("機能的質問")
            .nonFunctionalQuestion("非機能的質問")
            .createdAt(createdAt)
            .updatedAt(createdAt)
            .build();
    if (classification == KanoClassification.ATTRACTIVE) {
      kanoEvaluation.evaluate(
          List.of(new KanoResponse(KanoAnswer.LIKE, KanoAnswer.NEUTRAL)), createdAt);
    } else if (classification == KanoClassification.MUST_BE) {
      kanoEvaluation.evaluate(
          List.of(new KanoResponse(KanoAnswer.EXPECT, KanoAnswer.DISLIKE)), createdAt);
    }
    kanoEvaluationRepository.saveAndFlush(kanoEvaluation);
  }

  @Test
  @DisplayName("Kano評価を実施したとき、IDでKano分類結果を参照できる")
  void shouldFindEvaluatedKanoEvaluationById() {
    SnowflakeId id =
        createKanoQuestionnaireCommandService.execute(
            CreateKanoQuestionnaireCommand.builder()
                .requestId(requestA)
                .questionId("Q-001")
                .functionalQuestion("バックログをCSVで出力できたら、どう感じますか？")
                .nonFunctionalQuestion("バックログをCSVで出力できなかったら、どう感じますか？")
                .build());
    conductKanoEvaluationCommandService.execute(
        ConductKanoEvaluationCommand.builder()
            .kanoEvaluationId(id)
            .responses(
                List.of(
                    new KanoResponse(KanoAnswer.LIKE, KanoAnswer.NEUTRAL),
                    new KanoResponse(KanoAnswer.LIKE, KanoAnswer.TOLERATE),
                    new KanoResponse(KanoAnswer.EXPECT, KanoAnswer.DISLIKE)))
            .build());

    KanoEvaluation found = kanoEvaluationQueryService.findById(id).orElseThrow();
    assertThat(found.getRequestId()).isEqualTo(requestA);
    assertThat(found.getQuestionId()).isEqualTo("Q-001");
    assertThat(found.getResponseCount()).isEqualTo(3);
    assertThat(found.getClassification()).isEqualTo(KanoClassification.ATTRACTIVE);
  }

  @Test
  @DisplayName("存在しないIDを参照したとき、空を返す")
  void shouldReturnEmptyWhenMissing() {
    assertThat(kanoEvaluationQueryService.findById(SnowflakeId.of(1L))).isEmpty();
  }

  @Test
  @DisplayName("条件なしで一覧を参照したとき、未評価を含む全件を作成日時の降順（同時刻はIDの降順）で返す")
  void shouldSearchAllNewestFirst() {
    LocalDateTime base = LocalDateTime.of(2026, 12, 9, 10, 0);
    saveKanoEvaluation(101L, requestA, "古い評価", KanoClassification.ATTRACTIVE, base);
    saveKanoEvaluation(102L, requestB, "新しい評価", null, base.plusHours(1));
    saveKanoEvaluation(103L, requestA, "同時刻でIDが大きい評価", KanoClassification.MUST_BE, base);

    assertThat(kanoEvaluationQueryService.search(null, null))
        .extracting(KanoEvaluation::getQuestionId)
        .containsExactly("新しい評価", "同時刻でIDが大きい評価", "古い評価");
  }

  @Test
  @DisplayName("要望・分類で絞り込んだとき、条件に合致するKano評価だけを返す")
  void shouldSearchByRequestIdAndClassification() {
    LocalDateTime base = LocalDateTime.of(2026, 12, 9, 10, 0);
    saveKanoEvaluation(201L, requestA, "要望Aの未評価", null, base);
    saveKanoEvaluation(202L, requestA, "要望Aの魅力", KanoClassification.ATTRACTIVE, base.plusMinutes(1));
    saveKanoEvaluation(203L, requestB, "要望Bの魅力", KanoClassification.ATTRACTIVE, base.plusMinutes(2));
    saveKanoEvaluation(204L, requestB, "要望Bの当たり前", KanoClassification.MUST_BE, base.plusMinutes(3));

    assertThat(kanoEvaluationQueryService.search(requestA, null))
        .extracting(KanoEvaluation::getQuestionId)
        .containsExactly("要望Aの魅力", "要望Aの未評価");
    assertThat(kanoEvaluationQueryService.search(null, KanoClassification.ATTRACTIVE))
        .extracting(KanoEvaluation::getQuestionId)
        .containsExactly("要望Bの魅力", "要望Aの魅力");
    assertThat(kanoEvaluationQueryService.search(requestB, KanoClassification.MUST_BE))
        .extracting(KanoEvaluation::getQuestionId)
        .containsExactly("要望Bの当たり前");
    assertThat(kanoEvaluationQueryService.search(requestA, KanoClassification.REVERSE)).isEmpty();
  }
}
