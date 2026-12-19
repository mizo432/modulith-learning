package undecided.agiloom.priorityDecision.internal;

import com.github.mizo432.shared.logger.LogIdBasedLogger;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;

/**
 * 優先順位決定 API（対象は {@code assignableTypes} に挙げたコントローラー）の例外ハンドラ。エラー応答は RFC 9457（Problem Details）に統一する。
 *
 * <p>業務エラー（400・403・404・409）は、応答に変換するときにメッセージID付きの WARN で 1 回だけ記録する（各 UC の spec「業務エラーは
 * メッセージID付きで WARN」）。メッセージID と文言は i18n/log-messages.properties に登録し、ログには応答の detail と同じ文字列だけを
 * 渡す（例外オブジェクトや DB のメッセージは渡さない）。
 */
@RestControllerAdvice(
    assignableTypes = {
      EvaluationCriteriaCommandController.class,
      EvaluationCriteriaQueryController.class,
      PriorityScoreCommandController.class,
      KanoClassificationResultCommandController.class,
      RiskAssessmentCommandController.class,
      CostEstimateCommandController.class,
      PriorityCalculationCommandController.class
    })
class PriorityDecisionExceptionHandler {

  private static final LogIdBasedLogger log =
      LogIdBasedLogger.getLogger(PriorityDecisionExceptionHandler.class);

  /** 入力が不正（400）のメッセージID。 */
  private static final String INVALID_INPUT = "w.ag.pr.2001";

  /** 操作の権限がない（403）のメッセージID。 */
  private static final String PERMISSION_DENIED = "w.ag.pr.2002";

  /** 評価基準が定義済み（409）のメッセージID。 */
  private static final String ALREADY_DEFINED = "w.ag.pr.2003";

  /** 操作の対象がない（404）のメッセージID。 */
  private static final String NOT_FOUND = "w.ag.pr.2004";

  /** 評価基準の同時の更新と競合した（409）のメッセージID。 */
  private static final String CONCURRENT_UPDATE = "w.ag.pr.2005";

  /** 同じ要求項目の価値の同時の評価と競合した（409）のメッセージID。 */
  private static final String CONCURRENT_EVALUATION = "w.ag.pr.2006";

  /** 同じ要求項目の同時の Kano 分類と競合した（409）のメッセージID。 */
  private static final String CONCURRENT_KANO_CLASSIFICATION = "w.ag.pr.2007";

  /** 同じ要求項目の同時のリスク評価と競合した（409）のメッセージID。 */
  private static final String CONCURRENT_RISK_ASSESSMENT = "w.ag.pr.2008";

  /** 同じ要求項目の同時のコスト見積りと競合した（409）のメッセージID。 */
  private static final String CONCURRENT_COST_ESTIMATE = "w.ag.pr.2009";

  /** 優先順位を計算するチームに評価が未完了の要求項目がある（409）のメッセージID。 */
  private static final String UNEVALUATED_BACKLOG_ITEMS = "w.ag.pr.2010";

  /** 優先順位の計算結果の保存が同時の更新と競合した（409）のメッセージID。 */
  private static final String CONCURRENT_PRIORITY_CALCULATION = "w.ag.pr.2011";

  /** 評価が未完了の要求項目の一覧を返す、RFC 9457 の拡張プロパティの名前。 */
  private static final String UNEVALUATED_ITEMS_PROPERTY = "unevaluatedItems";

  /** リクエストの検証エラー（必須項目の未入力・空白、最大文字数の超過、重みの範囲・桁数など）は 400 とし、detail に項目名を含める。 */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
    String detail =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
    return problem(INVALID_INPUT, HttpStatus.BAD_REQUEST, "Bad Request", detail);
  }

  /** 本文を読めない入力（JSON の構文誤り、コード値でないカテゴリ、数値として読めない重み）は 400 とする。パーサーのメッセージは応答に含めない。 */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ProblemDetail> handleNotReadable(HttpMessageNotReadableException ex) {
    return problem(
        INVALID_INPUT, HttpStatus.BAD_REQUEST, "Bad Request", "Malformed request body");
  }

  /** 数値でない ID（NumberFormatException を含む）と、ドメインの入力規則に反する入力（必須カテゴリの不足、重みの合計、重複など）は 400 とする。 */
  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
    return problem(INVALID_INPUT, HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
  }

  /**
   * 操作の対象がない場合は 404 とし、サービスのメッセージを detail に返す。どの対象がないときに使うかと文言は
   * {@link NotFoundExceptions} の各メソッドに書く。
   */
  @ExceptionHandler(EntityNotFoundException.class)
  ResponseEntity<ProblemDetail> handleEntityNotFound(EntityNotFoundException ex) {
    return problem(NOT_FOUND, HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
  }

  /** 操作に必要な役割を持たない従業員による操作は 403 とする。操作ごとに求める役割は PriorityDecisionPermissions とそれを呼ぶサービスに書く。 */
  @ExceptionHandler(PriorityDecisionPermissionDeniedException.class)
  ResponseEntity<ProblemDetail> handlePermissionDenied(
      PriorityDecisionPermissionDeniedException ex) {
    return problem(PERMISSION_DENIED, HttpStatus.FORBIDDEN, "Forbidden", ex.getMessage());
  }

  /** 前置条件に反する登録（プロダクトに評価基準が定義済み。同時の定義による一意制約違反をサービスが変換したものを含む）は 409 とし、サービスのメッセージを detail に返す。 */
  @ExceptionHandler(IllegalStateException.class)
  ResponseEntity<ProblemDetail> handleIllegalState(IllegalStateException ex) {
    return problem(ALREADY_DEFINED, HttpStatus.CONFLICT, "Conflict", ex.getMessage());
  }

  /** サービスで変換されずに一意制約違反が伝わった場合も、定義済みとして 409 とする。DB のメッセージは応答に含めない。 */
  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ProblemDetail> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
    return problem(
        ALREADY_DEFINED,
        HttpStatus.CONFLICT,
        "Conflict",
        "Evaluation criteria already defined for the product");
  }

  /**
   * 同時の更新による version の競合（楽観ロックの失敗）は 409 とする。定義済み（2003）とは別のメッセージIDで記録し、ORM のメッセージは
   * 応答とログに含めない。
   */
  @ExceptionHandler(OptimisticLockingFailureException.class)
  ResponseEntity<ProblemDetail> handleOptimisticLockingFailure(
      OptimisticLockingFailureException ex) {
    return problem(
        CONCURRENT_UPDATE,
        HttpStatus.CONFLICT,
        "Conflict",
        "Evaluation criteria was updated by another request");
  }

  /**
   * 同じ要求項目の価値の同時の評価と競合した場合（version の競合、初めての評価の一意制約違反をサービスが変換したもの）は 409 とする。
   * 評価基準の 409（2003・2005）とは別のメッセージIDで記録し、DB・ORM のメッセージは応答とログに含めない
   * （docs/plans/issue-1019-plan.md D7）。
   */
  @ExceptionHandler(PriorityScoreConflictException.class)
  ResponseEntity<ProblemDetail> handlePriorityScoreConflict(PriorityScoreConflictException ex) {
    return problem(
        CONCURRENT_EVALUATION,
        HttpStatus.CONFLICT,
        "Conflict",
        "Value score of the backlog item was evaluated by another request");
  }

  /**
   * 同じ要求項目の同時の Kano 分類と競合した場合（version の競合、初めての分類の一意制約違反をサービスが変換したもの）は 409 とする。
   * 評価基準（2003・2005）・価値の評価（2006）の 409 とは別のメッセージIDで記録し、DB・ORM のメッセージは応答とログに含めない
   * （docs/plans/issue-1020-plan.md D7）。
   */
  @ExceptionHandler(KanoClassificationConflictException.class)
  ResponseEntity<ProblemDetail> handleKanoClassificationConflict(
      KanoClassificationConflictException ex) {
    return problem(
        CONCURRENT_KANO_CLASSIFICATION,
        HttpStatus.CONFLICT,
        "Conflict",
        "Kano category of the backlog item was classified by another request");
  }

  /**
   * 同じ要求項目の同時のリスク評価と競合した場合（version の競合、初めての評価の一意制約違反をサービスが変換したもの）は 409 とする。
   * 評価基準（2003・2005）・価値の評価（2006）・Kano 分類（2007）の 409 とは別のメッセージIDで記録し、DB・ORM のメッセージは応答と
   * ログに含めない（docs/plans/issue-1021-plan.md）。
   */
  @ExceptionHandler(RiskAssessmentConflictException.class)
  ResponseEntity<ProblemDetail> handleRiskAssessmentConflict(RiskAssessmentConflictException ex) {
    return problem(
        CONCURRENT_RISK_ASSESSMENT,
        HttpStatus.CONFLICT,
        "Conflict",
        "Risk of the backlog item was evaluated by another request");
  }

  /**
   * 同じ要求項目の同時のコスト見積りと競合した場合（version の競合、初めての見積もりの一意制約違反をサービスが変換したもの）は 409 と
   * する。評価基準（2003・2005）・価値の評価（2006）・Kano 分類（2007）・リスク評価（2008）の 409 とは別のメッセージIDで記録し、
   * DB・ORM のメッセージは応答とログに含めない（docs/plans/issue-1022-plan.md）。
   */
  @ExceptionHandler(CostEstimateConflictException.class)
  ResponseEntity<ProblemDetail> handleCostEstimateConflict(CostEstimateConflictException ex) {
    return problem(
        CONCURRENT_COST_ESTIMATE,
        HttpStatus.CONFLICT,
        "Conflict",
        "Cost of the backlog item was estimated by another request");
  }

  /**
   * 優先順位を計算するチームに評価が未完了の要求項目がある場合は 409 とし、拡張プロパティ {@code unevaluatedItems} に未評価の要求項目の
   * ID（文字列）と欠けているカテゴリ（コード値）を返す（UC-PR-008 代替フロー3a、docs/plans/issue-1023-plan.md D8）。評価基準の 409
   * （2003・2005）や各評価の競合（2006〜2009）とは別のメッセージIDで記録する。
   */
  @ExceptionHandler(UnevaluatedBacklogItemsException.class)
  ResponseEntity<ProblemDetail> handleUnevaluatedBacklogItems(UnevaluatedBacklogItemsException ex) {
    List<UnevaluatedItemResponse> items =
        ex.getUnevaluatedItems().stream().map(UnevaluatedItemResponse::from).toList();
    ProblemDetail problem =
        loggedProblem(
            UNEVALUATED_BACKLOG_ITEMS,
            HttpStatus.CONFLICT,
            "Conflict",
            "Evaluation is not completed for backlog items: "
                + items.stream()
                    .map(UnevaluatedItemResponse::backlogItemId)
                    .collect(Collectors.joining(", ")));
    problem.setProperty(UNEVALUATED_ITEMS_PROPERTY, items);
    return response(HttpStatus.CONFLICT, problem);
  }

  /**
   * 優先順位の計算結果の保存が同時の更新と競合した場合（version の競合をサービスが変換したもの）は 409 とする。評価基準（2003・
   * 2005）・各評価（2006〜2009）・評価の未完了（2010）の 409 とは別のメッセージIDで記録し、ORM のメッセージは応答とログに含めない
   * （docs/plans/issue-1023-plan.md D9）。
   */
  @ExceptionHandler(PriorityCalculationConflictException.class)
  ResponseEntity<ProblemDetail> handlePriorityCalculationConflict(
      PriorityCalculationConflictException ex) {
    return problem(
        CONCURRENT_PRIORITY_CALCULATION,
        HttpStatus.CONFLICT,
        "Conflict",
        "Priority scores were updated by another request");
  }

  /** 業務エラーをメッセージID付きの WARN で記録し、RFC 9457 の応答にする。ログと応答の detail には同じ文字列を使う。 */
  private static ResponseEntity<ProblemDetail> problem(
      String messageId, HttpStatus status, String title, @Nullable String detail) {
    return response(status, loggedProblem(messageId, status, title, detail));
  }

  /** 業務エラーをメッセージID付きの WARN で記録し、同じ detail の RFC 9457 の本文を作る。 */
  private static ProblemDetail loggedProblem(
      String messageId, HttpStatus status, String title, @Nullable String detail) {
    log.warn(messageId, detail);
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setTitle(title);
    return problem;
  }

  private static ResponseEntity<ProblemDetail> response(HttpStatus status, ProblemDetail problem) {
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(problem);
  }

  /**
   * 応答の {@code unevaluatedItems} の要素。ID は JavaScript の Number 精度対策のため文字列で返す。
   *
   * @param backlogItemId 評価が未完了の要求項目（バックログアイテム）の ID
   * @param missingCategories まだ評価されていないカテゴリ（コード値、定義順）
   */
  record UnevaluatedItemResponse(String backlogItemId, List<EvaluationCategory> missingCategories) {

    static UnevaluatedItemResponse from(UnevaluatedBacklogItem item) {
      return new UnevaluatedItemResponse(
          ResponseIds.of(item.backlogItemId()), item.missingCategories());
    }
  }
}
