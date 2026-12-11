package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.persistence.EntityNotFoundException;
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
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;

/** ソース管理情報APIの例外ハンドラ（UC-SP-018）。エラー応答は RFC 9457（Problem Details）に統一する。 */
@RestControllerAdvice(
    assignableTypes = {
      SprintSourceControlLinkCommandController.class,
      SprintSourceControlCandidateQueryController.class
    })
public class SprintSourceControlExceptionHandler {

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
    String detail =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", detail);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ProblemDetail> handleNotReadable(HttpMessageNotReadableException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", "Malformed request body");
  }

  /** 種別（linkType）が未指定の場合は 400 とする。 */
  @ExceptionHandler(MissingServletRequestParameterException.class)
  public ResponseEntity<ProblemDetail> handleMissingParameter(
      MissingServletRequestParameterException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
  }

  /** 種別（linkType）が区分値に無い場合は 400 とする。 */
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<ProblemDetail> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", "Invalid value for " + ex.getName());
  }

  /** 入力不正（ID が数値でない場合の NumberFormatException、ES-03 に無い識別子を含む）は 400 とする。 */
  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
  }

  @ExceptionHandler(EntityNotFoundException.class)
  public ResponseEntity<ProblemDetail> handleEntityNotFound(EntityNotFoundException ex) {
    return problem(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
  }

  /** 同じ関連付けの重複、ES-03 と未連携（リポジトリ設定なし）は 409 とする。 */
  @ExceptionHandler(IllegalStateException.class)
  public ResponseEntity<ProblemDetail> handleIllegalState(IllegalStateException ex) {
    return problem(HttpStatus.CONFLICT, "Conflict", ex.getMessage());
  }

  /** 同時更新（楽観ロックの失敗）は 409 とする。 */
  @ExceptionHandler(OptimisticLockingFailureException.class)
  public ResponseEntity<ProblemDetail> handleOptimisticLockingFailure(
      OptimisticLockingFailureException ex) {
    return problem(HttpStatus.CONFLICT, "Conflict", ex.getMessage());
  }

  /** 同時の関連付けによる一意制約違反（UNIQUE(sprint_backlog_item_id, link_type, identifier)）は 409 とする。 */
  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ProblemDetail> handleDataIntegrityViolation(
      DataIntegrityViolationException ex) {
    return problem(HttpStatus.CONFLICT, "Conflict", "Source control info already linked");
  }

  /**
   * ES-03 への接続・応答の失敗は 502 とし、再試行を促す（UC-SP-018 代替フロー4a）。
   *
   * <p>例外の内容（GitHub の応答ステータスなど）は利用者に返さない。
   */
  @ExceptionHandler(SourceControlExternalException.class)
  public ResponseEntity<ProblemDetail> handleExternalSystem(SourceControlExternalException ex) {
    return problem(
        HttpStatus.BAD_GATEWAY,
        "Bad Gateway",
        "ソース管理システムへの接続に失敗しました。時間をおいて再試行してください。");
  }

  private static ResponseEntity<ProblemDetail> problem(
      HttpStatus status, String title, @Nullable String detail) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setTitle(title);
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(problem);
  }
}
