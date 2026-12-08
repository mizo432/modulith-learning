package undecided.agiloom.productDiscovery.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import undecided.agiloom.productDiscovery.internal.IssueRepository;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("IssueQueryServiceのテスト")
class IssueQueryServiceTest {

  private static final Sort EXPECTED_SORT =
      Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

  @Mock private IssueRepository issueRepository;

  private IssueQueryService service;

  @BeforeEach
  void setUp() {
    service = new IssueQueryService(issueRepository);
  }

  private Issue issue(long id, IssueStatus status) {
    return Issue.builder()
        .id(SnowflakeId.of(id))
        .title("課題" + id)
        .status(status)
        .createdAt(LocalDateTime.of(2026, 12, 8, 10, 0))
        .updatedAt(LocalDateTime.of(2026, 12, 8, 10, 0))
        .build();
  }

  @Test
  @DisplayName("IDを指定したとき、findByIdで該当の課題を返す")
  void shouldFindById() {
    Issue issue = issue(1L, IssueStatus.NEW);
    when(issueRepository.findById(SnowflakeId.of(1L))).thenReturn(Optional.of(issue));

    assertThat(service.findById(SnowflakeId.of(1L))).contains(issue);
  }

  @Test
  @DisplayName("状態を指定しないとき、全件を作成日時→IDの降順で返す")
  void shouldSearchAllWhenNoStatus() {
    List<Issue> issues = List.of(issue(2L, IssueStatus.NEW), issue(1L, IssueStatus.RESOLVED));
    when(issueRepository.findAll(EXPECTED_SORT)).thenReturn(issues);

    assertThat(service.search(null)).isEqualTo(issues);
  }

  @Test
  @DisplayName("状態を指定したとき、その状態の課題を作成日時→IDの降順で返す")
  void shouldSearchByStatus() {
    List<Issue> issues = List.of(issue(3L, IssueStatus.INVESTIGATING));
    when(issueRepository.findByStatus(IssueStatus.INVESTIGATING, EXPECTED_SORT))
        .thenReturn(issues);

    assertThat(service.search(IssueStatus.INVESTIGATING)).isEqualTo(issues);
  }
}
