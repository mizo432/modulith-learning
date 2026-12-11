package undecided.agiloom.requirementBacklog.spi;

/**
 * ES-03（ソース管理システム）への接続や応答に失敗したことを表す例外（UC-BL-025、Issue #1131）。
 *
 * <p>API では 502 として返し、画面でエラーメッセージと再試行手段を表示します（代替フロー 4a）。
 */
public class SourceControlExternalException extends RuntimeException {

  public SourceControlExternalException(String message) {
    super(message);
  }

  public SourceControlExternalException(String message, Throwable cause) {
    super(message, cause);
  }
}
