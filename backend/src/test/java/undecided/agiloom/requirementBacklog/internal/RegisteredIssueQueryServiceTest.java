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
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("RegisteredIssueQueryServiceの単体テスト（UC-BL-001）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RegisteredIssueQueryServiceTest {

  @Mock private RegisteredIssueRepository registeredIssueRepository;

  @Test
  @DisplayName("チームの一覧を取得したとき、登録済みの課題が含まれること")
  void shouldReturnIssuesForTeam() {
    SnowflakeId teamId = SnowflakeId.of(10L);
    RegisteredIssue issue =
        RegisteredIssue.builder()
            .id(SnowflakeId.of(100L))
            .scrumTeamId(teamId)
            .title("集計作業の自動化")
            .details("手作業の集計を自動化したい")
            .registrantEmployeeId(SnowflakeId.of(300L))
            .createdAt(LocalDateTime.of(2026, 1, 1, 10, 0))
            .updatedAt(LocalDateTime.of(2026, 1, 1, 10, 0))
            .build();
    when(registeredIssueRepository.findByScrumTeamId(teamId)).thenReturn(List.of(issue));

    RegisteredIssueQueryService service = new RegisteredIssueQueryService(registeredIssueRepository);
    List<RegisteredIssue> result = service.findByScrumTeamId(teamId);

    assertThat(result).containsExactly(issue);
  }
}
