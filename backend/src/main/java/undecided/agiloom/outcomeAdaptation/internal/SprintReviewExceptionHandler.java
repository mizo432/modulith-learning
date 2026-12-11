package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;

/** Sprint Review APIの例外ハンドラ。エラー応答は RFC 9457（Problem Details）に統一する。 */
@RestControllerAdvice(
    assignableTypes = {SprintReviewCommandController.class, SprintReviewQueryController.class})
class SprintReviewExceptionHandler {

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
    String detail =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", detail);
  }

  /**
   * 数値でない ID（NumberFormatException を含む）は 400 とする。参加者登録で定義にない役割、チーム構成と一致しない参加者
   * （UC-SR-003 制約1・2）、参加者名・従業員の重複、議題設定で定義にない区分、議題名の重複、必須議題の欠落（UC-SR-004
   * 制約1）、デモで DoD を満たしていない項目（UC-SR-006 制約1）・成否と失敗の理由の矛盾（UC-SR-006 代替フロー4a）、
   * フィードバック記録で定義にない関連の種別・関連の重複・空白の内容や発言者（UC-SR-007）、フィードバック分類で定義にない
   * 分類（表示ラベルを含む）・フィードバックの指定なし・重複（UC-SR-008 制約1）も該当する。
   */
  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
  }

  @ExceptionHandler(EntityNotFoundException.class)
  ResponseEntity<ProblemDetail> handleEntityNotFound(EntityNotFoundException ex) {
    return problem(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
  }

  /**
   * 権限のない従業員による開始・準備・参加者登録・議題設定・デモの記録・フィードバック記録は 403 とする（UC-SR-001 制約3、
   * UC-SR-002 SR-02 制約1、UC-SR-003・UC-SR-004 の関連アクターは PO・SM、UC-SR-006 の関連アクターは開発者、UC-SR-007 の
   * 関連アクターは PO・SM・ステークホルダー）。PO 以外の従業員によるフィードバック分類も 403 とする（UC-SR-008 制約2）。
   */
  @ExceptionHandler(SprintReviewPermissionDeniedException.class)
  ResponseEntity<ProblemDetail> handlePermissionDenied(SprintReviewPermissionDeniedException ex) {
    return problem(HttpStatus.FORBIDDEN, "Forbidden", ex.getMessage());
  }

  /**
   * 状態の不整合は 409 とする。終了していない Sprint での開始・開始済みの Sprint での再開始（UC-SR-001 制約1・2）、
   * 準備中でない Sprint Review の準備（UC-SR-002、TR-SR-02）、準備中・準備完了でない Sprint Review への参加者登録
   * （UC-SR-003）・議題設定（UC-SR-004）、準備されていない Sprint Review の成果確認（UC-SR-005 前置条件）、開催中でない
   * Sprint Review でのデモの記録（UC-SR-006 前置条件）・フィードバック記録（UC-SR-007 前置条件）が該当する。
   */
  @ExceptionHandler(IllegalStateException.class)
  ResponseEntity<ProblemDetail> handleIllegalState(IllegalStateException ex) {
    return problem(HttpStatus.CONFLICT, "Conflict", ex.getMessage());
  }

  /**
   * 同時の開始で一意制約（uk_sprint_reviews_sprint）に違反した場合も重複として 409 とする（UC-SR-001 制約2）。
   * DB のメッセージは応答に含めない。
   */
  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ProblemDetail> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
    return problem(HttpStatus.CONFLICT, "Conflict", "Sprint Review is already started for the sprint");
  }

  /**
   * 同時の準備などで version が競合した（楽観ロックに失敗した）場合は 409 とする（UC-SR-002 後置条件2、遷移は 1 回だけ）。
   * 同時の分類で Reviewフィードバックの version が競合した場合も 409 とし、フィードバックの競合であることを返す（UC-SR-008）。
   * DB・ORM のメッセージは応答に含めない。
   */
  @ExceptionHandler(OptimisticLockingFailureException.class)
  ResponseEntity<ProblemDetail> handleOptimisticLockingFailure(
      OptimisticLockingFailureException ex) {
    if (ex instanceof ObjectOptimisticLockingFailureException objectEx
        && ReviewFeedback.class.getName().equals(objectEx.getPersistentClassName())) {
      return problem(
          HttpStatus.CONFLICT, "Conflict", "Review feedback was updated by another request");
    }
    return problem(
        HttpStatus.CONFLICT, "Conflict", "Sprint Review was updated by another request");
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
