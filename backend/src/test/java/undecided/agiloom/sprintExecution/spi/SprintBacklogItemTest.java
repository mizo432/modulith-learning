package undecided.agiloom.sprintExecution.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("SprintBacklogItemのテスト")
class SprintBacklogItemTest {

  private SprintBacklogItem createBacklogItem() {
    return SprintBacklogItem.builder()
        .id(SnowflakeId.of(1L))
        .sprintId(SnowflakeId.of(100L))
        .backlogItemId(SnowflakeId.of(200L))
        .workDescription("Implement login feature")
        .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();
  }

  @Nested
  @DisplayName("ビルダーのテスト")
  class BuilderTest {

    @Test
    @DisplayName("ビルダーでインスタンスが作成される")
    void shouldCreateInstanceWithBuilder() {
      SprintBacklogItem item = createBacklogItem();

      assertThat(item).isNotNull();
      assertThat(item.getWorkDescription()).isEqualTo("Implement login feature");
      assertThat(item.getStatus()).isEqualTo(TaskStatus.TODO);
    }

    @Test
    @DisplayName("デフォルトステータスはTODOである")
    void shouldHaveDefaultStatusTodo() {
      SprintBacklogItem item = createBacklogItem();

      assertThat(item.getStatus()).isEqualTo(TaskStatus.TODO);
    }
  }

  @Nested
  @DisplayName("updateStatusメソッドのテスト")
  class UpdateStatusMethodTest {

    @Test
    @DisplayName("ステータスが更新される")
    void shouldUpdateStatus() {
      SprintBacklogItem item = createBacklogItem();

      item.updateStatus(TaskStatus.IN_PROGRESS, LocalDateTime.now());

      assertThat(item.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
      assertThat(item.getUpdatedAt()).isNotNull();
    }

    @Test
    @DisplayName("全ステータスへ遷移できる")
    void shouldTransitionToAllStatuses() {
      SprintBacklogItem item = createBacklogItem();

      item.updateStatus(TaskStatus.IN_PROGRESS, LocalDateTime.now());
      assertThat(item.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);

      item.updateStatus(TaskStatus.IN_REVIEW, LocalDateTime.now());
      assertThat(item.getStatus()).isEqualTo(TaskStatus.IN_REVIEW);

      item.updateStatus(TaskStatus.DONE, LocalDateTime.now());
      assertThat(item.getStatus()).isEqualTo(TaskStatus.DONE);
    }
  }

  @Nested
  @DisplayName("assignToメソッドのテスト")
  class AssignToMethodTest {

    @Test
    @DisplayName("担当者設定が更新される")
    void shouldUpdateAssignee() {
      SprintBacklogItem item = createBacklogItem();
      SnowflakeId assigneeId = SnowflakeId.of(300L);

      item.assignTo(assigneeId, LocalDateTime.now());

      assertThat(item.getAssigneeId()).isEqualTo(assigneeId);
      assertThat(item.getUpdatedAt()).isNotNull();
    }
  }

  @Nested
  @DisplayName("updateメソッドのテスト")
  class UpdateMethodTest {

    @Test
    @DisplayName("全プロパティが更新される")
    void shouldUpdateAllProperties() {
      SprintBacklogItem item = createBacklogItem();
      SnowflakeId assigneeId = SnowflakeId.of(300L);

      item.update("New description", TaskStatus.IN_PROGRESS, assigneeId, LocalDateTime.now());

      assertThat(item.getWorkDescription()).isEqualTo("New description");
      assertThat(item.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
      assertThat(item.getAssigneeId()).isEqualTo(assigneeId);
      assertThat(item.getUpdatedAt()).isNotNull();
    }
  }

  @Nested
  @DisplayName("moveToメソッドのテスト（UC-SP-008）")
  class MoveToMethodTest {

    private final LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 9, 0);
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);

    private SprintBacklogItem item(TaskStatus status, SnowflakeId assigneeId) {
      return SprintBacklogItem.builder()
          .id(SnowflakeId.of(1L))
          .sprintId(SnowflakeId.of(100L))
          .backlogItemId(SnowflakeId.of(200L))
          .status(status)
          .assigneeId(assigneeId)
          .createdAt(createdAt)
          .updatedAt(createdAt)
          .build();
    }

    @Test
    @DisplayName("許可された遷移のとき、状態と更新日時が変わり、作成日時は変わらない")
    void shouldMoveToAllowedStatus() {
      SprintBacklogItem item = item(TaskStatus.IN_PROGRESS, SnowflakeId.of(300L));

      item.moveTo(TaskStatus.DONE, now);

      assertThat(item.getStatus()).isEqualTo(TaskStatus.DONE);
      assertThat(item.getUpdatedAt()).isEqualTo(now);
      assertThat(item.getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    @DisplayName("担当者が設定されているとき、未着手から作業中へ移動できる")
    void shouldStartWorkWhenAssigned() {
      SprintBacklogItem item = item(TaskStatus.TODO, SnowflakeId.of(300L));

      item.moveTo(TaskStatus.IN_PROGRESS, now);

      assertThat(item.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("定義されていない遷移のとき、IllegalStateExceptionをスローし状態を変えない")
    void shouldRejectUndefinedTransition() {
      SprintBacklogItem item = item(TaskStatus.TODO, SnowflakeId.of(300L));

      assertThatThrownBy(() -> item.moveTo(TaskStatus.DONE, now))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("TODO")
          .hasMessageContaining("DONE");
      assertThat(item.getStatus()).isEqualTo(TaskStatus.TODO);
      assertThat(item.getUpdatedAt()).isEqualTo(createdAt);
    }

    @Test
    @DisplayName("担当者が未設定のとき、作業中へ移動するとIllegalStateExceptionをスローする（COND-SP-02）")
    void shouldRejectStartWithoutAssignee() {
      SprintBacklogItem item = item(TaskStatus.TODO, null);

      assertThatThrownBy(() -> item.moveTo(TaskStatus.IN_PROGRESS, now))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("assignee");
      assertThat(item.getStatus()).isEqualTo(TaskStatus.TODO);
    }

    @Test
    @DisplayName("担当者が未設定でも、作業中以外への移動はできる")
    void shouldMoveToReviewWithoutAssignee() {
      SprintBacklogItem item = item(TaskStatus.IN_REVIEW, null);

      item.moveTo(TaskStatus.DONE, now);

      assertThat(item.getStatus()).isEqualTo(TaskStatus.DONE);
    }
  }

  @Nested
  @DisplayName("confirmIncrementメソッドのテスト（UC-SP-015）")
  class ConfirmIncrementMethodTest {

    private final LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 9, 0);
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 10, 10, 0);

    private SprintBacklogItem item(TaskStatus status) {
      return SprintBacklogItem.builder()
          .id(SnowflakeId.of(1L))
          .sprintId(SnowflakeId.of(100L))
          .backlogItemId(SnowflakeId.of(200L))
          .status(status)
          .assigneeId(SnowflakeId.of(300L))
          .createdAt(createdAt)
          .updatedAt(createdAt)
          .build();
    }

    @Test
    @DisplayName("作業中の項目が完成の定義を満たすとき、完了になり更新日時が変わり、作成日時は変わらない")
    void shouldConfirmFromInProgress() {
      SprintBacklogItem item = item(TaskStatus.IN_PROGRESS);

      item.confirmIncrement(true, now);

      assertThat(item.getStatus()).isEqualTo(TaskStatus.DONE);
      assertThat(item.getUpdatedAt()).isEqualTo(now);
      assertThat(item.getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    @DisplayName("レビュー中の項目が完成の定義を満たすとき、完了になる")
    void shouldConfirmFromInReview() {
      SprintBacklogItem item = item(TaskStatus.IN_REVIEW);

      item.confirmIncrement(true, now);

      assertThat(item.getStatus()).isEqualTo(TaskStatus.DONE);
      assertThat(item.getUpdatedAt()).isEqualTo(now);
    }

    @Test
    @DisplayName("完成の定義を満たさないとき、IllegalStateExceptionをスローし状態も更新日時も変えない（代替フロー4a）")
    void shouldRejectWhenDefinitionOfDoneNotSatisfied() {
      SprintBacklogItem item = item(TaskStatus.IN_REVIEW);

      assertThatThrownBy(() -> item.confirmIncrement(false, now))
          .isInstanceOf(IllegalStateException.class);
      assertThat(item.getStatus()).isEqualTo(TaskStatus.IN_REVIEW);
      assertThat(item.getUpdatedAt()).isEqualTo(createdAt);
    }

    @Test
    @DisplayName("未着手の項目は完成の定義を満たしても完了にできず、IllegalStateExceptionをスローする（COND-SP-04）")
    void shouldRejectFromTodo() {
      SprintBacklogItem item = item(TaskStatus.TODO);

      assertThatThrownBy(() -> item.confirmIncrement(true, now))
          .isInstanceOf(IllegalStateException.class);
      assertThat(item.getStatus()).isEqualTo(TaskStatus.TODO);
      assertThat(item.getUpdatedAt()).isEqualTo(createdAt);
    }

    @Test
    @DisplayName("完了済みの項目は再度完成確認できず、IllegalStateExceptionをスローする")
    void shouldRejectFromDone() {
      SprintBacklogItem item = item(TaskStatus.DONE);

      assertThatThrownBy(() -> item.confirmIncrement(true, now))
          .isInstanceOf(IllegalStateException.class);
      assertThat(item.getStatus()).isEqualTo(TaskStatus.DONE);
      assertThat(item.getUpdatedAt()).isEqualTo(createdAt);
    }
  }
}
