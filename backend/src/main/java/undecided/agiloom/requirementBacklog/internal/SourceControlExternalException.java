package undecided.agiloom.requirementBacklog.internal;

/**
 * ES-03（ソース管理システム）への接続や応答に失敗したことを表す例外（UC-BL-025、Issue #1131）。
 *
 * <p>API では 502 として返し、画面でエラーメッセージと再試行手段を表示します（代替フロー 4a）。
 */
class SourceControlExternalException extends RuntimeException {

  SourceControlExternalException(String message) {
    super(message);
  }

  SourceControlExternalException(String message, Throwable cause) {
    super(message, cause);
  }
}
