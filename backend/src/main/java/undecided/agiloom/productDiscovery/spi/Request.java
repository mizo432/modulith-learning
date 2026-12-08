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
 * 要望エンティティ（INF-DIS-04）。
 *
 * <p>顧客や利用者から受けた意見・要望を記録します。1つの要望は1つの課題に属します（ID で参照）。 要望名の桁数は 2_RDRASpec
 * の物理データモデル・項目辞書（2.7 request）に、詳細の必須性と上限は UC-DIS-013 の制約に従います。 requirementBacklog の
 * Feedback（INF-BL-03）とは業務領域の異なる別概念です。
 */
@Entity
@Table(schema = "undecided_ag", name = "requests")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Request {

  /** 要望名の最大文字数（項目辞書 2.7）。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 詳細の最大文字数（UC-DIS-013 制約 2）。DB 列は TEXT のためアプリ側で検証する。 */
  public static final int CONTENT_MAX_LENGTH = 2000;

  /** 提出者の最大文字数（課題の報告者・項目辞書 2.4 に揃える）。 */
  public static final int SUBMITTER_MAX_LENGTH = 100;

  /** 要望の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 関連する課題のID。 */
  @Column(name = "issue_id", nullable = false)
  protected SnowflakeId issueId;

  /** 要望名。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 詳細。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String content;

  /** 提出者（氏名の自由記述）。 */
  @Column(length = SUBMITTER_MAX_LENGTH)
  @Nullable protected String submitter;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  protected RequestStatus status;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;
}
