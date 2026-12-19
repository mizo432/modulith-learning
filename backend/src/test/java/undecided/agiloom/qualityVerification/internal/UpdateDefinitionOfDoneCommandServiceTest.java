package undecided.agiloom.qualityVerification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneCriterion;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneUpdated;
import undecided.agiloom.qualityVerification.spi.QualityVerificationRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Definition of Done 更新コマンドサービスの単体テスト（UC-QL-002 Definition of Doneを更新する）。
 *
 * <p>判定は権限（403、対象チームの SM または開発者、ACT-03・ACT-04）→ DoD があること（404、前置条件2）→ 入力の検証（400）の順
 * （docs/plans/issue-1034-plan.md D2）。既存の DoD の完成基準の項目を入力どおりに置き換えて保存し（D3）、保存の後に EVT-QL-002
 * （{@link DefinitionOfDoneUpdated}）を 1 回だけ発行する（D9）。拒否したときは保存も発行もしない。楽観ロックの競合は包まずに伝える
 * （D5）。日時はナノ秒を含む固定 Clock から取り、マイクロ秒に切り捨てた値になることを確かめる（#1287）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Definition of Done更新コマンドサービスの単体テスト（UC-QL-002）")
class UpdateDefinitionOfDoneCommandServiceTest {

  // スクラムチーム ID・操作者・定義者・DoD ID・項目 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId DEFINED_BY = SnowflakeId.of(8002L);
  private static final SnowflakeId DOD_ID = SnowflakeId.of(9101L);
  private static final SnowflakeId ID_1 = SnowflakeId.of(9301L);
  private static final SnowflakeId ID_2 = SnowflakeId.of(9302L);
  private static final SnowflakeId ID_3 = SnowflakeId.of(9303L);
  private static final String TITLE = "チームAの完成の定義";
  private static final List<String> DEFINED_CRITERIA = List.of("コードレビュー済み", "単体テスト合格");
  private static final List<String> NEW_CRITERIA =
      List.of("結合テスト合格", "コードレビュー済み", "リリースノート更新済み");

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime DEFINED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME_WITH_NANOS =
      LocalDateTime.of(2026, 12, 20, 15, 45, 30, 987_654_321);
  private static final LocalDateTime FIXED_TIME_TRUNCATED =
      LocalDateTime.of(2026, 12, 20, 15, 45, 30, 987_654_000);
  private static final Clock FIXED_CLOCK =
      Clock.fixed(FIXED_TIME_WITH_NANOS.atZone(ZONE).toInstant(), ZONE);

  @Mock private DefinitionOfDoneRepository definitionOfDoneRepository;
  @Mock private QualityVerificationRoleCheck qualityVerificationRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateDefinitionOfDoneCommandService service;

  /** チームに定義済みの DoD（テストごとに作り直す）。 */
  private DefinitionOfDone existing;

  @BeforeEach
  void setUp() {
    service =
        new UpdateDefinitionOfDoneCommandService(
            definitionOfDoneRepository,
            qualityVerificationRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
    existing =
        DefinitionOfDone.define(
            DOD_ID,
            SCRUM_TEAM_ID,
            TITLE,
            List.of(
                DefinitionOfDoneCriterion.define(SnowflakeId.of(9201L), DEFINED_CRITERIA.get(0)),
                DefinitionOfDoneCriterion.define(SnowflakeId.of(9202L), DEFINED_CRITERIA.get(1))),
            DEFINED_BY,
            DEFINED_AT);
  }

  private static UpdateDefinitionOfDoneCommand command(List<String> criteria) {
    return new UpdateDefinitionOfDoneCommand(SCRUM_TEAM_ID, criteria, ACTOR_ID);
  }

  private static UpdateDefinitionOfDoneCommand command() {
    return command(NEW_CRITERIA);
  }

  private void givenActorIsScrumMasterOrDeveloper(boolean allowed) {
    when(qualityVerificationRoleCheck.isScrumMasterOrDeveloperOfTeam(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenDefined() {
    when(definitionOfDoneRepository.findByScrumTeamId(SCRUM_TEAM_ID))
        .thenReturn(Optional.of(existing));
  }

  private void givenUpdatable() {
    givenActorIsScrumMasterOrDeveloper(true);
    givenDefined();
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(ID_1, ID_2, ID_3);
    when(definitionOfDoneRepository.saveAndFlush(any(DefinitionOfDone.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  /** 入力の検査を権限・DoD の有無の確認の前後どちらで行っても、拒否されることだけを確かめるための用意。 */
  private void givenLenientUpdatable() {
    lenient()
        .when(qualityVerificationRoleCheck.isScrumMasterOrDeveloperOfTeam(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(true);
    lenient()
        .when(definitionOfDoneRepository.findByScrumTeamId(SCRUM_TEAM_ID))
        .thenReturn(Optional.of(existing));
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(ID_1, ID_2, ID_3);
  }

  private DefinitionOfDone savedDefinition() {
    ArgumentCaptor<DefinitionOfDone> captor = ArgumentCaptor.forClass(DefinitionOfDone.class);
    verify(definitionOfDoneRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private DefinitionOfDoneUpdated publishedEvent() {
    ArgumentCaptor<DefinitionOfDoneUpdated> captor =
        ArgumentCaptor.forClass(DefinitionOfDoneUpdated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(definitionOfDoneRepository, never()).saveAndFlush(any());
    verify(definitionOfDoneRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  /** 定義済みの DoD が、定義したときの項目・更新日時のまま変わっていないことを確かめる。 */
  private void assertExistingUnchanged() {
    assertThat(existing.getCriteria())
        .extracting(DefinitionOfDoneCriterion::getContent)
        .containsExactlyElementsOf(DEFINED_CRITERIA);
    assertThat(existing.getUpdatedAt()).isEqualTo(DEFINED_AT);
  }

  // ---- 正常系（基本フロー4〜6、後置条件） ----

  @Test
  @DisplayName("SMまたは開発者が更新したとき、チームの既存のDoDを、完成基準の項目を入力の項目だけ（入力の順）にして保存し、保存した集約を返す（基本フロー4・6）")
  void shouldSaveExistingDefinitionWithNewCriteria() {
    givenUpdatable();

    DefinitionOfDone returned = service.execute(command());

    DefinitionOfDone saved = savedDefinition();
    assertThat(saved).isSameAs(existing);
    assertThat(returned).isSameAs(saved);
    assertThat(saved.getCriteria())
        .extracting(DefinitionOfDoneCriterion::getContent)
        .containsExactlyElementsOf(NEW_CRITERIA);
  }

  @Test
  @DisplayName("更新日時は、Clockの時刻をマイクロ秒に切り捨てた値になる（LocalDateTime.now(clock)、#1287）")
  void shouldUseClockTruncatedToMicros() {
    givenUpdatable();

    service.execute(command());

    assertThat(savedDefinition().getUpdatedAt()).isEqualTo(FIXED_TIME_TRUNCATED);
  }

  @Test
  @DisplayName("更新しても、ID・スクラムチームID・タイトル・定義者・定義日時は変わらない（操作者は定義者にならない、D4）")
  void shouldKeepDefinitionValues() {
    givenUpdatable();

    service.execute(command());

    DefinitionOfDone saved = savedDefinition();
    assertThat(saved.getId()).isEqualTo(DOD_ID);
    assertThat(saved.getScrumTeamId()).isEqualTo(SCRUM_TEAM_ID);
    assertThat(saved.getTitle()).isEqualTo(TITLE);
    assertThat(saved.getCreatedBy()).isEqualTo(DEFINED_BY);
    assertThat(saved.getCreatedAt()).isEqualTo(DEFINED_AT);
  }

  @Test
  @DisplayName("新しい項目のIDは、Snowflake IDの採番から得た互いに異なる値になる（DBの自動採番を使わない）")
  void shouldIssueSnowflakeIdsForNewCriteria() {
    givenUpdatable();

    service.execute(command());

    List<SnowflakeId> ids = new ArrayList<>();
    savedDefinition().getCriteria().forEach(criterion -> ids.add(criterion.getId()));
    assertThat(ids).doesNotHaveDuplicates().containsExactlyInAnyOrder(ID_1, ID_2, ID_3);
  }

  @Test
  @DisplayName("権限は対象のスクラムチームIDと操作者で、SMまたは開発者であるかによって判定する（ACT-03・ACT-04）")
  void shouldCheckRoleWithTeamAndActor() {
    givenUpdatable();

    service.execute(command());

    verify(qualityVerificationRoleCheck).isScrumMasterOrDeveloperOfTeam(SCRUM_TEAM_ID, ACTOR_ID);
  }

  @Test
  @DisplayName("更新したとき、保存の後にDefinitionOfDoneUpdated（EVT-QL-002）を1回だけ発行する（後置条件2）")
  void shouldPublishUpdatedAfterSave() {
    givenUpdatable();

    service.execute(command());

    InOrder order = inOrder(definitionOfDoneRepository, eventPublisher);
    order.verify(definitionOfDoneRepository).saveAndFlush(any(DefinitionOfDone.class));
    order.verify(eventPublisher).publishEvent(any(DefinitionOfDoneUpdated.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("DefinitionOfDoneUpdatedは、DoDのID・スクラムチームID・更新後の完成基準の項目（入力の順）・更新者（操作者）・切り捨て後の更新日時を持つ（EVT-QL-002、D9）")
  void shouldPublishUpdatedValues() {
    givenUpdatable();

    service.execute(command());

    DefinitionOfDoneUpdated event = publishedEvent();
    assertThat(event.definitionOfDoneId()).isEqualTo(DOD_ID);
    assertThat(event.scrumTeamId()).isEqualTo(SCRUM_TEAM_ID);
    assertThat(event.criteria()).containsExactlyElementsOf(NEW_CRITERIA);
    assertThat(event.updatedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.updatedAt()).isEqualTo(FIXED_TIME_TRUNCATED);
  }

  @Test
  @DisplayName("完成基準の項目が更新前と同じでも、更新として保存しイベントを発行する（変更履歴を残す、D8）")
  void shouldSaveAndPublishEvenWithSameCriteria() {
    givenUpdatable();

    service.execute(command(DEFINED_CRITERIA));

    assertThat(savedDefinition().getUpdatedAt()).isEqualTo(FIXED_TIME_TRUNCATED);
    assertThat(publishedEvent().criteria()).containsExactlyElementsOf(DEFINED_CRITERIA);
  }

  @Test
  @DisplayName("項目が最大文字数（CRITERION_MAX_LENGTH）ちょうどのとき、更新でき、イベントに全文が入る（UC 制約2、ADR-002）")
  void shouldAcceptMaxLengthCriterion() {
    givenUpdatable();
    String content = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH);

    service.execute(command(List.of(content)));

    assertThat(publishedEvent().criteria()).containsExactly(content);
  }

  // ---- 権限・前置条件（判定順 403 → 404 → 400、D2） ----

  @Test
  @DisplayName("操作者がチームのSMでも開発者でもないとき、権限エラーとなり、DoDを読まず、保存・イベント発行をしない（判定順: 403 → 404、DoDの有無を明かさない）")
  void shouldRejectWhenActorIsNotScrumMasterOrDeveloper() {
    givenActorIsScrumMasterOrDeveloper(false);
    lenient()
        .when(definitionOfDoneRepository.findByScrumTeamId(SCRUM_TEAM_ID))
        .thenReturn(Optional.of(existing));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(QualityVerificationPermissionDeniedException.class);
    verify(definitionOfDoneRepository, never()).findByScrumTeamId(any());
    assertNothingSavedOrPublished();
    assertExistingUnchanged();
  }

  @Test
  @DisplayName("SMまたは開発者だがチームにDoDが定義されていないとき、DefinitionOfDoneNotFoundException（404）となり、新しく作らず、イベントも発行しない（前置条件2）")
  void shouldRejectWhenNotDefined() {
    givenActorIsScrumMasterOrDeveloper(true);
    when(definitionOfDoneRepository.findByScrumTeamId(SCRUM_TEAM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(DefinitionOfDoneNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("DoDが定義されていないとき、完成基準の項目が0件でも404を優先する（判定順: 404 → 400）")
  void shouldReturnNotFoundBeforeInvalidInput() {
    givenActorIsScrumMasterOrDeveloper(true);
    when(definitionOfDoneRepository.findByScrumTeamId(SCRUM_TEAM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(List.of())))
        .isInstanceOf(DefinitionOfDoneNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 同時の更新（楽観ロック、D5） ----

  @Test
  @DisplayName("保存時に楽観ロックの競合が起きたとき、OptimisticLockingFailureExceptionのまま伝え（定義済みの409や別の例外に包まない）、イベントを発行しない")
  void shouldPropagateOptimisticLockFailureWithoutPublishing() {
    givenActorIsScrumMasterOrDeveloper(true);
    givenDefined();
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(ID_1, ID_2, ID_3);
    OptimisticLockingFailureException conflict =
        new OptimisticLockingFailureException("Row was updated or deleted by another transaction");
    when(definitionOfDoneRepository.saveAndFlush(any(DefinitionOfDone.class))).thenThrow(conflict);

    assertThatThrownBy(() -> service.execute(command())).isSameAs(conflict);
    verifyNoInteractions(eventPublisher);
  }

  // ---- 入力の必須・文字数（UC 制約1・2、代替フロー4a） ----

  @Test
  @DisplayName("完成基準の項目が0件のとき、IllegalArgumentExceptionとなり、保存もイベント発行もせず、DoDは更新前のまま（UC 制約1、代替フロー4a）")
  void shouldRejectEmptyCriteriaWithoutSaving() {
    givenLenientUpdatable();

    assertThatThrownBy(() -> service.execute(command(List.of())))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
    assertExistingUnchanged();
  }

  @Test
  @DisplayName("空文字・空白だけの項目を含むとき、IllegalArgumentExceptionとなり、保存もイベント発行もせず、DoDは更新前のまま（UC 制約1、代替フロー4a）")
  void shouldRejectBlankCriterionWithoutSaving() {
    givenLenientUpdatable();

    assertThatThrownBy(() -> service.execute(command(List.of("結合テスト合格", ""))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(command(List.of("結合テスト合格", "   "))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
    assertExistingUnchanged();
  }

  @Test
  @DisplayName("項目が最大文字数（CRITERION_MAX_LENGTH）を1文字超えるとき、IllegalArgumentExceptionとなり、保存もイベント発行もせず、DoDは更新前のまま（UC 制約2）")
  void shouldRejectTooLongCriterionWithoutSaving() {
    givenLenientUpdatable();
    String tooLong = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH + 1);

    assertThatThrownBy(() -> service.execute(command(List.of("結合テスト合格", tooLong))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
    assertExistingUnchanged();
  }
}
