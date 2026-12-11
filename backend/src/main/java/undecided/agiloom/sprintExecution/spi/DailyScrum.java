package undecided.agiloom.sprintExecution.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * デイリースクラムの記録エンティティ（UC-SP-016）。
 *
 * <p>開発チームメンバーがスプリントの 1 日ごとに、Sprint Goal に向けた状況・障害・計画調整を記録する。
 * 同じスプリントの同じ日付の記録は 1 回のみ（論理削除済みを除く）。自由記述の列は TEXT とし、
 * 最大文字数は各定数で検証する。
 */
@Entity
@Table(schema = "undecided_ag", name = "daily_scrums")
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class DailyScrum {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected DailyScrum() {}

  /** Sprint Goal に向けた状況（goalStatus）の最大文字数（UC-SP-016 制約2「状況は1000文字以内」）。 */
  public static final int GOAL_STATUS_MAX_LENGTH = 1000;

  /** 障害（blockers）の最大文字数。 */
  public static final int BLOCKERS_MAX_LENGTH = 1000;

  /** 計画調整（planAdjustment）の最大文字数。 */
  public static final int PLAN_ADJUSTMENT_MAX_LENGTH = 1000;

  /** 昨日の作業（yesterdayWork）の最大文字数。 */
  public static final int YESTERDAY_WORK_MAX_LENGTH = 2000;

  /** 今日の予定（todayWork）の最大文字数。 */
  public static final int TODAY_WORK_MAX_LENGTH = 2000;

  /** デイリースクラムの記録の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id
  protected SnowflakeId id;

  /** 対象スプリントのID。 */
  @Column(name = "sprint_id", nullable = false)
  protected SnowflakeId sprintId;

  /** 記録した開発チームメンバーの従業員ID。 */
  @Column(name = "team_member_id", nullable = false)
  protected SnowflakeId teamMemberId;

  /** デイリースクラムの実施日（記録した日）。 */
  @Column(name = "scrum_date", nullable = false)
  protected LocalDate scrumDate;

  /** 昨日の作業。最大文字数は {@link #YESTERDAY_WORK_MAX_LENGTH}。 */
  @Column(name = "yesterday_work", columnDefinition = "TEXT")
  protected @Nullable String yesterdayWork;

  /** 今日の予定。最大文字数は {@link #TODAY_WORK_MAX_LENGTH}。 */
  @Column(name = "today_work", columnDefinition = "TEXT")
  protected @Nullable String todayWork;

  /** 障害。最大文字数は {@link #BLOCKERS_MAX_LENGTH}。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String blockers;

  /** Sprint Goal に向けた状況（必須）。最大文字数は {@link #GOAL_STATUS_MAX_LENGTH}。 */
  @Column(name = "goal_status", nullable = false, columnDefinition = "TEXT")
  protected String goalStatus;

  /** 計画調整。最大文字数は {@link #PLAN_ADJUSTMENT_MAX_LENGTH}。 */
  @Column(name = "plan_adjustment", columnDefinition = "TEXT")
  protected @Nullable String planAdjustment;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 論理削除日時。nullの場合は未削除。 */
  @Column(name = "deleted_at")
  protected @Nullable LocalDateTime deletedAt;

  /**
   * デイリースクラムの記録を新規作成する。作成日時・更新日時には {@code now} を設定する。
   *
   * @param id ID
   * @param sprintId 対象スプリントのID
   * @param teamMemberId 記録した開発チームメンバーの従業員ID
   * @param scrumDate 実施日
   * @param yesterdayWork 昨日の作業
   * @param todayWork 今日の予定
   * @param blockers 障害
   * @param goalStatus Sprint Goal に向けた状況
   * @param planAdjustment 計画調整
   * @param now 作成日時
   * @return 新規作成した記録
   */
  public static DailyScrum create(
      @NonNull SnowflakeId id,
      @NonNull SnowflakeId sprintId,
      @NonNull SnowflakeId teamMemberId,
      @NonNull LocalDate scrumDate,
      @Nullable String yesterdayWork,
      @Nullable String todayWork,
      @Nullable String blockers,
      @NonNull String goalStatus,
      @Nullable String planAdjustment,
      @NonNull LocalDateTime now) {
    return DailyScrum.builder()
        .id(id)
        .sprintId(sprintId)
        .teamMemberId(teamMemberId)
        .scrumDate(scrumDate)
        .yesterdayWork(yesterdayWork)
        .todayWork(todayWork)
        .blockers(blockers)
        .goalStatus(goalStatus)
        .planAdjustment(planAdjustment)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }
}
