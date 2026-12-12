package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.persistence.EntityNotFoundException;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import undecided.agiloom.sprintExecution.internal.query.CiCdPipelineException;

/** Sprint Board API（ボード更新・インクリメント完成確認・スプリント進捗・スプリントバックログ参照・ビルド・デプロイ状況確認・Urgentタスク登録・Urgentタスク更新・Urgentタスク参照・タスクとUser Storyの関連の設定・解除・Sprint Scope Change記録）の例外ハンドラ。エラー応答は RFC 9457（Problem Details）に統一する。 */
@RestControllerAdvice(
    assignableTypes = {
      SprintBoardCommandController.class,
      IncrementConfirmationCommandController.class,
      SprintProgressQueryController.class,
      SprintBacklogItemQueryController.class,
      BuildDeployStatusQueryController.class,
      UrgentTaskCommandController.class,
      UrgentTaskQueryController.class,
      TaskUserStoryLinkCommandController.class,
      SprintScopeChangeCommandController.class
    })
public class SprintBoardExceptionHandler {

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
    String detail =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", detail);
  }

  /** 定義されていない状態値など、本文を読み取れない場合は 400 とする。 */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ProblemDetail> handleNotReadable(HttpMessageNotReadableException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", "Malformed request body");
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
  }

  @ExceptionHandler(EntityNotFoundException.class)
  public ResponseEntity<ProblemDetail> handleEntityNotFound(EntityNotFoundException ex) {
    return problem(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
  }

  /** 無効な状態遷移（UC-SP-021 を含む）・担当者未設定での作業開始は 409 とする（UC-SP-008 代替フロー 3a）。 */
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

  /**
   * ES-04（CI/CD パイプライン）への接続や応答の失敗は 502 とする（UC-SP-019 代替フロー 4a、利用者が再試行する）。
   *
   * <p>detail には内部の例外メッセージを出さず、利用者向けの文言を返す。
   */
  @ExceptionHandler(CiCdPipelineException.class)
  public ResponseEntity<ProblemDetail> handleCiCdPipeline(CiCdPipelineException ex) {
    return problem(
        HttpStatus.BAD_GATEWAY,
        "Bad Gateway",
        "CI/CDパイプラインからビルド・デプロイ状況を取得できませんでした。時間をおいて再試行してください。");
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
