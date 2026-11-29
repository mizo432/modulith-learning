package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemCategory;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("CreateUndecidedItemCommandServiceの単体テスト（UC-BL-033）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CreateUndecidedItemCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);

  @Mock private UndecidedItemRepository undecidedItemRepository;

  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;

  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;

  private CreateUndecidedItemCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new CreateUndecidedItemCommandService(
            undecidedItemRepository,
            scrumTeamSubsetRepository,
            snowflakeIdGenerator,
            Clock.systemDefaultZone());
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(SnowflakeId.of(100L));
    when(undecidedItemRepository.save(any(UndecidedItem.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private CreateUndecidedItemCommand command(String title, UndecidedItemCategory category, SnowflakeId actor) {
    return CreateUndecidedItemCommand.builder()
        .scrumTeamId(TEAM_ID)
        .title(title)
        .category(category)
        .details("詳細メモ")
        .actorEmployeeId(actor)
        .build();
  }

  @Nested
  @DisplayName("登録")
  class CreateTest {

    @Test
    @DisplayName("チームメンバーがタイトルとカテゴリを指定して登録したとき、未決定状態で保存されること")
    void shouldCreateWithUndecidedStatus() {
      SnowflakeId result = service.execute(command("APIの認証方式", UndecidedItemCategory.DESIGN, MEMBER_ID));

      assertThat(result).isEqualTo(SnowflakeId.of(100L));
      ArgumentCaptor<UndecidedItem> captor = ArgumentCaptor.forClass(UndecidedItem.class);
      verify(undecidedItemRepository).save(captor.capture());
      UndecidedItem saved = captor.getValue();
      assertThat(saved.getStatus()).isEqualTo(UndecidedItemStatus.UNDECIDED);
      assertThat(saved.getTitle()).isEqualTo("APIの認証方式");
      assertThat(saved.getCategory()).isEqualTo(UndecidedItemCategory.DESIGN);
      assertThat(saved.getScrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(saved.getCreatorEmployeeId()).isEqualTo(MEMBER_ID);
    }

    @Test
    @DisplayName("タイトルが空のとき、登録が拒否されること")
    void shouldRejectEmptyTitle() {
      assertThatThrownBy(() -> service.execute(command("  ", UndecidedItemCategory.FUNCTION, MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("title");
      verify(undecidedItemRepository, never()).save(any());
    }

    @Test
    @DisplayName("カテゴリが未指定のとき、登録が拒否されること")
    void shouldRejectMissingCategory() {
      assertThatThrownBy(() -> service.execute(command("タイトル", null, MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("category");
      verify(undecidedItemRepository, never()).save(any());
    }

    @Test
    @DisplayName("チームメンバーでない従業員が登録したとき、権限エラーになること")
    void shouldDenyOutsider() {
      assertThatThrownBy(
              () -> service.execute(command("タイトル", UndecidedItemCategory.TEST, OUTSIDER_ID)))
          .isInstanceOf(BacklogItemPermissionDeniedException.class);
      verify(undecidedItemRepository, never()).save(any());
    }
  }
}
