package undecided.agiloom.outcomeAdaptation.internal;

/**
 * Sprint Review を開始する権限がない場合にスローされる例外（UC-SR-001 制約3）。
 *
 * <p>Sprint Review を開始できるのは対象 Sprint のチームの PO または SM のみ。
 * それ以外の従業員が開始を試みた場合にスローし、プレゼンテーション層で HTTP 403 に変換する。
 */
class SprintReviewPermissionDeniedException extends RuntimeException {

  SprintReviewPermissionDeniedException(String message) {
    super(message);
  }
}
