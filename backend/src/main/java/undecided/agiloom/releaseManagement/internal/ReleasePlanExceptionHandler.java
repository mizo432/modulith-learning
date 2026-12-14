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
      ReleaseSuccessMetricQueryController.class
    })
class ReleasePlanExceptionHandler {

  /** 必須項目の未入力・空白（UC-AD-001 代替フロー3a・UC-AD-002 代替フロー4a・UC-AD-005 代替フロー4a・制約1）と最大文字数の超過は 400 とし、detail に項目名を含める。 */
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

  /** 数値でない ID（NumberFormatException を含む）と、ドメインが拒否した入力（空白・最大文字数の超過）は 400 とする。 */
  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
  }

  /** 存在しないリリース計画の更新・参照、存在しないリリースノートの更新・参照、存在しないデプロイ結果・利用状況の参照、存在しない成功指標・別の計画に属する成功指標の更新・参照は 404 とする（UC-AD-002〜UC-AD-006・UC-AD-008 の前置条件、UC-AD-009、UC-AD-011・UC-AD-012 前置条件2）。 */
  @ExceptionHandler(EntityNotFoundException.class)
  ResponseEntity<ProblemDetail> handleEntityNotFound(EntityNotFoundException ex) {
    return problem(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
  }

  /** 対象プロダクトの PO・開発者でない従業員による計画・更新・リリースノートの作成・更新は 403 とする（UC-AD-001・UC-AD-002・UC-AD-004・UC-AD-005 関連アクター ACT-02・ACT-04）。開発者でない従業員（PO を含む）によるデプロイの実行も 403 とする（UC-AD-007、BUC-AD-03 制約2）。PO でない従業員（開発者を含む）による成功指標の定義・更新も 403 とする（UC-AD-010・UC-AD-011、BUC-AD-05 制約2）。 */
  @ExceptionHandler(ReleasePlanPermissionDeniedException.class)
  ResponseEntity<ProblemDetail> handlePermissionDenied(ReleasePlanPermissionDeniedException ex) {
    return problem(HttpStatus.FORBIDDEN, "Forbidden", ex.getMessage());
  }

  /** 同じプロダクトにリリース名と対象バージョンが同じ計画がある場合と、計画にリリースノートがすでにある場合（INF-AD-01・INF-AD-02 の単一性）、終端状態（公開）のリリースノートの更新と、リリースノートの同時の更新（UC-AD-005）、終端状態（成功・ロールバック）のデプロイ結果の遷移（UC-AD-007）、同じ機能名・測定期間の利用状況の確認（INF-AD-04 の単一性、UC-AD-009）、同じ計画に同じ指標名の成功指標がある場合（UC-AD-010、INF-AD-05 同一性）、終端状態（達成）の成功指標の更新と、成功指標の同時の更新（UC-AD-011）は 409 とする。 */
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
