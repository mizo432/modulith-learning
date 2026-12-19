package undecided.agiloom.qualityVerification.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import lombok.Getter;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done の完成基準の項目（例: コードレビュー済み、テスト合格、ドキュメント更新済み。UC-QL-001 基本フロー3）。
 *
 * <p>{@link DefinitionOfDone} 集約の一部で、DoD と一緒に保存する。内容は必須（UC-QL-001 制約1）で、
 * {@link DefinitionOfDone#CRITERION_MAX_LENGTH} 文字以内（制約2）。空白だけは未入力として扱い、前後の空白は保持する。同じ内容の項目は
 * 禁止しない（要求ソースに規定がない、docs/plans/issue-1033-plan.md D3）。
 */
@Entity
@Table(schema = "undecided_ag", name = "definition_of_done_criteria")
@Getter
public class DefinitionOfDoneCriterion {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected DefinitionOfDoneCriterion() {}

  /** 項目の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 項目の内容（必須）。 */
  @Column(nullable = false, updatable = false, length = DefinitionOfDone.CRITERION_MAX_LENGTH)
  protected String content;

  /** DoD の中での表示順（入力の順、0 始まり）。集約に加えたときに決まる。 */
  @Column(name = "display_order", nullable = false)
  protected int displayOrder;

  private DefinitionOfDoneCriterion(SnowflakeId id, String content) {
    this.id = id;
    this.content = content;
  }

  /**
   * 完成基準の項目を定義する。表示順は {@link DefinitionOfDone} に加えたときに決まる。
   *
   * @param id 項目の ID
   * @param content 項目の内容
   * @return 完成基準の項目
   * @throws NullPointerException 引数のいずれかが null の場合
   * @throws IllegalArgumentException 内容が空白だけの場合、または最大文字数を超える場合
   */
  public static DefinitionOfDoneCriterion define(SnowflakeId id, String content) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(content, "content");
    if (content.isBlank()) {
      throw new IllegalArgumentException("Definition of done criterion is required");
    }
    if (content.length() > DefinitionOfDone.CRITERION_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Definition of done criterion must be at most "
              + DefinitionOfDone.CRITERION_MAX_LENGTH
              + " characters");
    }
    return new DefinitionOfDoneCriterion(id, content);
  }

  /** 集約の中での表示順を決める。{@link DefinitionOfDone} が項目を加えるときだけ呼ぶ。 */
  void placeAt(int displayOrder) {
    this.displayOrder = displayOrder;
  }
}
