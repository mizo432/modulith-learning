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
 * Kano評価エンティティ（INF-DIS-10 Kano評価結果）。
 *
 * <p>要望ごとに、機能がある場合（機能的質問）・ない場合（非機能的質問）の質問を対で保持します（UC-DIS-022）。1つの Kano評価は1つの要望に属します（ID
 * で参照、物理データモデル）。桁数は 2_RDRASpec の項目辞書（2.8 kano_evaluation）に、質問の必須性は UC-DIS-022 の制約 1
 * に従います。回答数・分類は Kano評価（UC-DIS-023）で設定するため、作成時は未設定です。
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
}
