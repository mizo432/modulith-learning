package undecided.agiloom.requirementBacklog.spi;

import static com.github.mizo432.shared.common.precondition.ObjectPrecondition.checkNotNull;
import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログアイテムエンティティ。
 *
 * <p>スクラムチームのバックログに登録されるアイテムを管理します。
 * チームメンバーとステークホルダー（チーム外の従業員。Issue #570 の決定）が提案でき、
 * 初期状態は {@link BacklogItemStatus#SUGGESTED} です。
 * 状態を {@link BacklogItemStatus#ACCEPTED} や {@link BacklogItemStatus#FROZEN} へ変更できるのは、
 * そのチームのSM（Scrum Master）とPO（Product Owner）のみです。
 * {@link BacklogItemStatus#FROZEN} から {@link BacklogItemStatus#SUGGESTED} への復帰は PO のみです。
 *
 * <p>所属チームについては、productDiscovery のエンティティを直接参照せず、チームIDのみを保持します。
 * 状態変更の可否は、イベントで連携された自領域のサブセット（internal の ScrumTeamSubset）が
 * 保持する PO／SM と操作者を照合して、コマンドサービス側で判定します。
 * スクラムチームは組織ユニットとして orgRole で管理する方針であり（Issue #575）、
 * 役割の正本は将来的に orgRole へ寄せます。現行実装ではサブセットの PO／SM で判定します。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(schema = "undecided_ag", name = "backlog_items")
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class BacklogItem {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected BacklogItem() {}

  /** タイトルの最大長。項目制約の単一の情報源（ADR-002）。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 作成者名の最大長。項目制約の単一の情報源（ADR-002）。 */
  public static final int CREATOR_NAME_MAX_LENGTH = 100;

  /** Valueの最小値。項目制約の単一の情報源（ADR-002）。 */
  public static final int VALUE_MIN_VALUE = 0;

  /** Valueの最大値。項目制約の単一の情報源（ADR-002）。 */
  public static final int VALUE_MAX_VALUE = 100;

  /** 業務ルールの内容の最大長。項目制約の単一の情報源（ADR-002）。 */
  public static final int BUSINESS_RULE_CONTENT_MAX_LENGTH = 2000;

  /** バックログアイテムの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** タイトル。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 説明。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String description;

  /** 状態（区分値）。DBにはコード値のみを保持する（ADR-003）。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  protected BacklogItemStatus status;

  /** 優先度（並び順の確定は未決定事項 Issue #571）。 */
  @Column protected @Nullable Integer priority;

  /** 作成者の従業員ID（チームメンバー、またはステークホルダー＝チーム外の従業員）。 */
  @Column(name = "creator_employee_id")
  protected @Nullable SnowflakeId creatorEmployeeId;

  /** 作成者名。 */
  @Column(name = "creator_name", nullable = false, length = CREATOR_NAME_MAX_LENGTH)
  protected String creatorName;

  /** 関連スプリントのID（未割り当ての場合はnull）。 */
  @Column(name = "sprint_id")
  protected @Nullable SnowflakeId sprintId;

  /** 所属するスクラムチームのID。他領域のエンティティは参照せず、IDのみを保持する。 */
  @Column(name = "scrum_team_id", nullable = false)
  protected SnowflakeId scrumTeamId;

  /** 分割元のバックログアイテムID。 */
  @Column(name = "parent_item_id")
  protected @Nullable SnowflakeId parentItemId;

  /** Value（ビジネス価値の定量的評価、0〜100）。null可。 */
  @Column(name = "value")
  protected @Nullable Integer value;

  /** 品質カテゴリ（狩野式品質モデル）。Valueから自動計算される（ADR-003）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "quality_category", length = 20)
  protected @Nullable QualityCategory qualityCategory;

  /** ストーリーポイント（見積もり値）。フィボナッチ数列の値のみ許容。null可。 */
  @Column(name = "story_point")
  protected @Nullable Integer storyPoint;

  /** 業務ルールの内容（UC-BL-014）。未登録の場合はnull。 */
  @Column(name = "business_rule_content", columnDefinition = "TEXT")
  protected @Nullable String businessRuleContent;

  /** 業務ルールの例外（UC-BL-014）。未登録の場合はnull。 */
  @Column(name = "business_rule_exception", columnDefinition = "TEXT")
  protected @Nullable String businessRuleException;

  /** 業務ルールに付随する受入条件（UC-BL-014）。未登録の場合はnull。 */
  @Column(name = "business_rule_acceptance_criteria", columnDefinition = "TEXT")
  protected @Nullable String businessRuleAcceptanceCriteria;

  /** リファインメント完了日時（UC-BL-018）。未実施の場合はnull。 */
  @Column(name = "refined_at")
  protected @Nullable LocalDateTime refinedAt;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 楽観ロック用のバージョン番号。JPAが管理するフィールドであり、ビルダーでは設定しない。 */
  @Version
  @Column(name = "version")
  protected @Nullable Integer version;

  /**
   * バックログアイテムの内容を更新します。
   *
   * @param title 更新後のタイトル（nullの場合は変更なし）
   * @param description 更新後の説明（nullの場合は変更なし）
   * @param priority 更新後の優先度（nullの場合は変更なし）
   * @param sprintId 更新後の関連スプリントID（nullの場合は変更なし）
   * @param value 更新後のValue（nullの場合は変更なし）
   */
  public void update(
      @Nullable String title,
      @Nullable String description,
      @Nullable Integer priority,
      @Nullable SnowflakeId sprintId,
      @Nullable Integer value, @NonNull LocalDateTime now) {
    if (title != null) {
      checkNonEmpty(title, () -> new IllegalArgumentException("BacklogItem title must not be empty"));
      this.title = title;
    }
    if (description != null) {
      this.description = description;
    }
    if (priority != null) {
      this.priority = priority;
    }
    if (sprintId != null) {
      this.sprintId = sprintId;
    }
    if (value != null) {
      validateValue(value);
      this.value = value;
    }
    this.qualityCategory = calculateQualityCategory(this.value);
    this.updatedAt = now;
  }

  /**
   * スプリントに割り当てます（Issue #525）。割り当ては状態を変えません。
   *
   * @param sprintId 割り当て先スプリントID
   */
  public void assignToSprint(@NonNull SnowflakeId sprintId, @NonNull LocalDateTime now) {
    checkNotNull(sprintId, () -> new IllegalArgumentException("sprintId must not be null"));
    this.sprintId = sprintId;
    this.updatedAt = now;
  }

  /** スプリント割り当てを解除します（Issue #525）。 */
  public void unassignFromSprint(@NonNull LocalDateTime now) {
    this.sprintId = null;
    this.updatedAt = now;
  }

  /**
   * 状態を変更します。
   *
   * <p>許可される遷移は以下の通りです：
   * <ul>
   *   <li>SUGGESTED → ACCEPTED（Value が設定されていること）
   *   <li>SUGGESTED → FROZEN
   *   <li>ACCEPTED → READY（スクラムチームメンバー全員が実行可能）
   *   <li>READY → SUGGESTED（スクラムチームメンバー全員が実行可能）
   *   <li>READY → ACCEPTED（StoryPoint はクリアされる。スクラムチームメンバー全員が実行可能）
   *   <li>READY → ESTIMATED（StoryPoint が設定されていること。スクラムチームメンバー全員が実行可能）
   *   <li>ESTIMATED → READY（StoryPoint は保持。スクラムチームメンバー全員が実行可能）
   *   <li>ESTIMATED → IN_PROGRESS（スプリントに割り当てられていること。スクラムチームメンバー全員が実行可能）
   *   <li>IN_PROGRESS → DONE（スクラムチームメンバー全員が実行可能）
   *   <li>FROZEN → SUGGESTED（PO のみが実行可能。権限判定はコマンドサービス側で行う）
   * </ul>
   * 変更できる主体の判定は呼び出し側（コマンドサービス）がサブセットの保持する
   * PO／SM／メンバー情報と照合して事前に行います。
   * 状態遷移の履歴はロングタームイベントパターン（{@link BacklogItemStatusChanged} イベント）で
   * 担保するため、専用の監査ログは持ちません（Issue #572 の決定）。
   *
   * @param target 遷移先の状態
   * @throws IllegalStateException 許可されていない遷移の場合
   * @throws IllegalArgumentException ACCEPTED 遷移時に Value が未設定の場合、
   *                                  ESTIMATED 遷移時に StoryPoint が未設定の場合
   */
  public void changeStatus(@NonNull BacklogItemStatus target, @NonNull LocalDateTime now) {
    checkNotNull(target, () -> new IllegalArgumentException("target status must not be null"));
    switch (this.status) {
      case SUGGESTED -> {
        switch (target) {
          case ACCEPTED -> {
            if (this.value == null) {
              throw new IllegalArgumentException("BacklogItem value must be set before accepting");
            }
            validateValue(this.value);
            this.status = target;
            this.updatedAt = now;
          }
          case FROZEN -> {
            this.status = target;
            this.updatedAt = now;
          }
          default -> throw new IllegalStateException(
              "Invalid status transition: " + this.status + " -> " + target);
        }
      }
      case ACCEPTED -> {
        if (target == BacklogItemStatus.READY) {
          this.status = target;
          this.updatedAt = now;
        } else {
          throw new IllegalStateException(
              "Invalid status transition: " + this.status + " -> " + target);
        }
      }
      case READY -> {
        if (target == BacklogItemStatus.SUGGESTED) {
          this.status = target;
          this.updatedAt = now;
        } else if (target == BacklogItemStatus.ACCEPTED) {
          this.status = target;
          this.storyPoint = null;
          this.updatedAt = now;
        } else if (target == BacklogItemStatus.ESTIMATED) {
          if (this.storyPoint == null) {
            throw new IllegalArgumentException("StoryPoint must be set before estimating");
          }
          StoryPoint.of(this.storyPoint);
          this.status = target;
          this.updatedAt = now;
        } else {
          throw new IllegalStateException(
              "Invalid status transition: " + this.status + " -> " + target);
        }
      }
      case ESTIMATED -> {
        if (target == BacklogItemStatus.READY) {
          this.status = target;
          this.updatedAt = now;
        } else if (target == BacklogItemStatus.IN_PROGRESS) {
          if (this.sprintId == null || this.sprintId.isEmpty()) {
            throw new IllegalArgumentException(
                "BacklogItem must be assigned to a sprint before starting");
          }
          this.status = target;
          this.updatedAt = now;
        } else {
          throw new IllegalStateException(
              "Invalid status transition: " + this.status + " -> " + target);
        }
      }
      case IN_PROGRESS -> {
        if (target == BacklogItemStatus.DONE) {
          this.status = target;
          this.updatedAt = now;
        } else {
          throw new IllegalStateException(
              "Invalid status transition: " + this.status + " -> " + target);
        }
      }
      case FROZEN -> {
        if (target == BacklogItemStatus.SUGGESTED) {
          this.status = target;
          this.updatedAt = now;
        } else {
          throw new IllegalStateException(
              "Invalid status transition: " + this.status + " -> " + target);
        }
      }
      default -> {
        throw new IllegalStateException(
            "Invalid status transition: " + this.status + " -> " + target);
      }
    }
  }

  public void completeForSplit(@NonNull LocalDateTime now) {
    if (this.status == BacklogItemStatus.DONE) {
      throw new IllegalStateException("BacklogItem is already done");
    }
    this.status = BacklogItemStatus.DONE;
    this.updatedAt = now;
  }

  public @Nullable SnowflakeId getParentItemId() {
    return parentItemId;
  }

  /**
   * ストーリーポイント（見積もり値）を設定します。
   *
   * <p>ESTIMATED 状態での再評価（値の変更）も許可します（#642で決定）。
   * 設定された値はフィボナッチ数列の値である必要があります。
   *
   * @param storyPoint 設定するストーリーポイント値（null可。nullの場合は変更なし）
   * @throws IllegalArgumentException 値がフィボナッチ数列にない場合
   */
  public void setStoryPoint(@Nullable Integer storyPoint, @NonNull LocalDateTime now) {
    if (storyPoint != null) {
      StoryPoint.of(storyPoint);
    }
    this.storyPoint = storyPoint;
    this.updatedAt = now;
  }

  /**
   * 現在のストーリーポイントを返します。
   *
   * @return ストーリーポイント値。未設定の場合は null
   */
  public @Nullable Integer getStoryPoint() {
    return storyPoint;
  }

  /**
   * 業務ルールを登録します（UC-BL-014）。
   *
   * <p>既に業務ルールが登録されている場合は、新しい内容で上書きします。
   * 登録できる主体の判定は呼び出し側（コマンドサービス）がサブセットの保持する
   * メンバー情報と照合して事前に行います。
   *
   * @param content 業務ルールの内容（必須、{@link #BUSINESS_RULE_CONTENT_MAX_LENGTH}文字以内）
   * @param exception 業務ルールの例外（null可）
   * @param acceptanceCriteria 業務ルールに付随する受入条件（null可）
   * @throws IllegalArgumentException 内容が未入力の場合、または最大長を超える場合
   */
  public void registerBusinessRule(
      @Nullable String content,
      @Nullable String exception,
      @Nullable String acceptanceCriteria,
      @NonNull LocalDateTime now) {
    if (content == null || content.isBlank()) {
      throw new IllegalArgumentException("Business rule content must not be empty");
    }
    if (content.length() > BUSINESS_RULE_CONTENT_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Business rule content must be at most "
              + BUSINESS_RULE_CONTENT_MAX_LENGTH
              + " characters");
    }
    this.businessRuleContent = content;
    this.businessRuleException = exception;
    this.businessRuleAcceptanceCriteria = acceptanceCriteria;
    this.updatedAt = now;
  }

  /**
   * リファインメントを完了します（UC-BL-018）。
   *
   * <p>リファインメント完了日時を記録します。既に完了している場合も、
   * 新しい日時で上書きします（リファインメントは反復して行う作業のため）。
   * 完了できる主体の判定は呼び出し側（コマンドサービス）がサブセットの保持する
   * メンバー情報と照合して事前に行います。
   *
   * @param now 完了日時
   */
  public void completeRefinement(@NonNull LocalDateTime now) {
    this.refinedAt = now;
    this.updatedAt = now;
  }

  /**
   * Valueの範囲を検証します。
   *
   * <p>nullの場合は通過します（必須チェックは対象外）。
   * 範囲外（0未満または100超過）の場合は {@link IllegalArgumentException} をスローします。
   *
   * @param value 検証対象のValue
   * @throws IllegalArgumentException 範囲外の場合
   */
  private void validateValue(Integer value) {
    if (value == null) {
      return;
    }
    if (value < VALUE_MIN_VALUE || value > VALUE_MAX_VALUE) {
      throw new IllegalArgumentException(
          "BacklogItem value must be between " + VALUE_MIN_VALUE + " and " + VALUE_MAX_VALUE);
    }
  }

  /**
   * Value から品質カテゴリを計算します。
   *
   * @param value バックログアイテムの Value
   * @return 対応する品質カテゴリ。Value が null の場合は null
   */
  private static @Nullable QualityCategory calculateQualityCategory(@Nullable Integer value) {
    return QualityCategory.fromValue(value);
  }

  /**
   * バックログアイテムをビルダーパターンで構築します。
   *
   * <p>ビルダーの {@code build()} 時に {@code value} から {@code qualityCategory} を自動計算し、
   * {@code status} が未設定の場合は {@link BacklogItemStatus#SUGGESTED} を、
   * {@code createdAt}・{@code updatedAt} が未設定の場合は例外をスローします。
   */
  @Builder(builderMethodName = "builder")
  private static BacklogItem build(
      SnowflakeId id,
      String title,
      @Nullable String description,
      BacklogItemStatus status,
      @Nullable Integer priority,
      @Nullable SnowflakeId creatorEmployeeId,
      String creatorName,
      @Nullable SnowflakeId sprintId,
      SnowflakeId scrumTeamId,
      @Nullable SnowflakeId parentItemId,
      @Nullable Integer value,
      @Nullable Integer storyPoint,
      @Nullable String businessRuleContent,
      @Nullable String businessRuleException,
      @Nullable String businessRuleAcceptanceCriteria,
      @Nullable LocalDateTime refinedAt,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
    BacklogItem item = new BacklogItem();
    item.id = id;
    item.title = title;
    item.description = description;
    item.status = status != null ? status : BacklogItemStatus.SUGGESTED;
    item.priority = priority;
    item.creatorEmployeeId = creatorEmployeeId;
    item.creatorName = creatorName;
    item.sprintId = sprintId;
    item.scrumTeamId = scrumTeamId;
    item.parentItemId = parentItemId;
    item.value = value;
    item.storyPoint = storyPoint;
    item.businessRuleContent = businessRuleContent;
    item.businessRuleException = businessRuleException;
    item.businessRuleAcceptanceCriteria = businessRuleAcceptanceCriteria;
    item.refinedAt = refinedAt;
    if (createdAt == null) {
      throw new IllegalArgumentException("createdAt must not be null");
    }
    if (updatedAt == null) {
      throw new IllegalArgumentException("updatedAt must not be null");
    }
    item.createdAt = createdAt;
    item.updatedAt = updatedAt;
    item.qualityCategory = calculateQualityCategory(value);
    return item;
  }
}
