package undecided.agiloom.releaseManagement.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション（INF-AD-09）。記録の規則は {@link #record} に書く。
 *
 * <p>レトロスペクティブ（INF-AD-08）1 件に複数付く独立した集約で、レトロスペクティブは ID で参照する（docs/plans/issue-792-plan.md
 * R3・R11）。UC-AD-019 の「改善アクション」は内容（content）として持つ（R1）。アクション名・担当者・期限が同じなら同じ改善アクション
 * で、同一性はレトロスペクティブごとに一意とする（INF-AD-09 同一性、R7）。項目の最大文字数は定数を正とし、検証・列定義・テストはこの
 * 定数を参照する（ADR-002）。更新の規則は {@link #update} に書く。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "improvement_actions",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_improvement_actions_identity",
          columnNames = {"retrospective_id", "name", "assignee", "due_date"})
    })
@Getter
public class ImprovementAction {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ImprovementAction() {}

  /** アクション名の最大文字数（UC に定めがないため EVT-AD-012 に合わせる、R2）。 */
  public static final int NAME_MAX_LENGTH = 255;

  /** 内容（UC-AD-019 の「改善アクション」）の最大文字数（UC-AD-019 制約2、R1）。 */
  public static final int CONTENT_MAX_LENGTH = 1000;

  /** 担当者（名前）の最大文字数（UC に定めがないため EVT-AD-012 に合わせる、R5）。 */
  public static final int ASSIGNEE_MAX_LENGTH = 255;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /**
   * 進捗（UC-AD-020 の「進捗」）の最大文字数（項目辞書・INF・UC に定めがないため EVT-AD-013 の更新内容に合わせる、
   * docs/plans/issue-793-plan.md P2）。
   */
  public static final int PROGRESS_MAX_LENGTH = 2000;

  /** 改善アクションの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 関連レトロスペクティブの ID（必須、R3）。 */
  @Column(name = "retrospective_id", nullable = false, updatable = false)
  protected SnowflakeId retrospectiveId;

  /** アクション名（必須、R2）。 */
  @Column(nullable = false, length = NAME_MAX_LENGTH)
  protected String name;

  /** 内容（必須、UC-AD-019 制約1・制約2、R1）。 */
  @Column(nullable = false, length = CONTENT_MAX_LENGTH)
  protected String content;

  /** 担当者の名前（必須、UC-AD-019 制約1、R5）。 */
  @Column(nullable = false, length = ASSIGNEE_MAX_LENGTH)
  protected String assignee;

  /** 期限（必須、BUC-AD-08 制約1、R4）。 */
  @Column(name = "due_date", nullable = false)
  protected LocalDate dueDate;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected ImprovementActionStatus status;

  /**
   * 進捗（UC-AD-020 基本フロー4、docs/plans/issue-793-plan.md P1）。記録（UC-AD-019）では入力しないため、最初の更新までは null。
   */
  @Column(length = PROGRESS_MAX_LENGTH)
  protected @Nullable String progress;

  /** 作成者（記録した従業員の ID、R6）。 */
  @Column(name = "created_by", nullable = false, updatable = false)
  protected SnowflakeId createdBy;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private ImprovementAction(
      SnowflakeId id,
      SnowflakeId retrospectiveId,
      String name,
      String content,
      String assignee,
      LocalDate dueDate,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    this.id = id;
    this.retrospectiveId = retrospectiveId;
    this.name = name;
    this.content = content;
    this.assignee = assignee;
    this.dueDate = dueDate;
    this.status = ImprovementActionStatus.NOT_STARTED;
    this.createdBy = createdBy;
    this.createdAt = createdAt;
    this.updatedAt = createdAt;
  }

  /**
   * 改善アクションを記録する（UC-AD-019 基本フロー3〜5）。未着手（初期状態）で作り、更新日時は作成日時になる（R10）。関連
   * レトロスペクティブの存在、同一性、操作者の権限は呼び出し側で確かめる。
   *
   * @param id 改善アクションの ID
   * @param retrospectiveId 関連レトロスペクティブの ID
   * @param name アクション名
   * @param content 内容（UC-AD-019 の「改善アクション」）
   * @param assignee 担当者の名前
   * @param dueDate 期限
   * @param createdBy 作成者（記録した従業員の ID）
   * @param createdAt 作成日時
   * @return 新規の改善アクション
   * @throws NullPointerException 引数のいずれかが null の場合
   * @throws IllegalArgumentException アクション名・内容・担当者のいずれかが空白だけの場合（UC-AD-019 制約1）、または最大文字数を
   *     超える場合（制約2）
   */
  public static ImprovementAction record(
      SnowflakeId id,
      SnowflakeId retrospectiveId,
      String name,
      String content,
      String assignee,
      LocalDate dueDate,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(retrospectiveId, "retrospectiveId");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(content, "content");
    Objects.requireNonNull(assignee, "assignee");
    Objects.requireNonNull(dueDate, "dueDate");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(createdAt, "createdAt");
    ReleaseTextRules.requireText(name, "Name", NAME_MAX_LENGTH);
    ReleaseTextRules.requireText(content, "Content", CONTENT_MAX_LENGTH);
    ReleaseTextRules.requireText(assignee, "Assignee", ASSIGNEE_MAX_LENGTH);

    return new ImprovementAction(
        id, retrospectiveId, name, content, assignee, dueDate, createdBy, createdAt);
  }

  /**
   * 改善アクションの進捗と状態を修正する（UC-AD-020 基本フロー4〜6）。修正できるのは進捗と状態だけで（P4）、状態は遷移ルールに
   * 従う（制約2、{@link ImprovementActionStatus#canTransitionTo}）。終端状態（効果確認中）の改善アクションは、入力の検証より先に
   * 拒否する。拒否した場合は何も変えない。更新者は INF-AD-09 に属性がないため保存しない（P6）。関連レトロスペクティブの存在、
   * 所属、操作者の権限は呼び出し側で確かめる。
   *
   * @param progress 進捗
   * @param status 更新後の状態
   * @param now 更新日時
   * @throws NullPointerException 引数のいずれかが null の場合
   * @throws IllegalStateException 終端状態の改善アクションの場合、または状態遷移ルールに反する場合（制約2）
   * @throws IllegalArgumentException 進捗が空白だけの場合（制約1）、または最大文字数を超える場合
   */
  public void update(String progress, ImprovementActionStatus status, LocalDateTime now) {
    Objects.requireNonNull(progress, "progress");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(now, "now");
    if (this.status.isTerminal()) {
      throw new IllegalStateException(
          "Improvement action cannot be updated in status "
              + this.status
              + ": improvement action "
              + id.value());
    }
    if (!this.status.canTransitionTo(status)) {
      throw new IllegalStateException(
          "Improvement action cannot change status from "
              + this.status
              + " to "
              + status
              + ": improvement action "
              + id.value());
    }
    ReleaseTextRules.requireText(progress, "Progress", PROGRESS_MAX_LENGTH);

    this.progress = progress;
    this.status = status;
    this.updatedAt = now;
  }
}
