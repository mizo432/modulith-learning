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
import org.springframework.dao.DataIntegrityViolationException;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneCriterion;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneDefined;
import undecided.agiloom.qualityVerification.spi.QualityVerificationRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Definition of Done 定義コマンドサービスの単体テスト（UC-QL-001 Definition of Doneを定義する）。
 *
 * <p>判定は権限（403、対象チームの SM または開発者、ACT-03・ACT-04）→ 未定義であること（409、チームごとに 1 つ）→ 入力の検証（400）の順
 * （docs/plans/issue-1033-plan.md D5）。保存の後に EVT-QL-001（{@link DefinitionOfDoneDefined}）を 1 回だけ発行し、拒否したときは保存も
 * 発行もしない。日時はナノ秒を含む固定 Clock から取り、マイクロ秒に切り捨てた値になることを確かめる（#1287）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Definition of Done定義コマンドサービスの単体テスト（UC-QL-001）")
class DefineDefinitionOfDoneCommandServiceTest {

  // スクラムチーム ID・操作者・DoD ID・項目 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId ID_1 = SnowflakeId.of(9101L);
  private static final SnowflakeId ID_2 = SnowflakeId.of(9102L);
  private static final SnowflakeId ID_3 = SnowflakeId.of(9103L);
  private static final SnowflakeId ID_4 = SnowflakeId.of(9104L);
  private static final String TITLE = "チームAの完成の定義";
  private static final List<String> CRITERIA =
      List.of("コードレビュー済み", "単体テスト合格", "ドキュメント更新済み");

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME_WITH_NANOS =
      LocalDateTime.of(2026, 12, 19, 10, 30, 15, 123_456_789);
  private static final LocalDateTime FIXED_TIME_TRUNCATED =
      LocalDateTime.of(2026, 12, 19, 10, 30, 15, 123_456_000);
  private static final Clock FIXED_CLOCK =
      Clock.fixed(FIXED_TIME_WITH_NANOS.atZone(ZONE).toInstant(), ZONE);

  @Mock private DefinitionOfDoneRepository definitionOfDoneRepository;
  @Mock private QualityVerificationRoleCheck qualityVerificationRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private DefineDefinitionOfDoneCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new DefineDefinitionOfDoneCommandService(
            definitionOfDoneRepository,
            qualityVerificationRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static DefineDefinitionOfDoneCommand command(List<String> criteria) {
    return new DefineDefinitionOfDoneCommand(SCRUM_TEAM_ID, TITLE, criteria, ACTOR_ID);
  }

  private static DefineDefinitionOfDoneCommand command() {
    return command(CRITERIA);
  }

  private void givenActorIsScrumMasterOrDeveloper(boolean allowed) {
    when(qualityVerificationRoleCheck.isScrumMasterOrDeveloperOfTeam(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenAlreadyDefined(boolean defined) {
    when(definitionOfDoneRepository.existsByScrumTeamId(SCRUM_TEAM_ID)).thenReturn(defined);
  }

  private void givenIdsIssued() {
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(ID_1, ID_2, ID_3, ID_4);
  }

  private void givenDefinable() {
    givenActorIsScrumMasterOrDeveloper(true);
    givenAlreadyDefined(false);
    givenIdsIssued();
    when(definitionOfDoneRepository.saveAndFlush(any(DefinitionOfDone.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private DefinitionOfDone savedDefinition() {
    ArgumentCaptor<DefinitionOfDone> captor = ArgumentCaptor.forClass(DefinitionOfDone.class);
    verify(definitionOfDoneRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private DefinitionOfDoneDefined publishedEvent() {
    ArgumentCaptor<DefinitionOfDoneDefined> captor =
        ArgumentCaptor.forClass(DefinitionOfDoneDefined.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(definitionOfDoneRepository, never()).saveAndFlush(any());
    verify(definitionOfDoneRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("SMまたは開発者が定義したとき、入力のタイトル・完成基準の項目（入力の順）・スクラムチームID・操作者を定義者として保存し、保存した集約を返す（基本フロー3〜5）")
  void shouldSaveDefinition() {
    givenDefinable();

    DefinitionOfDone returned = service.execute(command());

    DefinitionOfDone saved = savedDefinition();
    assertThat(returned).isSameAs(saved);
    assertThat(saved.getScrumTeamId()).isEqualTo(SCRUM_TEAM_ID);
    assertThat(saved.getTitle()).isEqualTo(TITLE);
    assertThat(saved.getCreatedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getCriteria())
        .extracting(DefinitionOfDoneCriterion::getContent)
        .containsExactlyElementsOf(CRITERIA);
  }

  @Test
  @DisplayName("作成日時・更新日時は、Clockの時刻をマイクロ秒に切り捨てた値になる（LocalDateTime.now(clock)、#1287）")
  void shouldUseClockTruncatedToMicros() {
    givenDefinable();

    service.execute(command());

    DefinitionOfDone saved = savedDefinition();
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME_TRUNCATED);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME_TRUNCATED);
  }

  @Test
  @DisplayName("DoDと各項目のIDは、Snowflake IDの採番から得た互いに異なる値になる（DBの自動採番を使わない）")
  void shouldIssueSnowflakeIds() {
    givenDefinable();

    service.execute(command());

    DefinitionOfDone saved = savedDefinition();
    List<SnowflakeId> ids = new ArrayList<>();
    ids.add(saved.getId());
    saved.getCriteria().forEach(criterion -> ids.add(criterion.getId()));
    assertThat(ids).doesNotHaveDuplicates().containsExactlyInAnyOrder(ID_1, ID_2, ID_3, ID_4);
  }

  @Test
  @DisplayName("権限は対象のスクラムチームIDと操作者で、SMまたは開発者であるかによって判定する（ACT-03・ACT-04）")
  void shouldCheckRoleWithTeamAndActor() {
    givenDefinable();

    service.execute(command());

    verify(qualityVerificationRoleCheck).isScrumMasterOrDeveloperOfTeam(SCRUM_TEAM_ID, ACTOR_ID);
  }

  @Test
  @DisplayName("定義したとき、保存の後にDefinitionOfDoneDefined（EVT-QL-001）を1回だけ発行する（後置条件2）")
  void shouldPublishDefinedAfterSave() {
    givenDefinable();

    service.execute(command());

    InOrder order = inOrder(definitionOfDoneRepository, eventPublisher);
    order.verify(definitionOfDoneRepository).saveAndFlush(any(DefinitionOfDone.class));
    order.verify(eventPublisher).publishEvent(any(DefinitionOfDoneDefined.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("DefinitionOfDoneDefinedは、保存したDoDのID・スクラムチームID・完成基準の項目（入力の順）・定義者・切り捨て後の定義日時を持つ（EVT-QL-001、D9）")
  void shouldPublishDefinedValues() {
    givenDefinable();

    DefinitionOfDone returned = service.execute(command());

    DefinitionOfDoneDefined event = publishedEvent();
    assertThat(event.definitionOfDoneId()).isEqualTo(returned.getId());
    assertThat(event.scrumTeamId()).isEqualTo(SCRUM_TEAM_ID);
    assertThat(event.criteria()).containsExactlyElementsOf(CRITERIA);
    assertThat(event.definedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.definedAt()).isEqualTo(FIXED_TIME_TRUNCATED);
  }

  @Test
  @DisplayName("操作者がチームのSMでも開発者でもないとき、定義済みであっても権限エラーとなり、定義済みの判定・保存・イベント発行をしない（判定順: 403 → 409、D5）")
  void shouldRejectWhenActorIsNotScrumMasterOrDeveloper() {
    givenActorIsScrumMasterOrDeveloper(false);
    lenient().when(definitionOfDoneRepository.existsByScrumTeamId(SCRUM_TEAM_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(QualityVerificationPermissionDeniedException.class);
    verify(definitionOfDoneRepository, never()).existsByScrumTeamId(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("チームにDoDが定義済みのとき、DefinitionOfDoneAlreadyDefinedException（409）となり保存もイベント発行もしない（D1、チームごとに1つ）")
  void shouldRejectWhenAlreadyDefined() {
    givenActorIsScrumMasterOrDeveloper(true);
    givenAlreadyDefined(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(DefinitionOfDoneAlreadyDefinedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同時の定義で保存時に一意制約に違反したとき、DefinitionOfDoneAlreadyDefinedException（409）に変換し、元の例外をcauseに持ち、DBのメッセージを含めず、イベントを発行しない（D6）")
  void shouldConvertUniqueViolationToConflict() {
    givenActorIsScrumMasterOrDeveloper(true);
    givenAlreadyDefined(false);
    givenIdsIssued();
    String dbMessage =
        "duplicate key value violates unique constraint uk_definitions_of_done_secret_detail";
    DataIntegrityViolationException violation = new DataIntegrityViolationException(dbMessage);
    when(definitionOfDoneRepository.saveAndFlush(any(DefinitionOfDone.class))).thenThrow(violation);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(DefinitionOfDoneAlreadyDefinedException.class)
        .hasCause(violation)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .doesNotContainIgnoringCase("duplicate key")
                    .doesNotContainIgnoringCase("uk_definitions_of_done_secret_detail"));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("完成基準の項目が0件のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（UC 制約1、代替フロー3a）")
  void shouldRejectEmptyCriteriaWithoutSaving() {
    givenLenientDefinable();

    assertThatThrownBy(() -> service.execute(command(List.of())))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("空白だけの項目を含むとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（UC 制約1、代替フロー3a）")
  void shouldRejectBlankCriterionWithoutSaving() {
    givenLenientDefinable();

    assertThatThrownBy(() -> service.execute(command(List.of("コードレビュー済み", "   "))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("項目が最大文字数（CRITERION_MAX_LENGTH）を超えるとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（UC 制約2）")
  void shouldRejectTooLongCriterionWithoutSaving() {
    givenLenientDefinable();
    String tooLong = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH + 1);

    assertThatThrownBy(() -> service.execute(command(List.of(tooLong))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  /** 入力の検査を権限・定義済みの確認の前後どちらで行っても、拒否されることだけを確かめるための用意。 */
  private void givenLenientDefinable() {
    lenient()
        .when(qualityVerificationRoleCheck.isScrumMasterOrDeveloperOfTeam(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(true);
    lenient().when(definitionOfDoneRepository.existsByScrumTeamId(SCRUM_TEAM_ID)).thenReturn(false);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(ID_1, ID_2, ID_3, ID_4);
  }
}
