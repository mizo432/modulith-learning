package undecided.agiloom.requirementBacklog.internal;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Story Mapの例外ハンドラ（RFC 9457 Problem Details、UC-BL-023 第1段）。 */
@RestControllerAdvice(
    assignableTypes = {StoryMapCommandController.class, StoryMapQueryController.class})
class StoryMapExceptionHandler {

  @ExceptionHandler(BacklogItemPermissionDeniedException.class)
  ProblemDetail handlePermissionDenied(BacklogItemPermissionDeniedException exception) {
    ProblemDetail problemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
    problemDetail.setTitle("権限がありません");
    return problemDetail;
  }

  @ExceptionHandler(IllegalStateException.class)
  ProblemDetail handleIllegalState(IllegalStateException exception) {
    ProblemDetail problemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    problemDetail.setTitle("状態が競合しています");
    return problemDetail;
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail handleIllegalArgument(IllegalArgumentException exception) {
    ProblemDetail problemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    problemDetail.setTitle("リクエストが不正です");
    return problemDetail;
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  ProblemDetail handleOptimisticLocking(OptimisticLockingFailureException exception) {
    ProblemDetail problemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "他のユーザーによって更新されています。再読み込みしてください。");
    problemDetail.setTitle("楽観ロック競合");
    return problemDetail;
  }
}
