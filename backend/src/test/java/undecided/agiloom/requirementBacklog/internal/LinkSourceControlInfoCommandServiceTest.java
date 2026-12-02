package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSourceControlLink;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.agiloom.requirementBacklog.spi.SourceControlInfoLinked;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("LinkSourceControlInfoCommandServiceのテスト")
class LinkSourceControlInfoCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1999L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(100L);
  private static final SnowflakeId NEW_ID = SnowflakeId.of(900L);
  private static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-12-02T00:00:00Z"), ZoneOffset.UTC);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 0, 0);

  private final BacklogItemRepository backlogItemRepository = mock(BacklogItemRepository.class);
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository =
      mock(ScrumTeamSubsetRepository.class);
  private final BacklogItemSourceControlLinkRepository linkRepository =
      mock(BacklogItemSourceControlLinkRepository.class);
  private final SnowflakeIdGenerator snowflakeIdGenerator = mock(SnowflakeIdGenerator.class);
  private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
  private final LinkSourceControlInfoCommandService service =
      new LinkSourceControlInfoCommandService(
          backlogItemRepository,
          scrumTeamSubsetRepository,
          linkRepository,
          snowflakeIdGenerator,
          eventPublisher,
          FIXED_CLOCK);

  private BacklogItem item() {
    return BacklogItem.builder()
        .id(ITEM_ID)
        .title("Item")
        .creatorName("Creator")
        .scrumTeamId(TEAM_ID)
        .status(BacklogItemStatus.ACCEPTED)
        .createdAt(LocalDateTime.now())
        .updatedAt(LocalDateTime.now())
        .build();
  }

  private ScrumTeamSubset team() {
    return ScrumTeamSubset.builder()
        .id(TEAM_ID)
        .name("Team")
        .poEmployeeId(PO_ID)
        .memberEmployeeIds(List.of(PO_ID, MEMBER_ID))
        .updatedAt(LocalDateTime.now())
        .build();
  }

  private void givenItemAndTeam() {
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item()));
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team()));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_ID);
    when(linkRepository.findByBacklogItemIdAndLinkTypeAndIdentifier(any(), any(), any()))
        .thenReturn(Optional.empty());
  }

  private LinkSourceControlInfoCommand command(SourceControlLinkType type, SnowflakeId actor) {
    return LinkSourceControlInfoCommand.builder()
        .backlogItemId(ITEM_ID)
        .linkType(type)
        .identifier("abc1234")
        .url("https://github.com/example/repo/commit/abc1234")
        .title("fix: バグ修正")
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("チームメンバーがコミットを関連付けたとき、リンクが保存され、関連付けイベントが発行される")
  void memberLinksCommit() {
    givenItemAndTeam();

    SnowflakeId id = service.execute(command(SourceControlLinkType.COMMIT, MEMBER_ID));

    assertThat(id).isEqualTo(NEW_ID);
    ArgumentCaptor<BacklogItemSourceControlLink> captor =
        ArgumentCaptor.forClass(BacklogItemSourceControlLink.class);
    verify(linkRepository).save(captor.capture());
    BacklogItemSourceControlLink saved = captor.getValue();
    assertThat(saved.getBacklogItemId()).isEqualTo(ITEM_ID);
    assertThat(saved.getLinkType()).isEqualTo(SourceControlLinkType.COMMIT);
    assertThat(saved.getIdentifier()).isEqualTo("abc1234");
    assertThat(saved.getUrl()).isEqualTo("https://github.com/example/repo/commit/abc1234");
    assertThat(saved.getTitle()).isEqualTo("fix: バグ修正");
    assertThat(saved.getLinkedBy()).isEqualTo(MEMBER_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(NOW);
    assertThat(saved.getUpdatedAt()).isEqualTo(NOW);
    ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    SourceControlInfoLinked event = (SourceControlInfoLinked) eventCaptor.getValue();
    assertThat(event.linkId()).isEqualTo(NEW_ID);
    assertThat(event.backlogItemId()).isEqualTo(ITEM_ID);
    assertThat(event.linkType()).isEqualTo(SourceControlLinkType.COMMIT);
    assertThat(event.identifier()).isEqualTo("abc1234");
    assertThat(event.scrumTeamId()).isEqualTo(TEAM_ID);
    assertThat(event.actorEmployeeId()).isEqualTo(MEMBER_ID);
    assertThat(event.occurredAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("コミット／ブランチ／PRの各種別で関連付けたとき、それぞれ保存される")
  void linksEachType() {
    givenItemAndTeam();

    for (SourceControlLinkType type : SourceControlLinkType.values()) {
      service.execute(command(type, PO_ID));
    }

    ArgumentCaptor<BacklogItemSourceControlLink> captor =
        ArgumentCaptor.forClass(BacklogItemSourceControlLink.class);
    verify(linkRepository, times(3)).save(captor.capture());
    assertThat(captor.getAllValues())
        .extracting(BacklogItemSourceControlLink::getLinkType)
        .containsExactly(
            SourceControlLinkType.COMMIT,
            SourceControlLinkType.BRANCH,
            SourceControlLinkType.PULL_REQUEST);
  }

  @Test
  @DisplayName("URLとタイトルを省略して関連付けたとき、nullで保存される")
  void optionalFieldsOmitted() {
    givenItemAndTeam();
    LinkSourceControlInfoCommand noOptionals =
        LinkSourceControlInfoCommand.builder()
            .backlogItemId(ITEM_ID)
            .linkType(SourceControlLinkType.BRANCH)
            .identifier("feature/login")
            .actorEmployeeId(MEMBER_ID)
            .build();

    service.execute(noOptionals);

    ArgumentCaptor<BacklogItemSourceControlLink> captor =
        ArgumentCaptor.forClass(BacklogItemSourceControlLink.class);
    verify(linkRepository).save(captor.capture());
    assertThat(captor.getValue().getUrl()).isNull();
    assertThat(captor.getValue().getTitle()).isNull();
  }

  @Test
  @DisplayName("バックログ項目が存在しないとき、エラーとなり保存されない")
  void itemNotFoundRejected() {
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(SourceControlLinkType.COMMIT, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(linkRepository, never()).save(any());
  }

  @Test
  @DisplayName("チームメンバーでない従業員が関連付けたとき、権限エラーとなり保存されない")
  void nonMemberRejected() {
    givenItemAndTeam();

    assertThatThrownBy(() -> service.execute(command(SourceControlLinkType.COMMIT, OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    verify(linkRepository, never()).save(any());
  }

  @Test
  @DisplayName("識別子が空のとき、エラーとなり保存されない")
  void blankIdentifierRejected() {
    givenItemAndTeam();
    LinkSourceControlInfoCommand blank =
        LinkSourceControlInfoCommand.builder()
            .backlogItemId(ITEM_ID)
            .linkType(SourceControlLinkType.COMMIT)
            .identifier(" ")
            .actorEmployeeId(MEMBER_ID)
            .build();

    assertThatThrownBy(() -> service.execute(blank))
        .isInstanceOf(IllegalArgumentException.class);
    verify(linkRepository, never()).save(any());
  }

  @Test
  @DisplayName("識別子が255文字を超えたとき、エラーとなり保存されない")
  void identifierTooLongRejected() {
    givenItemAndTeam();
    LinkSourceControlInfoCommand tooLong =
        LinkSourceControlInfoCommand.builder()
            .backlogItemId(ITEM_ID)
            .linkType(SourceControlLinkType.COMMIT)
            .identifier("a".repeat(BacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH + 1))
            .actorEmployeeId(MEMBER_ID)
            .build();

    assertThatThrownBy(() -> service.execute(tooLong))
        .isInstanceOf(IllegalArgumentException.class);
    verify(linkRepository, never()).save(any());
  }

  @Test
  @DisplayName("URLが2000文字を超えたとき、エラーとなり保存されない")
  void urlTooLongRejected() {
    givenItemAndTeam();
    LinkSourceControlInfoCommand tooLong =
        LinkSourceControlInfoCommand.builder()
            .backlogItemId(ITEM_ID)
            .linkType(SourceControlLinkType.COMMIT)
            .identifier("abc1234")
            .url("https://example.com/" + "a".repeat(BacklogItemSourceControlLink.URL_MAX_LENGTH))
            .actorEmployeeId(MEMBER_ID)
            .build();

    assertThatThrownBy(() -> service.execute(tooLong))
        .isInstanceOf(IllegalArgumentException.class);
    verify(linkRepository, never()).save(any());
  }

  @Test
  @DisplayName("タイトルが200文字を超えたとき、エラーとなり保存されない")
  void titleTooLongRejected() {
    givenItemAndTeam();
    LinkSourceControlInfoCommand tooLong =
        LinkSourceControlInfoCommand.builder()
            .backlogItemId(ITEM_ID)
            .linkType(SourceControlLinkType.COMMIT)
            .identifier("abc1234")
            .title("a".repeat(BacklogItemSourceControlLink.TITLE_MAX_LENGTH + 1))
            .actorEmployeeId(MEMBER_ID)
            .build();

    assertThatThrownBy(() -> service.execute(tooLong))
        .isInstanceOf(IllegalArgumentException.class);
    verify(linkRepository, never()).save(any());
  }

  @Test
  @DisplayName("同じ項目・種別・識別子のリンクが既にあるとき、重複エラーとなり保存されない")
  void duplicateRejected() {
    givenItemAndTeam();
    when(linkRepository.findByBacklogItemIdAndLinkTypeAndIdentifier(
            ITEM_ID, SourceControlLinkType.COMMIT, "abc1234"))
        .thenReturn(
            Optional.of(
                BacklogItemSourceControlLink.builder()
                    .id(SnowflakeId.of(800L))
                    .backlogItemId(ITEM_ID)
                    .linkType(SourceControlLinkType.COMMIT)
                    .identifier("abc1234")
                    .linkedBy(PO_ID)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build()));

    assertThatThrownBy(() -> service.execute(command(SourceControlLinkType.COMMIT, MEMBER_ID)))
        .isInstanceOf(IllegalStateException.class);
    verify(linkRepository, never()).save(any());
  }

  @Test
  @DisplayName("異なる種別で同じ識別子を関連付けたとき、保存できる")
  void sameIdentifierDifferentTypeAllowed() {
    givenItemAndTeam();

    SnowflakeId id = service.execute(command(SourceControlLinkType.BRANCH, MEMBER_ID));

    assertThat(id).isEqualTo(NEW_ID);
    verify(linkRepository).save(any());
  }
}
