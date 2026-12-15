package undecided.agiloom.releaseManagement.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブ（INF-AD-08）。記録の規則は {@link #record} に書く。
 *
 * <p>1 つのスプリントにレトロスペクティブは 1 つだけ（INF-AD-08 単一性）。スプリントは別モジュール（sprintExecution）の情報の
 * ため、ID だけで参照し FK は張らない（docs/plans/issue-790-plan.md R10）。UC-AD-017 の「振り返り内容」は Keep・Problem・Try の
 * 3 項目とし（R1）、改善アクションの入力は Try として記録する（R2）。項目の最大文字数・下限は定数を正とし、検証・列定義・テストは
 * この定数を参照する（ADR-002）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "retrospectives",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_retrospectives_sprint",
          columnNames = {"sprint_id"})
    })
@Getter
public class Retrospective {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Retrospective() {}

  /** Keep（続けること）の最大文字数（UC-AD-017 制約2）。 */
  public static final int KEEP_MAX_LENGTH = 2000;

  /** Problem（問題点）の最大文字数（UC-AD-017 制約2）。 */
  public static final int PROBLEM_MAX_LENGTH = 2000;

  /** Try（次に試すこと。改善アクションの入力）の最大文字数（UC-AD-017 制約2）。 */
  public static final int TRY_MAX_LENGTH = 2000;

  /** 参加者数の下限（資料に定めがないための設計判断、docs/plans/issue-790-plan.md）。 */
  public static final int PARTICIPANT_COUNT_MIN = 1;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** レトロスペクティブの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 対象のスプリントの ID。 */
  @Column(name = "sprint_id", nullable = false, updatable = false)
  protected SnowflakeId sprintId;

  /** 開催日時（必須、INF-AD-08、R5）。 */
  @Column(name = "held_at", nullable = false)
  protected LocalDateTime heldAt;

  /** Keep（任意。未入力は null）。 */
  @Column(name = "keep_item", length = KEEP_MAX_LENGTH)
  protected @Nullable String keep;

  /** Problem（任意。未入力は null）。 */
  @Column(name = "problem_item", length = PROBLEM_MAX_LENGTH)
  protected @Nullable String problem;

  /** Try（任意。未入力は null）。try は Java の予約語のため tryItem とする。 */
  @Column(name = "try_item", length = TRY_MAX_LENGTH)
  protected @Nullable String tryItem;

  /** 参加者数（任意。未入力は null）。 */
  @Column(name = "participant_count")
  protected @Nullable Integer participantCount;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected RetrospectiveStatus status;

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

  private Retrospective(
      SnowflakeId id,
      SnowflakeId sprintId,
      LocalDateTime heldAt,
      @Nullable String keep,
      @Nullable String problem,
      @Nullable String tryItem,
      @Nullable Integer participantCount,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    this.id = id;
    this.sprintId = sprintId;
    this.heldAt = heldAt;
    this.keep = keep;
    this.problem = problem;
    this.tryItem = tryItem;
    this.participantCount = participantCount;
    this.status = RetrospectiveStatus.RECORDED;
    this.createdBy = createdBy;
    this.createdAt = createdAt;
    this.updatedAt = createdAt;
  }

  /**
   * レトロスペクティブを記録する（UC-AD-017 基本フロー3〜5）。記録済（初期状態）で作り、更新日時は作成日時になる。Keep・Problem・Try
   * のうち空白だけの項目は未入力として扱う。対象スプリントの存在と操作者の権限は呼び出し側で確かめる。
   *
   * @param id レトロスペクティブの ID
   * @param sprintId 対象のスプリントの ID
   * @param heldAt 開催日時
   * @param keep Keep（任意。null または空白なら未入力）
   * @param problem Problem（任意。null または空白なら未入力）
   * @param tryItem Try（任意。null または空白なら未入力）
   * @param participantCount 参加者数（任意）
   * @param createdBy 作成者（記録した従業員の ID）
   * @param createdAt 作成日時
   * @return 新規のレトロスペクティブ
   * @throws NullPointerException 任意項目以外の引数のいずれかが null の場合
   * @throws IllegalArgumentException Keep・Problem・Try がすべて未入力の場合（UC-AD-017 制約1）、いずれかが最大文字数を超える
   *     場合（制約2）、または参加者数が下限を下回る場合
   */
  public static Retrospective record(
      SnowflakeId id,
      SnowflakeId sprintId,
      LocalDateTime heldAt,
      @Nullable String keep,
      @Nullable String problem,
      @Nullable String tryItem,
      @Nullable Integer participantCount,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(sprintId, "sprintId");
    Objects.requireNonNull(heldAt, "heldAt");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(createdAt, "createdAt");
    String normalizedKeep = ReleaseTextRules.normalizeOptionalText(keep, "Keep", KEEP_MAX_LENGTH);
    String normalizedProblem =
        ReleaseTextRules.normalizeOptionalText(problem, "Problem", PROBLEM_MAX_LENGTH);
    String normalizedTry = ReleaseTextRules.normalizeOptionalText(tryItem, "Try", TRY_MAX_LENGTH);
    if (normalizedKeep == null && normalizedProblem == null && normalizedTry == null) {
      throw new IllegalArgumentException("At least one of Keep, Problem or Try is required");
    }
    if (participantCount != null && participantCount < PARTICIPANT_COUNT_MIN) {
      throw new IllegalArgumentException(
          "Participant count must be at least " + PARTICIPANT_COUNT_MIN);
    }

    return new Retrospective(
        id,
        sprintId,
        heldAt,
        normalizedKeep,
        normalizedProblem,
        normalizedTry,
        participantCount,
        createdBy,
        createdAt);
  }
}
