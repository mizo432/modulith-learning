package undecided.association.relationshipMgmt.personRole.internal.employee;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 従業員APIの例外をHTTPステータスへ変換するハンドラー。
 *
 * <p>エラーレスポンスは RFC 9457（Problem Details）形式で返す。
 *
 * <ul>
 *   <li>対象の従業員が存在しない: 404
 *   <li>状態遷移の前条件違反（既に無効な従業員の無効化）: 409
 * </ul>
 */
@RestControllerAdvice(assignableTypes = EmployeeCommandApi.class)
class EmployeeExceptionHandler {

  @ExceptionHandler(NotFoundBusinessException.class)
  ProblemDetail handleNotFound(NotFoundBusinessException ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
  }

  @ExceptionHandler(IllegalStateException.class)
  ProblemDetail handleIllegalState(IllegalStateException ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
  }
}
