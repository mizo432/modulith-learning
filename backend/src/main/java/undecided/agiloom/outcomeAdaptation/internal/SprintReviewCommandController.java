package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateType;
import undecided.agiloom.outcomeAdaptation.spi.DemoOutcome;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgendaType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackCategory;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review のコマンド系API（UC-SR-001 Sprint Reviewを開始する、UC-SR-002 Sprint Reviewを準備する、UC-SR-003
 * Review参加者を登録する、UC-SR-004 Review議題を設定する、UC-SR-006 インクリメントをデモする、UC-SR-007
 * ステークホルダーフィードバックを記録する、UC-SR-008 フィードバックを分類する、UC-SR-009
 * フィードバックの対応方針を決定する、UC-SR-010 フィードバックからバックログ候補を作成する、UC-SR-011
 * 既存Storyを更新する、UC-SR-012 Reviewの決定事項を記録する、UC-SR-013 Sprint Reviewを終了する）。
 */
@RestController
class SprintReviewCommandController {

  private final StartSprintReviewCommandService startSprintReviewCommandService;
  private final PrepareSprintReviewCommandService prepareSprintReviewCommandService;
  private final RegisterReviewParticipantsCommandService registerReviewParticipantsCommandService;
  private final SetReviewAgendaCommandService setReviewAgendaCommandService;
  private final RecordReviewFeedbackCommandService recordReviewFeedbackCommandService;
  private final ClassifyReviewFeedbackCommandService classifyReviewFeedbackCommandService;
  private final DecideReviewFeedbackDispositionCommandService
      decideReviewFeedbackDispositionCommandService;
  private final UpdateExistingStoriesCommandService updateExistingStoriesCommandService;
  private final CreateBacklogCandidateCommandService createBacklogCandidateCommandService;
  private final RecordReviewDecisionCommandService recordReviewDecisionCommandService;
  private final DemonstrateIncrementCommandService demonstrateIncrementCommandService;
  private final EndSprintReviewCommandService endSprintReviewCommandService;
  private final SprintReviewQueryService sprintReviewQueryService;

  SprintReviewCommandController(
      StartSprintReviewCommandService startSprintReviewCommandService,
      PrepareSprintReviewCommandService prepareSprintReviewCommandService,
      RegisterReviewParticipantsCommandService registerReviewParticipantsCommandService,
      SetReviewAgendaCommandService setReviewAgendaCommandService,
      RecordReviewFeedbackCommandService recordReviewFeedbackCommandService,
      ClassifyReviewFeedbackCommandService classifyReviewFeedbackCommandService,
      DecideReviewFeedbackDispositionCommandService decideReviewFeedbackDispositionCommandService,
      UpdateExistingStoriesCommandService updateExistingStoriesCommandService,
      CreateBacklogCandidateCommandService createBacklogCandidateCommandService,
      RecordReviewDecisionCommandService recordReviewDecisionCommandService,
      DemonstrateIncrementCommandService demonstrateIncrementCommandService,
      EndSprintReviewCommandService endSprintReviewCommandService,
      SprintReviewQueryService sprintReviewQueryService) {
    this.startSprintReviewCommandService = startSprintReviewCommandService;
    this.prepareSprintReviewCommandService = prepareSprintReviewCommandService;
    this.registerReviewParticipantsCommandService = registerReviewParticipantsCommandService;
    this.setReviewAgendaCommandService = setReviewAgendaCommandService;
    this.recordReviewFeedbackCommandService = recordReviewFeedbackCommandService;
    this.classifyReviewFeedbackCommandService = classifyReviewFeedbackCommandService;
    this.decideReviewFeedbackDispositionCommandService =
        decideReviewFeedbackDispositionCommandService;
    this.updateExistingStoriesCommandService = updateExistingStoriesCommandService;
    this.createBacklogCandidateCommandService = createBacklogCandidateCommandService;
    this.recordReviewDecisionCommandService = recordReviewDecisionCommandService;
    this.demonstrateIncrementCommandService = demonstrateIncrementCommandService;
    this.endSprintReviewCommandService = endSprintReviewCommandService;
    this.sprintReviewQueryService = sprintReviewQueryService;
  }

  /** 対象 Sprint の Sprint Review を開始する。 */
  @PostMapping("/api/v1/sprints/{sprintId}/sprint-review")
  public ResponseEntity<SprintReviewResponse> startSprintReview(
      @PathVariable String sprintId, @Valid @RequestBody StartSprintReviewRequest request) {
    StartSprintReviewCommand command =
        new StartSprintReviewCommand(
            RequestIds.of(sprintId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = startSprintReviewCommandService.execute(command);
    return responseOf(id);
  }

  /** 対象 Sprint の Sprint Review を準備する（成果・デモ対象・未完了の理由を記録して準備完了にする）。 */
  @PostMapping("/api/v1/sprints/{sprintId}/sprint-review/preparation")
  public ResponseEntity<SprintReviewResponse> prepareSprintReview(
      @PathVariable String sprintId, @Valid @RequestBody PrepareSprintReviewRequest request) {
    PrepareSprintReviewCommand command =
        new PrepareSprintReviewCommand(
            RequestIds.of(sprintId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())),
            request.getSummary(),
            Objects.requireNonNull(request.getDemoTargets()).stream()
                .map(
                    demo ->
                        new PrepareSprintReviewCommand.DemoTarget(
                            Objects.requireNonNull(demo.getIncrementName()),
                            demo.getDescription(),
                            RequestIds.of(Objects.requireNonNull(demo.getSprintBacklogItemId()))))
                .toList(),
            Objects.requireNonNull(request.getIncompleteItems()).stream()
                .map(
                    item ->
                        new PrepareSprintReviewCommand.IncompleteItem(
                            RequestIds.of(Objects.requireNonNull(item.getSprintBacklogItemId())),
                            Objects.requireNonNull(item.getReason())))
                .toList(),
            // 省略はデモ対象なしを確認していないものとして扱う（代替フロー5a）
            Boolean.TRUE.equals(request.getProceedWithoutDemo()));

    SnowflakeId id = prepareSprintReviewCommandService.execute(command);
    return responseOf(id);
  }

  /**
   * 対象 Sprint の Sprint Review に Review議題を設定する。送った一覧で議題全体を設定し直し、並び順がそのまま議題の順序になる。
   *
   * <p>区分はコード値で受け取り、定義にない値（表示ラベルを含む）は 400 とする（ADR-003）。
   */
  @PutMapping("/api/v1/sprints/{sprintId}/sprint-review/agenda")
  public ResponseEntity<SprintReviewResponse> setReviewAgenda(
      @PathVariable String sprintId, @Valid @RequestBody SetReviewAgendaRequest request) {
    SetReviewAgendaCommand command =
        new SetReviewAgendaCommand(
            RequestIds.of(sprintId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())),
            Objects.requireNonNull(request.getAgendaItems()).stream()
                .map(
                    item ->
                        new SetReviewAgendaCommand.AgendaItem(
                            ReviewAgendaType.valueOf(Objects.requireNonNull(item.getAgendaType())),
                            Objects.requireNonNull(item.getTitle()),
                            item.getDescription()))
                .toList());

    SnowflakeId id = setReviewAgendaCommandService.execute(command);
    return responseOf(id);
  }

  /**
   * 対象 Sprint の Sprint Review に Review 参加者を登録する（登録済みの参加者に追加する）。
   *
   * <p>役割はコード値で受け取り、定義にない値（表示ラベルを含む）は 400 とする（ADR-003）。
   */
  @PostMapping("/api/v1/sprints/{sprintId}/sprint-review/participants")
  public ResponseEntity<SprintReviewResponse> registerReviewParticipants(
      @PathVariable String sprintId, @Valid @RequestBody RegisterReviewParticipantsRequest request) {
    RegisterReviewParticipantsCommand command =
        new RegisterReviewParticipantsCommand(
            RequestIds.of(sprintId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())),
            Objects.requireNonNull(request.getParticipants()).stream()
                .map(
                    participant -> {
                      String employeeId = participant.getEmployeeId();
                      return new RegisterReviewParticipantsCommand.Participant(
                          employeeId == null ? null : RequestIds.of(employeeId),
                          Objects.requireNonNull(participant.getName()),
                          ReviewParticipantRole.valueOf(
                              Objects.requireNonNull(participant.getRole())));
                    })
                .toList());

    SnowflakeId id = registerReviewParticipantsCommandService.execute(command);
    return responseOf(id);
  }

  /**
   * 開催中の Sprint Review にステークホルダーのフィードバックを記録する。関連・添付資料は並び順のまま保存する。
   *
   * <p>関連の種別はコード値で受け取り、定義にない値（表示ラベルを含む）は 400 とする（ADR-003）。関連・添付資料・補足の省略は、
   * それぞれなしとして扱う（代替フロー4a・5a）。
   */
  @PostMapping("/api/v1/sprints/{sprintId}/sprint-review/feedbacks")
  public ResponseEntity<ReviewFeedbackResponse> recordReviewFeedback(
      @PathVariable String sprintId, @Valid @RequestBody RecordReviewFeedbackRequest request) {
    List<RecordReviewFeedbackRequest.RelatedItem> relatedItems = request.getRelatedItems();
    List<String> attachments = request.getAttachments();
    RecordReviewFeedbackCommand command =
        new RecordReviewFeedbackCommand(
            RequestIds.of(sprintId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())),
            Objects.requireNonNull(request.getContent()),
            Objects.requireNonNull(request.getSpeaker()),
            request.getSupplement(),
            relatedItems == null
                ? List.of()
                : relatedItems.stream()
                    .map(
                        item ->
                            new ReviewFeedbackRelatedItem(
                                ReviewFeedbackRelatedItemType.valueOf(
                                    Objects.requireNonNull(item.getType())),
                                RequestIds.of(Objects.requireNonNull(item.getItemId()))))
                    .toList(),
            attachments == null ? List.of() : attachments);

    SnowflakeId id = recordReviewFeedbackCommandService.execute(command);
    ReviewFeedback feedback = sprintReviewQueryService.findFeedbackById(id).orElseThrow();
    return ResponseEntity.ok(ReviewFeedbackResponse.from(feedback));
  }

  /**
   * 対象 Sprint の Sprint Review のフィードバックを分類する。複数指定すると、同じ分類を一括で適用する（代替フロー2a）。
   * 分類したフィードバックを指定した順で返す。
   *
   * <p>分類はコード値で受け取り、定義にない値（表示ラベルを含む）は 400 とする（制約1、ADR-003）。
   */
  @PutMapping("/api/v1/sprints/{sprintId}/sprint-review/feedbacks/classification")
  public ResponseEntity<List<ReviewFeedbackResponse>> classifyReviewFeedback(
      @PathVariable String sprintId, @Valid @RequestBody ClassifyReviewFeedbackRequest request) {
    ClassifyReviewFeedbackCommand command =
        new ClassifyReviewFeedbackCommand(
            RequestIds.of(sprintId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())),
            Objects.requireNonNull(request.getFeedbackIds()).stream().map(RequestIds::of).toList(),
            ReviewFeedbackCategory.valueOf(Objects.requireNonNull(request.getCategory())));

    List<SnowflakeId> ids = classifyReviewFeedbackCommandService.execute(command);
    return ResponseEntity.ok(
        sprintReviewQueryService.findFeedbacksByIds(ids).stream()
            .map(ReviewFeedbackResponse::from)
            .toList());
  }

  /**
   * 対象 Sprint の Sprint Review のフィードバック 1 件に対応方針を決定する。決定済みなら決め直す。決定した対応方針を返す
   * （基本フロー6〜10）。
   *
   * <p>対応方針はコード値で受け取り、定義にない値（表示ラベルを含む）は 400 とする（INF-SR-13、ADR-003）。
   */
  @PutMapping("/api/v1/sprints/{sprintId}/sprint-review/feedbacks/{feedbackId}/disposition")
  public ResponseEntity<ReviewFeedbackDispositionResponse> decideReviewFeedbackDisposition(
      @PathVariable String sprintId,
      @PathVariable String feedbackId,
      @Valid @RequestBody DecideReviewFeedbackDispositionRequest request) {
    DecideReviewFeedbackDispositionCommand command =
        new DecideReviewFeedbackDispositionCommand(
            RequestIds.of(sprintId),
            RequestIds.of(feedbackId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())),
            ReviewFeedbackDispositionType.valueOf(Objects.requireNonNull(request.getDisposition())),
            Objects.requireNonNull(request.getReason()),
            request.getConfirmationTarget(),
            request.getConfirmationItems());

    SnowflakeId id = decideReviewFeedbackDispositionCommandService.execute(command);
    ReviewFeedbackDisposition disposition =
        sprintReviewQueryService.findDispositionById(id).orElseThrow();
    return ResponseEntity.ok(ReviewFeedbackDispositionResponse.from(disposition));
  }

  /**
   * 対象 Sprint の Sprint Review のフィードバック 1 件に基づいて、既存の Epic・Feature・Story への変更を記録する。複数指定すると
   * 一括で記録し（代替フロー3a）、記録した変更を指定した順で返す（基本フロー6〜9）。
   *
   * <p>対象の種別はコード値で受け取り、定義にない値（表示ラベルを含む）は 400 とする（ADR-003）。
   */
  @PostMapping("/api/v1/sprints/{sprintId}/sprint-review/feedbacks/{feedbackId}/story-changes")
  public ResponseEntity<List<ExistingStoryChangeResponse>> updateExistingStories(
      @PathVariable String sprintId,
      @PathVariable String feedbackId,
      @Valid @RequestBody UpdateExistingStoriesRequest request) {
    UpdateExistingStoriesCommand command =
        new UpdateExistingStoriesCommand(
            RequestIds.of(sprintId),
            RequestIds.of(feedbackId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())),
            Objects.requireNonNull(request.getChanges()).stream()
                .map(
                    change ->
                        new UpdateExistingStoriesCommand.Change(
                            new ReviewFeedbackRelatedItem(
                                ReviewFeedbackRelatedItemType.valueOf(
                                    Objects.requireNonNull(change.getItemType())),
                                RequestIds.of(Objects.requireNonNull(change.getItemId()))),
                            Objects.requireNonNull(change.getChangeContent())))
                .toList());

    List<SnowflakeId> ids = updateExistingStoriesCommandService.execute(command);
    return ResponseEntity.ok(
        sprintReviewQueryService.findStoryChangesByIds(ids).stream()
            .map(ExistingStoryChangeResponse::from)
            .toList());
  }

  /**
   * 対象 Sprint の Sprint Review の、対応方針が ADD_BACKLOG のフィードバックから、Story・Feature・Epic のバックログ候補を作成する。
   * 作成した候補を返す（基本フロー3〜10）。
   *
   * <p>種類はコード値で受け取り、定義にない値（表示ラベルを含む）は 400 とする（INF-SR-07 #3、ADR-003）。
   */
  @PostMapping("/api/v1/sprints/{sprintId}/sprint-review/feedbacks/{feedbackId}/backlog-candidates")
  public ResponseEntity<BacklogCandidateResponse> createBacklogCandidate(
      @PathVariable String sprintId,
      @PathVariable String feedbackId,
      @Valid @RequestBody CreateBacklogCandidateRequest request) {
    CreateBacklogCandidateCommand command =
        new CreateBacklogCandidateCommand(
            RequestIds.of(sprintId),
            RequestIds.of(feedbackId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())),
            BacklogCandidateType.valueOf(Objects.requireNonNull(request.getType())),
            Objects.requireNonNull(request.getTitle()),
            request.getDescription(),
            Objects.requireNonNull(request.getPriority()));

    SnowflakeId id = createBacklogCandidateCommandService.execute(command);
    BacklogCandidate candidate =
        sprintReviewQueryService.findBacklogCandidateById(id).orElseThrow();
    return ResponseEntity.ok(BacklogCandidateResponse.from(candidate));
  }

  /**
   * 開催中の Sprint Review に、決定事項・決定理由・議論内容と継続確認事項を記録する。記録した決定事項を返す（基本フロー2〜7）。
   * 複数の決定事項は、このAPIを繰り返し呼んで順に追加する（代替フロー2a）。
   *
   * <p>議論内容・継続確認事項の省略は、それぞれなしとして扱う（代替フロー4a）。継続確認事項の担当者・期限は任意（基本フロー5）。
   */
  @PostMapping("/api/v1/sprints/{sprintId}/sprint-review/decisions")
  public ResponseEntity<ReviewDecisionResponse> recordReviewDecision(
      @PathVariable String sprintId, @Valid @RequestBody RecordReviewDecisionRequest request) {
    List<RecordReviewDecisionRequest.Action> actions = request.getActions();
    RecordReviewDecisionCommand command =
        new RecordReviewDecisionCommand(
            RequestIds.of(sprintId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())),
            Objects.requireNonNull(request.getDecision()),
            Objects.requireNonNull(request.getReason()),
            request.getDiscussion(),
            actions == null
                ? List.of()
                : actions.stream()
                    .map(
                        action ->
                            new RecordReviewDecisionCommand.Action(
                                Objects.requireNonNull(action.getContent()),
                                action.getAssignee(),
                                action.getDueDate()))
                    .toList());

    SnowflakeId id = recordReviewDecisionCommandService.execute(command);
    ReviewDecision decision = sprintReviewQueryService.findDecisionById(id).orElseThrow();
    return ResponseEntity.ok(ReviewDecisionResponse.from(decision));
  }

  /**
   * 開催中の Sprint Review で、準備したデモ対象のインクリメントのデモを記録する（説明・成否・実施結果・失敗の理由）。
   *
   * <p>成否はコード値で受け取り、定義にない値（表示ラベルを含む）は 400 とする（ADR-003）。
   */
  @PostMapping("/api/v1/sprints/{sprintId}/sprint-review/demo-targets/{demoTargetId}/demonstration")
  public ResponseEntity<SprintReviewResponse> demonstrateIncrement(
      @PathVariable String sprintId,
      @PathVariable String demoTargetId,
      @Valid @RequestBody DemonstrateIncrementRequest request) {
    DemonstrateIncrementCommand command =
        new DemonstrateIncrementCommand(
            RequestIds.of(sprintId),
            RequestIds.of(demoTargetId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())),
            request.getDescription(),
            DemoOutcome.valueOf(Objects.requireNonNull(request.getOutcome())),
            request.getResult(),
            request.getFailureReason());

    SnowflakeId id = demonstrateIncrementCommandService.execute(command);
    return responseOf(id);
  }

  /**
   * 開催中の Sprint Review を終了し、完了にする。終了の可否は状態だけで決め、未分類・未評価のフィードバックがあっても終了できる
   * （UC-SR-013 代替フロー2a）。
   */
  @PostMapping("/api/v1/sprints/{sprintId}/sprint-review/completion")
  public ResponseEntity<SprintReviewResponse> endSprintReview(
      @PathVariable String sprintId, @Valid @RequestBody EndSprintReviewRequest request) {
    EndSprintReviewCommand command =
        new EndSprintReviewCommand(
            RequestIds.of(sprintId),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = endSprintReviewCommandService.execute(command);
    return responseOf(id);
  }

  private ResponseEntity<SprintReviewResponse> responseOf(SnowflakeId id) {
    SprintReview review = sprintReviewQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(SprintReviewResponse.from(review));
  }
}
