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
 * 課題エンティティ（INF-DIS-03）。
 *
 * <p>業務上の困りごとや繰り返し発生する問題を、背景・影響とともに記録します。 属性と桁数は 2_RDRASpec の物理データモデル・項目辞書（2.4
 * issue）に従います。 requirementBacklog の RegisteredIssue（UC-BL-001）とは業務領域の異なる別概念です。
 */
@Entity
@Table(schema = "undecided_ag", name = "issues")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Issue {

  /** 課題名の最大文字数（項目辞書 2.4）。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 報告者の最大文字数（項目辞書 2.4）。 */
  public static final int REPORTER_MAX_LENGTH = 100;

  /** 課題の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 課題名。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 背景。 */
  @Column(columnDefinition = "TEXT")
  @Nullable protected String background;

  /** 影響。 */
  @Column(columnDefinition = "TEXT")
  @Nullable protected String impact;

  /** 報告者（氏名の自由記述）。 */
  @Column(length = REPORTER_MAX_LENGTH)
  @Nullable protected String reporter;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  protected IssueStatus status;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;
}
