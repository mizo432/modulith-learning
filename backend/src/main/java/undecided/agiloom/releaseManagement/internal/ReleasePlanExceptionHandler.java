package undecided.agiloom.releaseManagement.internal;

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
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** リリース管理 API（対象は {@code assignableTypes} に挙げたコントローラー）の例外ハンドラ。エラー応答は RFC 9457（Problem Details）に統一する。 */
@RestControllerAdvice(
    assignableTypes = {
      ReleasePlanCommandController.class,
      ReleasePlanQueryController.class,
      ReleaseNoteCommandController.class,
      ReleaseNoteQueryController.class,
      DeployResultCommandController.class,
      DeployResultQueryController.class,
      UsageCommandController.class,
      UsageQueryController.class,
      ReleaseSuccessMetricCommandController.class,
      ReleaseSuccessMetricQueryController.class,
      HypothesisVerificationCommandController.class,
      HypothesisVerificationQueryController.class,
      ReleaseFeedbackCommandController.class,
      ReleaseFeedbackQueryController.class,
      RetrospectiveCommandController.class,
      RetrospectiveQueryController.class,
      ImprovementActionCommandController.class,
      ImprovementActionQueryController.class
    })
class ReleasePlanExceptionHandler {

  /** リクエストの検証エラー（必須項目の未入力・空白、最大文字数の超過など）は 400 とし、detail に項目名を含める。 */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
    String detail =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", detail);
  }

  /** 本文を読めない入力（JSON の構文誤り、日付として読めない計画日付）は 400 とする。パーサーのメッセージは応答に含めない。 */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ProblemDetail> handleNotReadable(HttpMessageNotReadableException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", "Malformed request body");
  }

  /** 数値でない ID（NumberFormatException を含む）と、ドメインの入力規則に反する入力（空白、最大文字数の超過、コード値の形式など）は 400 とする。 */
  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
  }

  /** 操作・参照の対象が存在しない場合は 404 とする。親の情報（計画・スプリントなど）の下のパスで、その親に属さない情報を指定した場合も、存在しないものとして扱う。どの対象を確かめるかは各サービスに書く。 */
  @ExceptionHandler(EntityNotFoundException.class)
  ResponseEntity<ProblemDetail> handleEntityNotFound(EntityNotFoundException ex) {
    return problem(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
  }

  /** 操作に必要なプロダクトでの役割を持たない従業員による操作は 403 とする。操作ごとに求める役割は ReleasePlanningPermissions の各メソッドと、それを呼ぶサービスに書く。 */
  @ExceptionHandler(ReleasePlanPermissionDeniedException.class)
  ResponseEntity<ProblemDetail> handlePermissionDenied(ReleasePlanPermissionDeniedException ex) {
    return problem(HttpStatus.FORBIDDEN, "Forbidden", ex.getMessage());
  }

  /** 情報の同一性・単一性に反する登録（同時の登録による一意制約違反をサービスが変換したものを含む）、終端状態の情報の変更、状態遷移ルールに反する状態の変更、同時の更新は 409 とし、サービスのメッセージを detail に返す。どの規則で拒否するかは各サービスとドメインに書く。 */
  @ExceptionHandler(IllegalStateException.class)
  ResponseEntity<ProblemDetail> handleIllegalState(IllegalStateException ex) {
    return problem(HttpStatus.CONFLICT, "Conflict", ex.getMessage());
  }

  /**
   * 同時の計画・更新で一意制約（uk_releases_product_name_version）に違反した場合も重複として 409 とする。DB のメッセージは応答に
   * 含めない。
   */
  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ProblemDetail> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
    return problem(
        HttpStatus.CONFLICT,
        "Conflict",
        "Release plan already exists for the same name and target version");
  }

  /** 同時の更新で version が競合した（楽観ロックに失敗した）場合は 409 とする（UC-AD-002）。DB・ORM のメッセージは応答に含めない。 */
  @ExceptionHandler(OptimisticLockingFailureException.class)
  ResponseEntity<ProblemDetail> handleOptimisticLockingFailure(
      OptimisticLockingFailureException ex) {
    return problem(
        HttpStatus.CONFLICT, "Conflict", "Release plan was updated by another request");
  }

  /**
   * ES-04（CI/CD パイプライン）に接続できない、またはその応答が不正な場合は 502 とし、利用者に再試行を促す（UC-AD-007 代替フロー4a）。
   * detail には接続先やトークンを含みうる内部の例外メッセージを出さず、利用者向けの文言を返す。
   */
  @ExceptionHandler(DeployPipelineException.class)
  ResponseEntity<ProblemDetail> handleDeployPipeline(DeployPipelineException ex) {
    return problem(
        HttpStatus.BAD_GATEWAY,
        "Bad Gateway",
        "CI/CDパイプラインにデプロイを依頼できませんでした。時間をおいて再試行してください。");
  }

  /**
   * ES-07（分析システム）に接続できない、またはその応答が不正な場合は 502 とし、利用者に再試行を促す（UC-AD-009 代替フロー3a）。
   * detail には接続先や API キーを含みうる内部の例外メッセージを出さず、利用者向けの文言を返す。
   */
  @ExceptionHandler(UsageAnalyticsException.class)
  ResponseEntity<ProblemDetail> handleUsageAnalytics(UsageAnalyticsException ex) {
    return problem(
        HttpStatus.BAD_GATEWAY,
        "Bad Gateway",
        "分析システムから利用状況を取得できませんでした。接続状況を確認して再試行してください。");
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
