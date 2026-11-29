package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemCategory;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("UndecidedItemQueryServiceの単体テスト（UC-BL-035）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UndecidedItemQueryServiceTest {

  @Mock private UndecidedItemRepository undecidedItemRepository;

  @Test
  @DisplayName("チームの一覧を取得したとき、登録済みの未決定事項が含まれること")
  void shouldReturnItemsForTeam() {
    SnowflakeId teamId = SnowflakeId.of(10L);
    UndecidedItem item =
        UndecidedItem.builder()
            .id(SnowflakeId.of(100L))
            .scrumTeamId(teamId)
            .title("APIの認証方式")
            .category(UndecidedItemCategory.DESIGN)
            .creatorEmployeeId(SnowflakeId.of(300L))
            .createdAt(LocalDateTime.of(2026, 1, 1, 10, 0))
            .updatedAt(LocalDateTime.of(2026, 1, 1, 10, 0))
            .build();
    when(undecidedItemRepository.findByScrumTeamId(teamId)).thenReturn(List.of(item));

    UndecidedItemQueryService service = new UndecidedItemQueryService(undecidedItemRepository);
    List<UndecidedItem> result = service.findByScrumTeamId(teamId);

    assertThat(result).containsExactly(item);
  }
}
