package undecided.agiloom.productDiscovery.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 実験計画エンティティ（INF-DIS-11）。
 *
 * <p>仮説を検証する実験の計画・結果・学びを記録します。1つの実験計画は1つの仮説に属します（ID で参照）。 属性と桁数は 2_RDRASpec
 * の物理データモデル・項目辞書（2.6 experiment_plan）に従います。UC-DIS-025 の入力項目のうち目的・方法・期間は独立した列を持たず、
 * 計画内容に記述します。計画内容の必須性は UC-DIS-025 の制約（目的は必須）に従います。
 */
@Entity
@Table(schema = "undecided_ag", name = "experiment_plans")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class ExperimentPlan {

  /** 実験名の最大文字数（項目辞書 2.6）。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 実験計画の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 関連する仮説のID。 */
  @Column(name = "hypothesis_id", nullable = false)
  protected SnowflakeId hypothesisId;

  /** 実験名。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 計画内容（目的・方法・期間）。 */
  @Column(name = "plan_content", nullable = false, columnDefinition = "TEXT")
  protected String planContent;

  /** 実験の結果（UC-DIS-026 で記録）。 */
  @Column(columnDefinition = "TEXT")
  @Nullable protected String result;

  /** 実験から得られた学び（UC-DIS-026 で記録）。 */
  @Column(columnDefinition = "TEXT")
  @Nullable protected String learning;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  protected ExperimentPlanStatus status;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /**
   * 実験の実施結果と学びを記録し、完了状態にします（UC-DIS-026）。関連仮説・実験名・計画内容・作成日時は変更しません。
   *
   * @param result 実施結果
   * @param learning 学び
   * @param updatedAt 更新日時
   * @throws IllegalStateException 完了済み（終端状態）の実験計画に記録しようとした場合
   */
  public void recordResult(String result, @Nullable String learning, LocalDateTime updatedAt) {
    if (this.status.isTerminal()) {
      throw new IllegalStateException(
          "ExperimentPlan result cannot be recorded in status " + this.status);
    }
    this.result = result;
    this.learning = learning;
    this.status = ExperimentPlanStatus.COMPLETED;
    this.updatedAt = updatedAt;
  }
}
