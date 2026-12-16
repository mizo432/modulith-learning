package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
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
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準の参照サービスの単体テスト（UC-PR-003 評価基準を参照する）。
 *
 * <p>サービスの依存は評価基準のリポジトリだけである。参照は UC-PR-003 の関連アクター（ACT-01・ACT-02・ACT-05）の全員に許す（UC 制約1
 * 「全ユーザーが参照できる」）ため、プロダクトでの役割を判定する {@code PriorityDecisionRoleCheck} を受け取らない。参照系のため
 * イベントの発行者も受け取らない（コンストラクタの引数で確かめる、docs/plans/issue-1018-plan.md N2）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("評価基準の参照サービスの単体テスト（UC-PR-003）")
class EvaluationCriteriaQueryServiceTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_PRODUCT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId DEFINED_BY = SnowflakeId.of(8001L);
  private static final SnowflakeId CRITERIA_ID = SnowflakeId.of(9101L);

  @Mock private EvaluationCriteriaRepository evaluationCriteriaRepository;

  private EvaluationCriteriaQueryService service;

  @BeforeEach
  void setUp() {
    // 依存はリポジトリだけ（役割の判定・イベントの発行・時計を受け取らない）
    service = new EvaluationCriteriaQueryService(evaluationCriteriaRepository);
  }

  private static EvaluationCriterionItem item(
      long id, EvaluationCategory category, String name, String weight) {
    return EvaluationCriterionItem.define(
        SnowflakeId.of(id), category, name, new BigDecimal(weight));
  }

  private static EvaluationCriteria definedCriteria() {
    return EvaluationCriteria.define(
        CRITERIA_ID,
        PRODUCT_ID,
        List.of(
            item(9201L, EvaluationCategory.VALUE, "顧客価値", "40"),
            item(9202L, EvaluationCategory.KANO, "Kano分類", "20"),
            item(9203L, EvaluationCategory.RISK, "技術リスク", "25"),
            item(9204L, EvaluationCategory.COST, "開発コスト", "15")),
        "四半期ごとに見直す",
        DEFINED_BY,
        LocalDateTime.of(2026, 12, 16, 10, 30));
  }

  @Test
  @DisplayName("プロダクトに評価基準が定義されているとき、そのプロダクトIDでリポジトリから取得した評価基準をそのまま返す（基本フロー3）")
  void shouldReturnCriteriaOfProduct() {
    EvaluationCriteria criteria = definedCriteria();
    when(evaluationCriteriaRepository.findByProductId(PRODUCT_ID)).thenReturn(Optional.of(criteria));

    EvaluationCriteria result = service.getByProductId(PRODUCT_ID);

    assertThat(result).isSameAs(criteria);
    verify(evaluationCriteriaRepository).findByProductId(PRODUCT_ID);
    // 参照は保存しない（UC 関連イベントなし、参照で状態を変えない）
    verifyNoMoreInteractions(evaluationCriteriaRepository);
  }

  @Test
  @DisplayName("プロダクトに評価基準が定義されていないとき、EntityNotFoundExceptionとなり、メッセージは更新APIと同じ「Evaluation criteria not found: product {id}」（代替フロー3a）")
  void shouldThrowNotFoundWhenUndefined() {
    when(evaluationCriteriaRepository.findByProductId(OTHER_PRODUCT_ID))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getByProductId(OTHER_PRODUCT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Evaluation criteria not found: product 1002");
    verify(evaluationCriteriaRepository).findByProductId(OTHER_PRODUCT_ID);
    verifyNoMoreInteractions(evaluationCriteriaRepository);
  }

  @Test
  @DisplayName("IDで取得するfindByIdは、コマンドAPIの応答のために従来どおりリポジトリの結果を返す（既存契約の維持）")
  void shouldKeepFindById() {
    EvaluationCriteria criteria = definedCriteria();
    when(evaluationCriteriaRepository.findById(CRITERIA_ID)).thenReturn(Optional.of(criteria));

    assertThat(service.findById(CRITERIA_ID)).containsSame(criteria);
  }
}
