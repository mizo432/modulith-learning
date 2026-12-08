package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.query.IssueQueryService;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("課題参照の統合テスト")
class IssueQueryMediumTest {

  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private IssueQueryService issueQueryService;
  @Autowired private IssueRepository issueRepository;

  @BeforeEach
  void setUp() {
    issueRepository.deleteAll();
  }

  private void saveIssue(long id, String title, IssueStatus status, LocalDateTime createdAt) {
    issueRepository.saveAndFlush(
        Issue.builder()
            .id(SnowflakeId.of(id))
            .title(title)
            .status(status)
            .createdAt(createdAt)
            .updatedAt(createdAt)
            .build());
  }

  @Test
  @DisplayName("課題を登録したとき、IDで詳細を参照できる")
  void shouldFindById() {
    SnowflakeId id =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder()
                .title("見積もりの手戻りが多い")
                .background("要求の粒度がチームごとに異なる")
                .impact("スプリント計画が毎回やり直しになる")
                .reporter("山田 花子")
                .build());

    Issue found = issueQueryService.findById(id).orElseThrow();
    assertThat(found.getTitle()).isEqualTo("見積もりの手戻りが多い");
    assertThat(found.getBackground()).isEqualTo("要求の粒度がチームごとに異なる");
    assertThat(found.getImpact()).isEqualTo("スプリント計画が毎回やり直しになる");
    assertThat(found.getReporter()).isEqualTo("山田 花子");
    assertThat(found.getStatus()).isEqualTo(IssueStatus.NEW);
  }

  @Test
  @DisplayName("存在しないIDを参照したとき、空を返す")
  void shouldReturnEmptyWhenMissing() {
    assertThat(issueQueryService.findById(SnowflakeId.of(1L))).isEmpty();
  }

  @Test
  @DisplayName("条件なしで一覧を参照したとき、作成日時の降順（同時刻はIDの降順）で全件を返す")
  void shouldSearchAllNewestFirst() {
    LocalDateTime base = LocalDateTime.of(2026, 12, 8, 10, 0);
    saveIssue(101L, "古い課題", IssueStatus.NEW, base);
    saveIssue(102L, "新しい課題", IssueStatus.RESOLVED, base.plusHours(1));
    saveIssue(103L, "同時刻でIDが大きい課題", IssueStatus.NEW, base);

    assertThat(issueQueryService.search(null))
        .extracting(Issue::getTitle)
        .containsExactly("新しい課題", "同時刻でIDが大きい課題", "古い課題");
  }

  @Test
  @DisplayName("状態で絞り込んだとき、その状態の課題だけを返す")
  void shouldSearchByStatus() {
    LocalDateTime base = LocalDateTime.of(2026, 12, 8, 10, 0);
    saveIssue(201L, "新規の課題", IssueStatus.NEW, base);
    saveIssue(202L, "調査中の課題", IssueStatus.INVESTIGATING, base.plusMinutes(1));

    assertThat(issueQueryService.search(IssueStatus.INVESTIGATING))
        .extracting(Issue::getTitle)
        .containsExactly("調査中の課題");
    assertThat(issueQueryService.search(IssueStatus.ON_HOLD)).isEmpty();
  }
}
