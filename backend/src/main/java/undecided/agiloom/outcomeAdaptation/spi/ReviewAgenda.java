package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Review議題（INF-SR-03、UC-SR-004）。
 *
 * <p>{@link SprintReview} 集約の一部で、Sprint Review と一緒に保存する。同じ Sprint Review の中では議題名で同一性を判定する
 * （INF-SR-03 の同一性）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "sprint_review_agenda_items",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_sprint_review_agenda_items_title",
          columnNames = {"sprint_review_id", "title"})
    })
@Getter
public class ReviewAgenda {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ReviewAgenda() {}

  /** 議題名（title）の最大文字数。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 区分（agenda_type）コード値の最大文字数。 */
  public static final int AGENDA_TYPE_MAX_LENGTH = 20;

  /** 議題の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 区分（必須議題の判定に使う）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "agenda_type", nullable = false, length = AGENDA_TYPE_MAX_LENGTH)
  protected ReviewAgendaType agendaType;

  /** 議題名（必須、Sprint Review 内で一意）。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 順序（1 から、Review の進行順、UC-SR-004 制約2）。 */
  @Column(name = "display_order", nullable = false)
  protected int displayOrder;

  /** 説明（任意）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String description;

  /** 作成日時。議題を設定し直しても変わらない。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  private ReviewAgenda(
      SnowflakeId id,
      ReviewAgendaType agendaType,
      String title,
      int displayOrder,
      @Nullable String description,
      LocalDateTime createdAt) {
    this.id = id;
    this.agendaType = agendaType;
    this.title = title;
    this.displayOrder = displayOrder;
    this.description = description;
    this.createdAt = createdAt;
  }

  /**
   * 議題を作成する。
   *
   * @param id 議題の ID
   * @param agendaType 区分
   * @param title 議題名
   * @param displayOrder 順序（1 から）
   * @param description 説明（任意）
   * @param createdAt 作成日時
   * @return 議題
   */
  public static ReviewAgenda create(
      SnowflakeId id,
      ReviewAgendaType agendaType,
      String title,
      int displayOrder,
      @Nullable String description,
      LocalDateTime createdAt) {
    return new ReviewAgenda(id, agendaType, title, displayOrder, description, createdAt);
  }

  /** 同じ議題名の議題を設定し直す。ID と作成日時は変えない。 */
  void resetBy(ReviewAgenda agenda) {
    this.agendaType = agenda.agendaType;
    this.displayOrder = agenda.displayOrder;
    this.description = agenda.description;
  }
}
