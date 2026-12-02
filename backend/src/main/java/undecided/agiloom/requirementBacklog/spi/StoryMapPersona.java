package undecided.agiloom.requirementBacklog.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Story Map Personaエンティティ（INF-BL-19、対応表）。
 *
 * <p>Story Mapと対象Personaの関連を表します（UC-BL-023）。1つのStory Mapに
 * 複数のPersonaを設定できます（BR-USM-02）。PersonaそのものはAG-01のマスタを
 * 参照するだけであり、ここでは識別子のみを保持します。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "story_map_personas",
    uniqueConstraints = @UniqueConstraint(columnNames = {"story_map_id", "persona_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class StoryMapPersona {

  /** 関連の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 属するStory Mapの識別子。 */
  @Column(name = "story_map_id", nullable = false)
  protected SnowflakeId storyMapId;

  /** 対象Personaの識別子（AG-01のPersonaマスタへの参照）。 */
  @Column(name = "persona_id", nullable = false)
  protected SnowflakeId personaId;

  /** 設定日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;
}
