package undecided.agiloom.sprintExecution.internal.query;

/**
 * ES-04（CI/CD パイプライン）への接続や応答に失敗したことを表す例外（UC-SP-019、Issue #1076）。
 *
 * <p>API では 502 として返し、利用者が再試行する（代替フロー 4a）。400・409 に変換されないよう、
 * {@link IllegalArgumentException}・{@link IllegalStateException} は継承しない。
 */
public class CiCdPipelineException extends RuntimeException {

  public CiCdPipelineException(String message) {
    super(message);
  }

  public CiCdPipelineException(String message, Throwable cause) {
    super(message, cause);
  }
}
