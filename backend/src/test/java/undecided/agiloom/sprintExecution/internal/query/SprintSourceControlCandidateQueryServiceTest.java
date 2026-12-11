package undecided.agiloom.sprintExecution.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidateQuery;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("ソース管理情報の関連付け候補取得クエリサービスの単体テスト（UC-SP-018）")
class SprintSourceControlCandidateQueryServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(6001L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime DELETED_AT = LocalDateTime.of(2026, 12, 5, 9, 0);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Mock private SourceControlCandidateQuery sourceControlCandidateQuery;

  private SprintSourceControlCandidateQueryService service;

  @BeforeEach
  void setUp() {
    service =
        new SprintSourceControlCandidateQueryService(
            sprintRepository, sprintBacklogItemRepository, sourceControlCandidateQuery);
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, null)));
  }

  private Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3000L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.ACTIVE)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  private SprintBacklogItem item(SnowflakeId sprintId, @Nullable LocalDateTime deletedAt) {
    return SprintBacklogItem.create(
        ITEM_ID,
        sprintId,
        BACKLOG_ITEM_ID,
        "作業",
        TaskStatus.TODO,
        null,
        CREATED_AT,
        CREATED_AT,
        deletedAt);
  }

  @Test
  @DisplayName("候補を取得したとき、Sprint Backlog項目が参照するバックログ項目IDと種別でES-03へ問い合わせた結果を返す")
  void shouldReturnCandidatesFromEs03() {
    List<SourceControlCandidate> candidates =
        List.of(
            new SourceControlCandidate(
                SourceControlLinkType.PULL_REQUEST,
                "1075",
                "UC-SP-018 を実装する",
                "https://github.com/mizo432/modulith-learning/pull/1075"));
    when(sourceControlCandidateQuery.fetchCandidates(
            BACKLOG_ITEM_ID, SourceControlLinkType.PULL_REQUEST))
        .thenReturn(candidates);

    List<SourceControlCandidate> result =
        service.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.PULL_REQUEST);

    assertThat(result).containsExactlyElementsOf(candidates);
  }

  @Test
  @DisplayName("スプリントが存在しない・論理削除済みのとき、EntityNotFoundExceptionとなりES-03へ問い合わせない")
  void shouldThrowNotFoundWhenSprintMissingOrDeleted() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.COMMIT))
        .isInstanceOf(EntityNotFoundException.class);

    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(DELETED_AT)));
    assertThatThrownBy(() -> service.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.COMMIT))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(sourceControlCandidateQuery);
  }

  @Test
  @DisplayName("Sprint Backlog項目が存在しない・論理削除済み・別スプリント所属のとき、EntityNotFoundExceptionとなりES-03へ問い合わせない")
  void shouldThrowNotFoundWhenItemInvalid() {
    when(sprintBacklogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.COMMIT))
        .isInstanceOf(EntityNotFoundException.class);

    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, DELETED_AT)));
    assertThatThrownBy(() -> service.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.COMMIT))
        .isInstanceOf(EntityNotFoundException.class);

    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(OTHER_SPRINT_ID, null)));
    assertThatThrownBy(() -> service.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.COMMIT))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(sourceControlCandidateQuery);
  }

  @Test
  @DisplayName("ES-03への接続に失敗したとき、SourceControlExternalExceptionがそのまま伝わる（代替フロー4a）")
  void shouldPropagateEs03Failure() {
    SourceControlExternalException failure =
        new SourceControlExternalException("GitHub API connection failed");
    when(sourceControlCandidateQuery.fetchCandidates(BACKLOG_ITEM_ID, SourceControlLinkType.COMMIT))
        .thenThrow(failure);

    assertThatThrownBy(() -> service.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.COMMIT))
        .isSameAs(failure);
  }
}
