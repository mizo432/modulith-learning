package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;

/** Sprint Review APIの例外ハンドラ。エラー応答は RFC 9457（Problem Details）に統一する。 */
@RestControllerAdvice(
    assignableTypes = {SprintReviewCommandController.class, SprintReviewQueryController.class})
class SprintReviewExceptionHandler {

  /** Sprint Review の version が競合したとき（競合したエンティティが分からないときを含む）の理由。 */
  private static final String SPRINT_REVIEW_CONFLICT_DETAIL =
      "Sprint Review was updated by another request";

  /** 楽観ロックで競合したエンティティのクラス名と、応答の理由の対応。 */
  private static final Map<String, String> CONFLICT_DETAILS_BY_ENTITY =
      Map.of(
          ReviewFeedback.class.getName(),
          "Review feedback was updated by another request",
          ReviewFeedbackDisposition.class.getName(),
          "Review feedback disposition was updated by another request");

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
    String detail =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", detail);
  }

  /**
   * 本文を読めない入力（JSON の構文誤り、決定事項記録で日付の形式でない・存在しない期限など、UC-SR-012）は 400 とする。
   * パーサーのメッセージは応答に含めない。
   */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ProblemDetail> handleNotReadable(HttpMessageNotReadableException ex) {
    return problem(HttpStatus.BAD_REQUEST, "Bad Request", "Malformed request body");
  }

  /**
   * 数値でない ID（NumberFormatException を含む）は 400 とする。参加者登録で定義にない役割、チーム構成と一致しない参加者
   * （UC-SR-003 制約1・2）、参加者名・従業員の重複、議題設定で定義にない区分、議題名の重複、必須議題の欠落（UC-SR-004
   * 制約1）、デモで DoD を満たしていない項目（UC-SR-006 制約1）・成否と失敗の理由の矛盾（UC-SR-006 代替フロー4a）、
   * フィードバック記録で定義にない関連の種別・関連の重複・空白の内容や発言者（UC-SR-007）、フィードバック分類で定義にない
   * 分類（表示ラベルを含む）・フィードバックの指定なし・重複（UC-SR-008 制約1）、対応方針の決定で定義にない方針（表示ラベルを
   * 含む）・空白の判断理由・方針と確認項目の矛盾（UC-SR-009 基本フロー6・7、代替フロー6a・6b）、決定事項記録で空白の決定事項・
   * 決定理由・確認事項、最大文字数を超える担当者（UC-SR-012 基本フロー2〜5・制約1）、既存Storyの更新で定義にない対象の種別
   * （表示ラベルを含む）・変更の指定なし・同じ項目の重複・空白の変更内容（UC-SR-011 基本フロー3・4、代替フロー3a）も該当する。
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
   * 関連アクターは PO・SM・ステークホルダー）。PO 以外の従業員によるフィードバック分類・対応方針の決定も 403 とする
   * （UC-SR-008 制約2、UC-SR-009 制約3）。PO 以外の従業員による既存Storyの更新も 403 とする（UC-SR-011 制約3）。PO・SM
   * 以外の従業員による決定事項の記録も 403 とする（UC-SR-012 の関連アクターは PO・SM）。
   */
  @ExceptionHandler(SprintReviewPermissionDeniedException.class)
  ResponseEntity<ProblemDetail> handlePermissionDenied(SprintReviewPermissionDeniedException ex) {
    return problem(HttpStatus.FORBIDDEN, "Forbidden", ex.getMessage());
  }

  /**
   * 状態の不整合は 409 とする。終了していない Sprint での開始・開始済みの Sprint での再開始（UC-SR-001 制約1・2）、
   * 準備中でない Sprint Review の準備（UC-SR-002、TR-SR-02）、準備中・準備完了でない Sprint Review への参加者登録
   * （UC-SR-003）・議題設定（UC-SR-004）、準備されていない Sprint Review の成果確認（UC-SR-005 前置条件）、開催中でない
   * Sprint Review でのデモの記録（UC-SR-006 前置条件）・フィードバック記録（UC-SR-007 前置条件）・決定事項の記録（UC-SR-012
   * 前置条件）、同じフィードバックへの同時の対応方針の初回決定（UC-SR-009、一意制約違反をサービスが変換する）、
   * 対応方針が未決定または MODIFY_STORY でないフィードバックに基づく既存Storyの更新（UC-SR-011 前置条件2）が該当する。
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
   * 同時の決め直しでフィードバック対応方針の version が競合した場合は、対応方針の競合であることを返す（UC-SR-009）。
   * DB・ORM のメッセージは応答に含めない。
   */
  @ExceptionHandler(OptimisticLockingFailureException.class)
  ResponseEntity<ProblemDetail> handleOptimisticLockingFailure(
      OptimisticLockingFailureException ex) {
    String entityClassName =
        ex instanceof ObjectOptimisticLockingFailureException objectEx
            ? objectEx.getPersistentClassName()
            : null;
    // 競合したエンティティが分からない場合は、従来どおり Sprint Review の競合として返す
    String detail =
        entityClassName == null
            ? SPRINT_REVIEW_CONFLICT_DETAIL
            : CONFLICT_DETAILS_BY_ENTITY.getOrDefault(
                entityClassName, SPRINT_REVIEW_CONFLICT_DETAIL);
    return problem(HttpStatus.CONFLICT, "Conflict", detail);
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
