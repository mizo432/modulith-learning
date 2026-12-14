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
 * リリースノート（INF-AD-02、UC-AD-004）。
 *
 * <p>1 つのリリース計画（INF-AD-01）にリリースノートは 1 つだけ（INF-AD-02 の単一性、INF-AD-01 と 1 対 1）。リリース名と
 * バージョンは計画が持つため複製せず、リリース計画の ID で参照する（docs/plans/issue-777-plan.md N3）。項目の最大文字数は
 * 定数を正とし、検証・列定義・テストはこの定数を参照する（ADR-002）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "release_notes",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_release_notes_release_plan",
          columnNames = {"release_plan_id"})
    })
@Getter
public class ReleaseNote {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ReleaseNote() {}

  /** 変更内容の最大文字数（UC-AD-004 制約2）。 */
  public static final int CHANGES_MAX_LENGTH = 5000;

  /** 既知の問題の最大文字数（資料に定めがないため変更内容に合わせる、docs/plans/issue-777-plan.md N2）。 */
  public static final int KNOWN_ISSUES_MAX_LENGTH = 5000;

  /** アップグレード手順の最大文字数（資料に定めがないため変更内容に合わせる、docs/plans/issue-777-plan.md N2）。 */
  public static final int UPGRADE_INSTRUCTIONS_MAX_LENGTH = 5000;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** リリースノートの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 対象のリリース計画の ID。 */
  @Column(name = "release_plan_id", nullable = false, updatable = false)
  protected SnowflakeId releasePlanId;

  /** 変更内容（必須）。 */
  @Column(nullable = false, length = CHANGES_MAX_LENGTH)
  protected String changes;

  /** 既知の問題（任意。未入力は null）。 */
  @Column(name = "known_issues", length = KNOWN_ISSUES_MAX_LENGTH)
  protected @Nullable String knownIssues;

  /** アップグレード手順（任意。未入力は null）。 */
  @Column(name = "upgrade_instructions", length = UPGRADE_INSTRUCTIONS_MAX_LENGTH)
  protected @Nullable String upgradeInstructions;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected ReleaseNoteStatus status;

  /** 公開日時（ドラフトの間は null）。 */
  @Column(name = "published_at")
  protected @Nullable LocalDateTime publishedAt;

  /** 作成者（作成した従業員の ID）。 */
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

  private ReleaseNote(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String changes,
      @Nullable String knownIssues,
      @Nullable String upgradeInstructions,
      SnowflakeId createdBy,
      LocalDateTime now) {
    this.id = id;
    this.releasePlanId = releasePlanId;
    this.changes = changes;
    this.knownIssues = knownIssues;
    this.upgradeInstructions = upgradeInstructions;
    this.status = ReleaseNoteStatus.DRAFT;
    this.publishedAt = null;
    this.createdBy = createdBy;
    this.createdAt = now;
    this.updatedAt = now;
  }

  /**
   * リリースノートを作成する（UC-AD-004 基本フロー3〜5）。状態はドラフト（DRAFT）、公開日時は未設定になる。操作者の権限と
   * 単一性の検証は呼び出し側で行う。
   *
   * @param id リリースノートの ID
   * @param releasePlanId 対象のリリース計画の ID
   * @param changes 変更内容
   * @param knownIssues 既知の問題（任意）。空白だけの場合は未入力として null にする
   * @param upgradeInstructions アップグレード手順（任意）。空白だけの場合は未入力として null にする
   * @param createdBy 作成した従業員の ID
   * @param now 作成日時
   * @return ドラフトのリリースノート
   * @throws NullPointerException ID・リリース計画 ID・変更内容・作成者・作成日時のいずれかが null の場合
   * @throws IllegalArgumentException 変更内容が空白の場合、または最大文字数を超える項目がある場合
   */
  public static ReleaseNote create(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String changes,
      @Nullable String knownIssues,
      @Nullable String upgradeInstructions,
      SnowflakeId createdBy,
      LocalDateTime now) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(releasePlanId, "releasePlanId");
    Objects.requireNonNull(changes, "changes");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(now, "now");
    return new ReleaseNote(
        id,
        releasePlanId,
        validChanges(changes),
        normalizedKnownIssues(knownIssues),
        normalizedUpgradeInstructions(upgradeInstructions),
        createdBy,
        now);
  }

  /**
   * リリースノートの変更内容・既知の問題・アップグレード手順を置き換え、更新日時を記録する（UC-AD-005 基本フロー4〜6）。任意項目を
   * 省略（null）または空白だけにした場合は未入力として null にする。ID・リリース計画・作成者・作成日時・状態・公開日時は変えない。
   * 3 項目をすべて検証してから書き換えるため、拒否した場合はどの項目も変わらない。操作者の権限の検証は呼び出し側で行う。
   *
   * @param changes 変更内容
   * @param knownIssues 既知の問題（任意）
   * @param upgradeInstructions アップグレード手順（任意）
   * @param now 更新日時
   * @throws NullPointerException 変更内容・更新日時のいずれかが null の場合
   * @throws IllegalStateException 終端状態（公開）のリリースノートの場合
   * @throws IllegalArgumentException 変更内容が空白の場合、または最大文字数を超える項目がある場合
   */
  public void update(
      String changes,
      @Nullable String knownIssues,
      @Nullable String upgradeInstructions,
      LocalDateTime now) {
    Objects.requireNonNull(changes, "changes");
    Objects.requireNonNull(now, "now");
    if (status.isTerminal()) {
      throw new IllegalStateException(
          "Release note cannot be updated in status " + status + ": release note " + id.value());
    }
    String validChanges = validChanges(changes);
    String normalizedKnownIssues = normalizedKnownIssues(knownIssues);
    String normalizedUpgradeInstructions = normalizedUpgradeInstructions(upgradeInstructions);

    this.changes = validChanges;
    this.knownIssues = normalizedKnownIssues;
    this.upgradeInstructions = normalizedUpgradeInstructions;
    this.updatedAt = now;
  }

  /**
   * 変更内容を検証して返す（UC-AD-004・UC-AD-005 制約1・制約2）。
   *
   * @throws IllegalArgumentException 空白だけの場合、または最大文字数を超える場合
   */
  private static String validChanges(String changes) {
    ReleaseTextRules.requireText(changes, "Changes", CHANGES_MAX_LENGTH);
    return changes;
  }

  /**
   * 既知の問題を正規化する。空白だけなら未入力として null にする。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合
   */
  private static @Nullable String normalizedKnownIssues(@Nullable String knownIssues) {
    return ReleaseTextRules.normalizeOptionalText(
        knownIssues, "Known issues", KNOWN_ISSUES_MAX_LENGTH);
  }

  /**
   * アップグレード手順を正規化する。空白だけなら未入力として null にする。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合
   */
  private static @Nullable String normalizedUpgradeInstructions(
      @Nullable String upgradeInstructions) {
    return ReleaseTextRules.normalizeOptionalText(
        upgradeInstructions, "Upgrade instructions", UPGRADE_INSTRUCTIONS_MAX_LENGTH);
  }
}
