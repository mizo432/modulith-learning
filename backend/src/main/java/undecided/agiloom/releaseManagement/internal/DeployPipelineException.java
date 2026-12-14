package undecided.agiloom.releaseManagement.internal;

/**
 * ES-04（CI/CD パイプライン）へのデプロイの依頼や、その応答に失敗したことを表す例外（UC-AD-007 代替フロー4a）。
 *
 * <p>API では 502 として返し、利用者が再試行する。400・409 に変換されないよう、{@link IllegalArgumentException}・
 * {@link IllegalStateException} は継承しない。
 */
class DeployPipelineException extends RuntimeException {

  DeployPipelineException(String message) {
    super(message);
  }

  DeployPipelineException(String message, Throwable cause) {
    super(message, cause);
  }
}
