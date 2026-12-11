package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Objects;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Reviewフィードバックに関連付けた Story・Feature・Epic（UC-SR-007 基本フロー4・制約2）。
 *
 * <p>関連先は他モジュール（requirementBacklog など）の管理対象のため、種別と ID だけで参照する。
 *
 * @param itemType 関連先の種別
 * @param itemId 関連先の ID
 */
@Embeddable
public record ReviewFeedbackRelatedItem(
    @Enumerated(EnumType.STRING)
        @Column(name = "item_type", nullable = false, length = ReviewFeedback.RELATED_ITEM_TYPE_MAX_LENGTH)
        ReviewFeedbackRelatedItemType itemType,
    @Column(name = "item_id", nullable = false) SnowflakeId itemId) {

  public ReviewFeedbackRelatedItem {
    Objects.requireNonNull(itemType);
    Objects.requireNonNull(itemId);
  }
}
