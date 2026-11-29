package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemCategory;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("UpdateUndecidedItemStatusCommandServiceの単体テスト（UC-BL-034）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UpdateUndecidedItemStatusCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(100L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);

  @Mock private UndecidedItemRepository undecidedItemRepository;

  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;

  private UpdateUndecidedItemStatusCommandService service;
  private UndecidedItem item;

  @BeforeEach
  void setUp() {
    service =
        new UpdateUndecidedItemStatusCommandService(
            undecidedItemRepository, scrumTeamSubsetRepository, Clock.systemDefaultZone());
    item =
        UndecidedItem.builder()
            .id(ITEM_ID)
            .scrumTeamId(TEAM_ID)
            .title("APIの認証方式")
            .category(UndecidedItemCategory.DESIGN)
            .creatorEmployeeId(MEMBER_ID)
            .createdAt(LocalDateTime.of(2026, 1, 1, 10, 0))
            .updatedAt(LocalDateTime.of(2026, 1, 1, 10, 0))
            .build();
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(undecidedItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item));
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team));
  }

  private UpdateUndecidedItemStatusCommand command(
      UndecidedItemStatus target, String decisionContent, String rejectionReason, SnowflakeId actor) {
    return UpdateUndecidedItemStatusCommand.builder()
        .undecidedItemId(ITEM_ID)
        .targetStatus(target)
        .decisionContent(decisionContent)
        .rejectionReason(rejectionReason)
        .actorEmployeeId(actor)
        .build();
  }

  @Nested
  @DisplayName("状態更新")
  class UpdateTest {

    @Test
    @DisplayName("チームメンバーが決定内容を記録して決定済みにしたとき、状態と決定内容が保存されること")
    void shouldDecideWithContent() {
      service.execute(command(UndecidedItemStatus.DECIDED, "OAuth2を採用する", null, MEMBER_ID));

      assertThat(item.getStatus()).isEqualTo(UndecidedItemStatus.DECIDED);
      assertThat(item.getDecisionContent()).isEqualTo("OAuth2を採用する");
      verify(undecidedItemRepository).save(item);
    }

    @Test
    @DisplayName("チームメンバーが却下理由を記録して却下にしたとき、状態と却下理由が保存されること")
    void shouldRejectWithReason() {
      service.execute(command(UndecidedItemStatus.REJECTED, null, "優先度が低いため見送る", MEMBER_ID));

      assertThat(item.getStatus()).isEqualTo(UndecidedItemStatus.REJECTED);
      assertThat(item.getRejectionReason()).isEqualTo("優先度が低いため見送る");
      verify(undecidedItemRepository).save(item);
    }

    @Test
    @DisplayName("決定内容が空のとき、更新が拒否されること")
    void shouldRejectEmptyDecisionContent() {
      assertThatThrownBy(
              () -> service.execute(command(UndecidedItemStatus.DECIDED, "  ", null, MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("Decision content");
      assertThat(item.getStatus()).isEqualTo(UndecidedItemStatus.UNDECIDED);
    }

    @Test
    @DisplayName("決定済みの未決定事項を却下しようとしたとき、状態遷移エラーになること")
    void shouldRejectTransitionFromDecided() {
      item.decide("OAuth2を採用する", LocalDateTime.now());

      assertThatThrownBy(
              () ->
                  service.execute(
                      command(UndecidedItemStatus.REJECTED, null, "不要になった", MEMBER_ID)))
          .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("チームメンバーでない従業員が更新したとき、権限エラーになること")
    void shouldDenyOutsider() {
      assertThatThrownBy(
              () ->
                  service.execute(
                      command(UndecidedItemStatus.DECIDED, "決定内容", null, OUTSIDER_ID)))
          .isInstanceOf(BacklogItemPermissionDeniedException.class);
      assertThat(item.getStatus()).isEqualTo(UndecidedItemStatus.UNDECIDED);
    }
  }
}
