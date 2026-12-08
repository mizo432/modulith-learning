package undecided.agiloom.productDiscovery.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * ユーザージャーニーエンティティ（INF-DIS-08）。
 *
 * <p>利用者の行動、課題、感情、機会を可視化します。1つのユーザージャーニーは1つのペルソナに属します（ID で参照）。 テーブル構造は 2_RDRASpec
 * の物理データモデル、桁数は項目辞書（2.11 user_journey）に、行動・課題の必須性と上限は UC-DIS-019 の制約に従います。
 */
@Entity
@Table(schema = "undecided_ag", name = "user_journeys")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class UserJourney {

  /** ジャーニー名の最大文字数（項目辞書 2.11）。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 場面の最大文字数（項目辞書 2.11）。 */
  public static final int SCENE_MAX_LENGTH = 200;

  /** 行動の最大文字数（UC-DIS-019 制約 2）。DB 列は TEXT のためアプリ側で検証する。 */
  public static final int ACTION_MAX_LENGTH = 1000;

  /** 課題の最大文字数（UC-DIS-019 制約 2）。DB 列は TEXT のためアプリ側で検証する。 */
  public static final int PROBLEM_MAX_LENGTH = 1000;

  /** 感情の最大文字数（項目辞書 2.11）。 */
  public static final int EMOTION_MAX_LENGTH = 100;

  /** 機会の最大文字数（UC-DIS-019 制約 2）。DB 列は TEXT のためアプリ側で検証する。 */
  public static final int OPPORTUNITY_MAX_LENGTH = 1000;

  /** ユーザージャーニーの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 関連するペルソナのID。 */
  @Column(name = "persona_id", nullable = false)
  protected SnowflakeId personaId;

  /** ジャーニー名。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 場面。 */
  @Column(length = SCENE_MAX_LENGTH)
  @Nullable protected String scene;

  /** 行動。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String action;

  /** 課題。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String problem;

  /** 感情。 */
  @Column(length = EMOTION_MAX_LENGTH)
  @Nullable protected String emotion;

  /** 機会。 */
  @Column(columnDefinition = "TEXT")
  @Nullable protected String opportunity;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;
}
