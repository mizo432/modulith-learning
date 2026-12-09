package undecided.agiloom.productDiscovery.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Kano評価エンティティ（INF-DIS-10 Kano評価結果）。
 *
 * <p>要望ごとに、機能がある場合（機能的質問）・ない場合（非機能的質問）の質問を対で保持します（UC-DIS-022）。1つの Kano評価は1つの要望に属します（ID
 * で参照、物理データモデル）。桁数は 2_RDRASpec の項目辞書（2.8 kano_evaluation）に、質問の必須性は UC-DIS-022 の制約 1
 * に従います。回答数・分類は Kano評価（UC-DIS-023、{@link #evaluate}）で設定するため、作成時は未設定です。
 */
@Entity
@Table(schema = "undecided_ag", name = "kano_evaluations")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class KanoEvaluation {

  /** 質問IDの最大文字数（項目辞書 2.8）。 */
  public static final int QUESTION_ID_MAX_LENGTH = 50;

  /** 分類（区分値コード）の最大文字数（項目辞書 2.8）。 */
  public static final int CLASSIFICATION_MAX_LENGTH = 20;

  /** Kano評価の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 評価対象の要望のID。 */
  @Column(name = "request_id", nullable = false, updatable = false)
  protected SnowflakeId requestId;

  /** 質問ID。 */
  @Column(name = "question_id", length = QUESTION_ID_MAX_LENGTH)
  @Nullable protected String questionId;

  /** 機能的質問（機能がある場合の質問）。 */
  @Column(name = "functional_question", nullable = false, columnDefinition = "TEXT")
  protected String functionalQuestion;

  /** 非機能的質問（機能がない場合の質問）。 */
  @Column(name = "non_functional_question", nullable = false, columnDefinition = "TEXT")
  protected String nonFunctionalQuestion;

  /** 回答数。 */
  @Column(name = "response_count")
  @Nullable protected Integer responseCount;

  /** Kano分類。 */
  @Enumerated(EnumType.STRING)
  @Column(length = CLASSIFICATION_MAX_LENGTH)
  @Nullable protected KanoClassification classification;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /**
   * 回答を分類して Kano評価を実施します（UC-DIS-023）。再評価の場合は回答数・分類を上書きします。
   *
   * <p>各回答を Kano 評価表で分類し、最頻の分類を Kano評価の分類とします（同数の場合は {@link KanoClassification}
   * の宣言順で優先）。矛盾回答は分類の集計から除きますが、回答数には含めます。評価日時は更新日時で表します（物理データモデルに評価日時の列が無いため）。
   *
   * @param responses 収集した回答（1 件以上）
   * @param evaluatedAt 評価日時
   * @return 分類結果
   * @throws IllegalArgumentException 回答が空の場合、または全回答が矛盾回答で分類できない場合
   */
  public KanoClassification evaluate(List<KanoResponse> responses, LocalDateTime evaluatedAt) {
    if (responses == null || responses.isEmpty()) {
      throw new IllegalArgumentException("KanoEvaluation responses must not be empty");
    }
    Map<KanoClassification, Integer> counts = new EnumMap<>(KanoClassification.class);
    for (KanoResponse response : responses) {
      KanoClassification.classify(response.functionalAnswer(), response.nonFunctionalAnswer())
          .ifPresent(c -> counts.merge(c, 1, Integer::sum));
    }
    // 件数の多い分類を選び、同数のときは宣言順で先の（優先度の高い）分類を選ぶ
    Optional<KanoClassification> mostFrequent =
        counts.entrySet().stream()
            .max(
                Comparator.<Map.Entry<KanoClassification, Integer>>comparingInt(Map.Entry::getValue)
                    .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
            .map(Map.Entry::getKey);
    KanoClassification result =
        mostFrequent.orElseThrow(
            () ->
                new IllegalArgumentException(
                    "KanoEvaluation cannot be classified: all responses are questionable"));
    this.classification = result;
    this.responseCount = responses.size();
    this.updatedAt = evaluatedAt;
    return result;
  }
}
