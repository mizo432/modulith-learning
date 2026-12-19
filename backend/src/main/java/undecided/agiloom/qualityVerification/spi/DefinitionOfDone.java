package undecided.agiloom.qualityVerification.spi;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * スクラムチームの Definition of Done（INF-QL-01、UC-QL-001 Definition of Doneを定義する、UC-QL-002 Definition of Doneを更新する）。
 *
 * <p>スクラムチームごとに 1 つだけ定義する（BUC-QL-01 の新規定義・更新の分岐、UC-QL-002 前置条件「既に存在すること」、
 * docs/plans/issue-1033-plan.md D1）。チームは他モジュール（productDiscovery）の管理対象のため ID で参照する。完成基準の項目
 * （{@link DefinitionOfDoneCriterion}）を入力の順に持ち、1 件以上必須（UC-QL-001 制約1）、各項目は {@link #CRITERION_MAX_LENGTH}
 * 文字以内（制約2）。タイトルは必須（INF-QL-01 属性一覧）。
 *
 * <p>状態は持たない（未定義は DoD がないことで表す）。最大文字数は以下の定数を正とし、検証・列定義・API の検証・テストはこの定数を
 * 参照する（ADR-002）。項目辞書・物理データモデルに定義がないため値は計画で決めた（issue-1033-plan.md M1・M7）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "definitions_of_done",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_definitions_of_done_scrum_team",
          columnNames = {"scrum_team_id"})
    })
public class DefinitionOfDone {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected DefinitionOfDone() {}

  /** タイトルの最大文字数（issue-1033-plan.md M7）。 */
  public static final int TITLE_MAX_LENGTH = 100;

  /** 完成基準の項目 1 件の最大文字数（UC-QL-001 制約2）。 */
  public static final int CRITERION_MAX_LENGTH = 500;

  /** DoD の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** DoD を定義したスクラムチームの ID。一意制約によりチームごとに 1 つだけ定義できる。 */
  @Column(name = "scrum_team_id", nullable = false, updatable = false)
  protected SnowflakeId scrumTeamId;

  /** タイトル（必須）。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 完成基準の項目（入力の順）。応答とイベントで常に使うため、DoD と一緒に読み込む。 */
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @JoinColumn(name = "definition_of_done_id", nullable = false, updatable = false)
  @OrderBy("displayOrder")
  protected List<DefinitionOfDoneCriterion> criteria = new ArrayList<>();

  /** 定義者（定義した従業員の ID）。 */
  @Column(name = "created_by", nullable = false, updatable = false)
  protected SnowflakeId createdBy;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 定義日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private DefinitionOfDone(
      SnowflakeId id,
      SnowflakeId scrumTeamId,
      String title,
      List<DefinitionOfDoneCriterion> criteria,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    this.id = id;
    this.scrumTeamId = scrumTeamId;
    this.title = title;
    placeCriteria(criteria);
    this.createdBy = createdBy;
    // PostgreSQL の timestamp はマイクロ秒までしか保持しないため、DB 往復で値が変わらないよう切り捨てる（#1287）
    this.createdAt = createdAt.truncatedTo(ChronoUnit.MICROS);
    this.updatedAt = this.createdAt;
  }

  /**
   * DoD を定義する（UC-QL-001 基本フロー3〜5）。更新日時は定義日時になる。完成基準の項目は入力の順に持つ。操作者の権限と、チームに DoD が
   * 未定義であることの検証は呼び出し側で行う。
   *
   * @param id DoD の ID
   * @param scrumTeamId DoD を定義するスクラムチームの ID
   * @param title タイトル（空白だけは未入力として扱う。前後の空白は保持する）
   * @param criteria 完成基準の項目（入力の順）
   * @param createdBy 定義した従業員の ID
   * @param createdAt 定義日時
   * @return 定義した DoD
   * @throws NullPointerException 引数のいずれかが null の場合
   * @throws IllegalArgumentException 完成基準の項目がない場合、タイトルが空白だけの場合、タイトルが最大文字数を超える場合
   */
  public static DefinitionOfDone define(
      SnowflakeId id,
      SnowflakeId scrumTeamId,
      String title,
      List<DefinitionOfDoneCriterion> criteria,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(scrumTeamId, "scrumTeamId");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(criteria, "criteria");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(createdAt, "createdAt");
    validateTitle(title);
    validateCriteriaPresent(criteria);
    return new DefinitionOfDone(id, scrumTeamId, title, criteria, createdBy, createdAt);
  }

  /**
   * 完成基準の項目を、入力の項目だけ（入力の順）に置き換える（UC-QL-002 基本フロー4・6、docs/plans/issue-1034-plan.md D3）。旧項目は
   * 集約から外れ、保存時に削除される。タイトル・定義者・定義日時は変えない（D4）。項目が更新前と同じでも更新日時を新しくする（D8）。
   * 操作者の権限と、DoD が存在することの検証は呼び出し側で行う。
   *
   * @param newCriteria 更新後の完成基準の項目（入力の順）
   * @param updatedAt 更新日時（マイクロ秒に切り捨てて保持する）
   * @throws NullPointerException 引数のいずれかが null の場合
   * @throws IllegalArgumentException 完成基準の項目がない場合（DoD は変えない）
   */
  public void updateCriteria(List<DefinitionOfDoneCriterion> newCriteria, LocalDateTime updatedAt) {
    Objects.requireNonNull(newCriteria, "criteria");
    Objects.requireNonNull(updatedAt, "updatedAt");
    validateCriteriaPresent(newCriteria);
    this.criteria.clear();
    placeCriteria(newCriteria);
    // 定義と同じく、DB 往復で値が変わらないようマイクロ秒に切り捨てる（#1287）
    this.updatedAt = updatedAt.truncatedTo(ChronoUnit.MICROS);
  }

  /**
   * 完成基準の項目を入力の順に加え、表示順を 0 から振る。JPA が管理する同じリストに加える（別のリストに差し替えると orphanRemoval
   * の管理から外れる）。
   */
  private void placeCriteria(List<DefinitionOfDoneCriterion> newCriteria) {
    for (DefinitionOfDoneCriterion criterion : newCriteria) {
      criterion.placeAt(this.criteria.size());
      this.criteria.add(criterion);
    }
  }

  /**
   * 完成基準の項目が 1 件以上あることを検証する（UC-QL-001・UC-QL-002 制約1）。
   *
   * @throws IllegalArgumentException 項目がない場合
   */
  private static void validateCriteriaPresent(List<DefinitionOfDoneCriterion> criteria) {
    if (criteria.isEmpty()) {
      throw new IllegalArgumentException("Definition of done requires at least one criterion");
    }
  }

  /**
   * タイトルを検証する（INF-QL-01 title 必須、ADR-002）。
   *
   * @throws IllegalArgumentException 空白だけの場合、または最大文字数を超える場合
   */
  private static void validateTitle(String title) {
    if (title.isBlank()) {
      throw new IllegalArgumentException("Definition of done title is required");
    }
    if (title.length() > TITLE_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Definition of done title must be at most " + TITLE_MAX_LENGTH + " characters");
    }
  }

  public SnowflakeId getId() {
    return id;
  }

  public SnowflakeId getScrumTeamId() {
    return scrumTeamId;
  }

  public String getTitle() {
    return title;
  }

  /** 完成基準の項目を入力の順に返す。集約の外から項目を変えられないよう、変更できないリストで返す。 */
  public List<DefinitionOfDoneCriterion> getCriteria() {
    return Collections.unmodifiableList(criteria);
  }

  public SnowflakeId getCreatedBy() {
    return createdBy;
  }

  public @Nullable Long getVersion() {
    return version;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }
}
