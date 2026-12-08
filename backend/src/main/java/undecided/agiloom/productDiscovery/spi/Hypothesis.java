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
 * 仮説エンティティ（INF-DIS-05）。
 *
 * <p>課題に対する検証可能な仮説と検証方法を記録します。1つの仮説は1つの課題に属します（ID で参照）。 属性と桁数は 2_RDRASpec
 * の物理データモデル・項目辞書（2.5 hypothesis）に従い、検証方法の必須性は UC-DIS-010 の制約に従います。
 */
@Entity
@Table(schema = "undecided_ag", name = "hypotheses")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Hypothesis {

  /** 仮説名の最大文字数（項目辞書 2.5）。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 検証方法の最大文字数（項目辞書 2.5）。 */
  public static final int VERIFICATION_METHOD_MAX_LENGTH = 200;

  /** 仮説の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 関連する課題のID。 */
  @Column(name = "issue_id", nullable = false)
  protected SnowflakeId issueId;

  /** 仮説名。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 仮説内容。 */
  @Column(name = "hypothesis_content", columnDefinition = "TEXT")
  @Nullable protected String hypothesisContent;

  /** 検証方法。 */
  @Column(name = "verification_method", nullable = false, length = VERIFICATION_METHOD_MAX_LENGTH)
  protected String verificationMethod;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  protected HypothesisStatus status;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /**
   * 仮説の内容と状態を更新します（UC-DIS-011）。関連課題と作成日時は変更しません。
   *
   * @param title 仮説名
   * @param hypothesisContent 仮説内容
   * @param verificationMethod 検証方法
   * @param status 更新後の状態
   * @param updatedAt 更新日時
   * @throws IllegalStateException 終端状態の仮説を更新しようとした場合、またはステートマシン図に無い遷移の場合
   */
  public void update(
      String title,
      @Nullable String hypothesisContent,
      String verificationMethod,
      HypothesisStatus status,
      LocalDateTime updatedAt) {
    if (this.status.isTerminal()) {
      throw new IllegalStateException("Hypothesis cannot be updated in status " + this.status);
    }
    if (!this.status.canTransitionTo(status)) {
      throw new IllegalStateException(
          "Hypothesis status cannot change from " + this.status + " to " + status);
    }
    this.title = title;
    this.hypothesisContent = hypothesisContent;
    this.verificationMethod = verificationMethod;
    this.status = status;
    this.updatedAt = updatedAt;
  }
}
