package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Mapツリー（SCR-007 ユーザーストーリーマップ）レスポンス（UC-BL-023 第1段）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class StoryMapTreeResponse {
  private SnowflakeId id;
  private String scrumTeamId;
  private String productId;
  private String mapName;
  private String description;
  private String status;
  private String statusLabel;
  private String mapVersion;
  private String creatorEmployeeId;
  private String updatedByEmployeeId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
  private List<String> personaIds;
  private List<ActivityNode> activities;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  static class ActivityNode {
    private String id;
    private String name;
    private String description;
    private String personaId;
    private int displayOrder;
    private List<TaskNode> tasks;
  }

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  static class TaskNode {
    private String id;
    private String name;
    private String description;
    private String expectedOutcome;
    private String painPoint;
    private String opportunity;
    private int displayOrder;
    private List<StoryNode> stories;
  }

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  static class StoryNode {
    private String placementId;
    private String backlogItemId;
    private String title;
    private Integer storyPoint;
    private String status;
    private String statusLabel;
    private int displayOrder;
  }
}
