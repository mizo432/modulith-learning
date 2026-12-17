package undecided.agiloom.priorityDecision.internal;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaStatus;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;

/**
 * 評価基準（INF-PR-01）の API の応答。定義・更新（UC-PR-001・UC-PR-002）の結果と、参照（UC-PR-003）の結果に共通して使う。ID は
 * JavaScript の Number 精度対策のため文字列で返す。評価項目は入力の順で返す。
 *
 * @param id 評価基準の ID
 * @param productId 評価基準を定義したプロダクトの ID
 * @param status 状態（コード値）
 * @param remarks 備考
 * @param items 評価項目（入力の順）
 * @param createdBy 定義者（従業員の ID）
 * @param createdAt 定義日時
 * @param updatedAt 更新日時
 */
record EvaluationCriteriaResponse(
    String id,
    String productId,
    EvaluationCriteriaStatus status,
    @Nullable String remarks,
    List<Item> items,
    String createdBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static EvaluationCriteriaResponse from(EvaluationCriteria criteria) {
    return new EvaluationCriteriaResponse(
        ResponseIds.of(criteria.getId()),
        ResponseIds.of(criteria.getProductId()),
        criteria.getStatus(),
        criteria.getRemarks(),
        criteria.getItems().stream().map(Item::from).toList(),
        ResponseIds.of(criteria.getCreatedBy()),
        criteria.getCreatedAt(),
        criteria.getUpdatedAt());
  }

  /**
   * 評価項目の応答。重みは小数 2 桁までの 10 進数のため、数値で返す。
   *
   * @param category 評価カテゴリ（コード値）
   * @param name 項目名
   * @param weight 重み
   */
  record Item(EvaluationCategory category, String name, BigDecimal weight) {

    static Item from(EvaluationCriterionItem item) {
      return new Item(item.getCategory(), item.getName(), item.getWeight());
    }
  }
}
