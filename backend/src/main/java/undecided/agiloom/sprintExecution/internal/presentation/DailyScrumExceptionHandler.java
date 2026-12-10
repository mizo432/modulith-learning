package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.persistence.EntityNotFoundException;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** デイリースクラムAPIの例外ハンドラ。エラー応答は RFC 9457（Problem Details）に統一する。 */
@RestControllerAdvice(assignableTypes = DailyScrumCommandController.class)
public class DailyScrumExceptionHandler {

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

  /** 入力不正（ID が数値でない場合の NumberFormatException を含む）は 400 とする。 */
  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
  }

  @ExceptionHandler(EntityNotFoundException.class)
  public ResponseEntity<ProblemDetail> handleEntityNotFound(EntityNotFoundException ex) {
    return problem(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
  }

  /** 同じスプリントに当日の記録が既にある場合は 409 とする。 */
  @ExceptionHandler(IllegalStateException.class)
  public ResponseEntity<ProblemDetail> handleIllegalState(IllegalStateException ex) {
    return problem(HttpStatus.CONFLICT, "Conflict", ex.getMessage());
  }

  /** 同時に記録して一意制約（uk_daily_scrums_sprint_date）に違反した場合も 409 とする。DB の詳細は返さない。 */
  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ProblemDetail> handleDataIntegrityViolation(
      DataIntegrityViolationException ex) {
    return problem(
        HttpStatus.CONFLICT, "Conflict", "Daily scrum is already recorded for the sprint today");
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
