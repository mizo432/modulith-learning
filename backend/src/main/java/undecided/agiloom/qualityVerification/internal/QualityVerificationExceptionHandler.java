package undecided.agiloom.qualityVerification.internal;

import com.github.mizo432.shared.logger.LogIdBasedLogger;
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

/**
 * 品質検証 API（対象は {@code assignableTypes} に挙げたコントローラー）の例外ハンドラ。エラー応答は RFC 9457（Problem Details）に統一する。
 *
 * <p>業務エラー（400・403・404・409）は、応答に変換するときにメッセージID付きの WARN で 1 回だけ記録する（spec1033-task.md・
 * spec1034-task.md「業務エラーは WARN を境界で記録し、エラー応答にメッセージIDを含める」）。メッセージID と文言は i18n/log-messages.properties に登録し、応答には
 * {@code messageId} プロパティで含める（docs/plans/issue-1033-plan.md D10）。ログには応答の detail と同じ文字列だけを渡す（例外オブジェクト
 * や DB のメッセージは渡さない）。
 */
@RestControllerAdvice(assignableTypes = {DefinitionOfDoneCommandController.class})
class QualityVerificationExceptionHandler {

  private static final LogIdBasedLogger log =
      LogIdBasedLogger.getLogger(QualityVerificationExceptionHandler.class);

  /** 入力が不正（400）のメッセージID。 */
  private static final String INVALID_INPUT = "w.ag.ql.2001";

  /** 操作の権限がない（403）のメッセージID。 */
  private static final String PERMISSION_DENIED = "w.ag.ql.2002";

  /** Definition of Done が定義済み（409）のメッセージID。 */
  private static final String ALREADY_DEFINED = "w.ag.ql.2003";

  /** 操作の対象がない（404）のメッセージID。 */
  private static final String NOT_FOUND = "w.ag.ql.2004";

  /** 同時の更新と競合した（409）のメッセージID。 */
  private static final String CONCURRENT_UPDATE = "w.ag.ql.2005";

  /** リクエストの検証エラー（必須項目の未入力・空白、最大文字数の超過）は 400 とし、detail に項目名を含める。 */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
    String detail =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
    return problem(INVALID_INPUT, HttpStatus.BAD_REQUEST, "Bad Request", detail);
  }

  /** 本文を読めない入力（JSON の構文誤りなど）は 400 とする。パーサーのメッセージは応答に含めない。 */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ProblemDetail> handleNotReadable(HttpMessageNotReadableException ex) {
    return problem(
        INVALID_INPUT, HttpStatus.BAD_REQUEST, "Bad Request", "Malformed request body");
  }

  /** 数値でない ID（NumberFormatException を含む）と、ドメインの入力規則に反する入力は 400 とする。 */
  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
    return problem(INVALID_INPUT, HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
  }

  /** 操作に必要な役割を持たない従業員による操作は 403 とする。 */
  @ExceptionHandler(QualityVerificationPermissionDeniedException.class)
  ResponseEntity<ProblemDetail> handlePermissionDenied(
      QualityVerificationPermissionDeniedException ex) {
    return problem(PERMISSION_DENIED, HttpStatus.FORBIDDEN, "Forbidden", ex.getMessage());
  }

  /**
   * 前置条件に反する登録（チームに DoD が定義済み。同時の定義による一意制約違反をサービスが変換したものを含む）は 409 とする。業務競合は専用の
   * 例外だけで表し、それ以外の {@link IllegalStateException}（採番処理などのシステムエラー）はここで扱わず、GlobalExceptionHandler の
   * 500・ERROR に任せる。
   */
  @ExceptionHandler(DefinitionOfDoneAlreadyDefinedException.class)
  ResponseEntity<ProblemDetail> handleAlreadyDefined(DefinitionOfDoneAlreadyDefinedException ex) {
    return problem(ALREADY_DEFINED, HttpStatus.CONFLICT, "Conflict", ex.getMessage());
  }

  /** サービスで変換されずに一意制約違反が伝わった場合も、定義済みとして 409 とする。DB のメッセージは応答に含めない。 */
  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ProblemDetail> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
    return problem(
        ALREADY_DEFINED,
        HttpStatus.CONFLICT,
        "Conflict",
        "Definition of done already defined for the scrum team");
  }

  /** 更新の対象の DoD がない場合（UC-QL-002 前置条件2）は 404 とし、サービスのメッセージを detail に返す（D6）。 */
  @ExceptionHandler(DefinitionOfDoneNotFoundException.class)
  ResponseEntity<ProblemDetail> handleNotFound(DefinitionOfDoneNotFoundException ex) {
    return problem(NOT_FOUND, HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
  }

  /**
   * 同時の更新による version の競合（楽観ロックの失敗）は 409 とする（D5）。定義済み（2003）とは別のメッセージIDで記録し、ORM のメッセージは
   * 応答とログに含めない。
   */
  @ExceptionHandler(OptimisticLockingFailureException.class)
  ResponseEntity<ProblemDetail> handleOptimisticLockingFailure(
      OptimisticLockingFailureException ex) {
    return problem(
        CONCURRENT_UPDATE,
        HttpStatus.CONFLICT,
        "Conflict",
        "Definition of done was updated by another request");
  }

  /**
   * 業務エラーをメッセージID付きの WARN で記録し、RFC 9457 の応答にする。ログと応答の detail には同じ文字列を使い、応答にはメッセージID を
   * {@code messageId} プロパティで含める。
   */
  private static ResponseEntity<ProblemDetail> problem(
      String messageId, HttpStatus status, String title, @Nullable String detail) {
    log.warn(messageId, detail);
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setTitle(title);
    problem.setProperty("messageId", messageId);
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(problem);
  }
}
