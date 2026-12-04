package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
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
  @Nullable private String description;
  private String status;
  private String statusLabel;
  @Nullable private String mapVersion;
  private String creatorEmployeeId;
  @Nullable private String updatedByEmployeeId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
  private List<String> personaIds;
  private List<ActivityNode> activities;
  private List<ReleaseSliceNode> releaseSlices;

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  static class ActivityNode {
    private String id;
    private String name;
    @Nullable private String description;
    @Nullable private String personaId;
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
    @Nullable private String description;
    @Nullable private String expectedOutcome;
    @Nullable private String painPoint;
    @Nullable private String opportunity;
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
    @Nullable private Integer storyPoint;
    private String status;
    private String statusLabel;
    private int displayOrder;
  }

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  static class ReleaseSliceNode {
    private String id;
    private String name;
    @Nullable private String description;
    private int displayOrder;
    private int storyCount;
    private int totalStoryPoints;
    private List<AssignedStoryNode> stories;
  }

  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  static class AssignedStoryNode {
    private String assignmentId;
    private String backlogItemId;
    private String title;
    @Nullable private Integer storyPoint;
    private String status;
    private String statusLabel;
  }
}
