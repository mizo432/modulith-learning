package undecided.agiloom.requirementBacklog.internal;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;

/**
 * ソース管理情報APIの例外をHTTPステータスへ変換するハンドラー。
 *
 * <p>エラーレスポンスは RFC 9457（Problem Details）形式で返す。
 *
 * <ul>
 *   <li>権限なし（チームメンバー以外）: 403
 *   <li>重複する関連付け・楽観ロック失敗: 409
 *   <li>入力不正・対象が存在しない: 400
 *   <li>ES-03（ソース管理システム）への接続失敗: 502
 * </ul>
 */
@RestControllerAdvice(
    assignableTypes = {
      BacklogItemSourceControlLinkCommandController.class,
      BacklogItemSourceControlLinkQueryController.class,
      SourceControlRepositorySettingCommandController.class,
      SourceControlRepositorySettingQueryController.class,
      BacklogItemSourceControlCandidateQueryController.class
    })
class SourceControlLinkExceptionHandler {

  @ExceptionHandler(BacklogItemPermissionDeniedException.class)
  ProblemDetail handlePermissionDenied(BacklogItemPermissionDeniedException ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
  }

  @ExceptionHandler(IllegalStateException.class)
  ProblemDetail handleIllegalState(IllegalStateException ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
  }

  @ExceptionHandler(SourceControlExternalException.class)
  ProblemDetail handleExternalSystem(SourceControlExternalException ex) {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.BAD_GATEWAY, "ソース管理システムへの接続に失敗しました。時間をおいて再試行してください。");
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  ProblemDetail handleOptimisticLockingFailure(OptimisticLockingFailureException ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
  }
}
