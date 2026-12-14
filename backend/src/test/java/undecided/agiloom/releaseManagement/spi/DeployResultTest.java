package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * デプロイ結果（INF-AD-03）の単体テスト（UC-AD-007）。
 *
 * <p>初期状態はデプロイ中（項目辞書が初期状態の正本）。許す遷移はデプロイ中→成功、デプロイ中→失敗、失敗→ロールバックだけで、
 * 終端状態（成功・ロールバック）からの遷移は {@link IllegalStateException}（API では 409）で拒否する。拒否した場合はどの項目も
 * 変わらない。最大文字数は DeployResult の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("デプロイ結果の単体テスト（UC-AD-007、INF-AD-03）")
class DeployResultTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId DEPLOY_RESULT_ID = SnowflakeId.of(9201L);
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId EXECUTED_BY = SnowflakeId.of(8003L);

  private static final String ENVIRONMENT = "ステージング";
  private static final String DEPLOY_VERSION = "1.2.0";
  private static final String ROLLBACK_PROCEDURE = "1.1.0 のイメージを再デプロイする";
  private static final String ERROR_MESSAGE = "ヘルスチェックがタイムアウトした";

  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 14, 10, 0);
  private static final LocalDateTime FINISHED_AT = LocalDateTime.of(2026, 12, 14, 10, 5);
  private static final LocalDateTime ROLLED_BACK_AT = LocalDateTime.of(2026, 12, 14, 10, 20);

  private static DeployResult start(
      String environment, String deployVersion, @Nullable String rollbackProcedure) {
    return DeployResult.start(
        DEPLOY_RESULT_ID,
        RELEASE_PLAN_ID,
        environment,
        deployVersion,
        rollbackProcedure,
        EXECUTED_BY,
        STARTED_AT);
  }

  private static DeployResult deploying() {
    return start(ENVIRONMENT, DEPLOY_VERSION, ROLLBACK_PROCEDURE);
  }

  private static DeployResult succeeded() {
    DeployResult result = deploying();
    result.succeed(FINISHED_AT);
    return result;
  }

  private static DeployResult failed() {
    DeployResult result = deploying();
    result.fail(ERROR_MESSAGE, FINISHED_AT);
    return result;
  }

  private static DeployResult rolledBack() {
    DeployResult result = failed();
    result.rollback(ROLLED_BACK_AT);
    return result;
  }

  /** 遷移の可否と結果に関わる項目の写し。拒否した遷移で何も変わらないことを確かめる。 */
  private record Snapshot(
      DeployResultStatus status,
      @Nullable LocalDateTime finishedAt,
      @Nullable String errorMessage,
      LocalDateTime updatedAt,
      String environment,
      String deployVersion,
      @Nullable String rollbackProcedure,
      LocalDateTime startedAt) {

    static Snapshot of(DeployResult result) {
      return new Snapshot(
          result.getStatus(),
          result.getFinishedAt(),
          result.getErrorMessage(),
          result.getUpdatedAt(),
          result.getEnvironment(),
          result.getDeployVersion(),
          result.getRollbackProcedure(),
          result.getStartedAt());
    }
  }

  private static void assertRejectedWithoutChange(
      DeployResult result, Consumer<DeployResult> transition) {
    Snapshot before = Snapshot.of(result);

    assertThatThrownBy(() -> transition.accept(result)).isInstanceOf(IllegalStateException.class);

    assertThat(Snapshot.of(result)).isEqualTo(before);
  }

  @Nested
  @DisplayName("デプロイの開始（基本フロー3〜6、初期状態）")
  class Start {

    @Test
    @DisplayName("開始したとき、入力値・計画ID・実行者を持ち、状態はデプロイ中、終了日時とエラーメッセージは未設定になる")
    void shouldStartInDeployingStatus() {
      DeployResult result = deploying();

      assertThat(result.getId()).isEqualTo(DEPLOY_RESULT_ID);
      assertThat(result.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(result.getEnvironment()).isEqualTo(ENVIRONMENT);
      assertThat(result.getDeployVersion()).isEqualTo(DEPLOY_VERSION);
      assertThat(result.getRollbackProcedure()).isEqualTo(ROLLBACK_PROCEDURE);
      assertThat(result.getExecutedBy()).isEqualTo(EXECUTED_BY);
      assertThat(result.getStatus()).isEqualTo(DeployResultStatus.DEPLOYING);
      assertThat(result.getFinishedAt()).isNull();
      assertThat(result.getErrorMessage()).isNull();
    }

    @Test
    @DisplayName("開始日時・作成日時・更新日時はいずれも開始した時刻になる")
    void shouldRecordStartedAtAsCreatedAndUpdatedAt() {
      DeployResult result = deploying();

      assertThat(result.getStartedAt()).isEqualTo(STARTED_AT);
      assertThat(result.getCreatedAt()).isEqualTo(STARTED_AT);
      assertThat(result.getUpdatedAt()).isEqualTo(STARTED_AT);
    }

    @Test
    @DisplayName("ロールバック手順を省略（null）・空白だけにしたとき、未入力としてnullになる（INF-AD-03 任意）")
    void shouldNormalizeMissingRollbackProcedure() {
      assertThat(start(ENVIRONMENT, DEPLOY_VERSION, null).getRollbackProcedure()).isNull();
      assertThat(start(ENVIRONMENT, DEPLOY_VERSION, "   ").getRollbackProcedure()).isNull();
    }

    @Test
    @DisplayName("環境・バージョン・ロールバック手順が最大文字数ちょうどのとき、開始できる（ADR-002）")
    void shouldAcceptMaxLength() {
      String environment = "あ".repeat(DeployResult.ENVIRONMENT_MAX_LENGTH);
      String deployVersion = "1".repeat(DeployResult.DEPLOY_VERSION_MAX_LENGTH);
      String rollbackProcedure = "う".repeat(DeployResult.ROLLBACK_PROCEDURE_MAX_LENGTH);

      DeployResult result = start(environment, deployVersion, rollbackProcedure);

      assertThat(result.getEnvironment()).isEqualTo(environment);
      assertThat(result.getDeployVersion()).isEqualTo(deployVersion);
      assertThat(result.getRollbackProcedure()).isEqualTo(rollbackProcedure);
    }

    @Test
    @DisplayName("環境が空白だけのとき、IllegalArgumentExceptionで拒否する（BUC-AD-03 制約1 環境は必須）")
    void shouldRejectBlankEnvironment() {
      assertThatThrownBy(() -> start("  ", DEPLOY_VERSION, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("バージョンが空白だけのとき、IllegalArgumentExceptionで拒否する（BUC-AD-03 制約1 バージョンは必須）")
    void shouldRejectBlankDeployVersion() {
      assertThatThrownBy(() -> start(ENVIRONMENT, " ", null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("環境・バージョン・ロールバック手順が最大文字数を1文字超えるとき、IllegalArgumentExceptionで拒否する")
    void shouldRejectTooLongText() {
      assertThatThrownBy(
              () ->
                  start(
                      "あ".repeat(DeployResult.ENVIRONMENT_MAX_LENGTH + 1), DEPLOY_VERSION, null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () ->
                  start(ENVIRONMENT, "1".repeat(DeployResult.DEPLOY_VERSION_MAX_LENGTH + 1), null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () ->
                  start(
                      ENVIRONMENT,
                      DEPLOY_VERSION,
                      "う".repeat(DeployResult.ROLLBACK_PROCEDURE_MAX_LENGTH + 1)))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("必須の引数（ID・計画ID・環境・バージョン・実行者・開始日時）がnullのとき、NullPointerExceptionで拒否する")
    void shouldRejectNullRequiredArguments() {
      assertThatThrownBy(
              () ->
                  DeployResult.start(
                      null, RELEASE_PLAN_ID, ENVIRONMENT, DEPLOY_VERSION, null, EXECUTED_BY,
                      STARTED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  DeployResult.start(
                      DEPLOY_RESULT_ID, null, ENVIRONMENT, DEPLOY_VERSION, null, EXECUTED_BY,
                      STARTED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  DeployResult.start(
                      DEPLOY_RESULT_ID, RELEASE_PLAN_ID, null, DEPLOY_VERSION, null, EXECUTED_BY,
                      STARTED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  DeployResult.start(
                      DEPLOY_RESULT_ID, RELEASE_PLAN_ID, ENVIRONMENT, null, null, EXECUTED_BY,
                      STARTED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  DeployResult.start(
                      DEPLOY_RESULT_ID, RELEASE_PLAN_ID, ENVIRONMENT, DEPLOY_VERSION, null, null,
                      STARTED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  DeployResult.start(
                      DEPLOY_RESULT_ID, RELEASE_PLAN_ID, ENVIRONMENT, DEPLOY_VERSION, null,
                      EXECUTED_BY, null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("許可された遷移（INF-AD-03 状態遷移）")
  class AllowedTransitions {

    @Test
    @DisplayName("デプロイ中→成功: 状態が成功になり、終了日時・更新日時を記録し、エラーメッセージは未設定のまま")
    void deployingToSuccess() {
      DeployResult result = deploying();

      result.succeed(FINISHED_AT);

      assertThat(result.getStatus()).isEqualTo(DeployResultStatus.SUCCESS);
      assertThat(result.getFinishedAt()).isEqualTo(FINISHED_AT);
      assertThat(result.getUpdatedAt()).isEqualTo(FINISHED_AT);
      assertThat(result.getErrorMessage()).isNull();
      assertThat(result.getStartedAt()).isEqualTo(STARTED_AT);
      assertThat(result.getCreatedAt()).isEqualTo(STARTED_AT);
    }

    @Test
    @DisplayName("デプロイ中→失敗: 状態が失敗になり、エラーメッセージ・終了日時・更新日時を記録する")
    void deployingToFailed() {
      DeployResult result = deploying();

      result.fail(ERROR_MESSAGE, FINISHED_AT);

      assertThat(result.getStatus()).isEqualTo(DeployResultStatus.FAILED);
      assertThat(result.getErrorMessage()).isEqualTo(ERROR_MESSAGE);
      assertThat(result.getFinishedAt()).isEqualTo(FINISHED_AT);
      assertThat(result.getUpdatedAt()).isEqualTo(FINISHED_AT);
      assertThat(result.getStartedAt()).isEqualTo(STARTED_AT);
    }

    @Test
    @DisplayName("失敗のエラーメッセージは任意で、null・空白だけなら未設定（null）になる（INF-AD-03 任意）")
    void failedWithoutErrorMessage() {
      DeployResult withNull = deploying();
      withNull.fail(null, FINISHED_AT);
      DeployResult withBlank = deploying();
      withBlank.fail("  ", FINISHED_AT);

      assertThat(withNull.getStatus()).isEqualTo(DeployResultStatus.FAILED);
      assertThat(withNull.getErrorMessage()).isNull();
      assertThat(withBlank.getErrorMessage()).isNull();
    }

    @Test
    @DisplayName("エラーメッセージが最大文字数ちょうどなら記録でき、1文字超えるとIllegalArgumentExceptionで拒否して何も変わらない")
    void failedErrorMessageLength() {
      String maxMessage = "え".repeat(DeployResult.ERROR_MESSAGE_MAX_LENGTH);
      DeployResult accepted = deploying();
      accepted.fail(maxMessage, FINISHED_AT);
      assertThat(accepted.getErrorMessage()).isEqualTo(maxMessage);

      DeployResult rejected = deploying();
      Snapshot before = Snapshot.of(rejected);
      assertThatThrownBy(
              () ->
                  rejected.fail(
                      "え".repeat(DeployResult.ERROR_MESSAGE_MAX_LENGTH + 1), FINISHED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThat(Snapshot.of(rejected)).isEqualTo(before);
    }

    @Test
    @DisplayName("失敗→ロールバック: 状態がロールバックになり、更新日時を記録し、失敗時のエラーメッセージは残る")
    void failedToRollback() {
      DeployResult result = failed();

      result.rollback(ROLLED_BACK_AT);

      assertThat(result.getStatus()).isEqualTo(DeployResultStatus.ROLLBACK);
      assertThat(result.getUpdatedAt()).isEqualTo(ROLLED_BACK_AT);
      assertThat(result.getFinishedAt()).isEqualTo(ROLLED_BACK_AT);
      assertThat(result.getErrorMessage()).isEqualTo(ERROR_MESSAGE);
      assertThat(result.getStartedAt()).isEqualTo(STARTED_AT);
    }
  }

  @Nested
  @DisplayName("許可されない遷移はIllegalStateExceptionで拒否し、どの項目も変わらない")
  class RejectedTransitions {

    @Test
    @DisplayName("デプロイ中→ロールバックは許さない（ロールバックは失敗からだけ）")
    void deployingToRollback() {
      assertRejectedWithoutChange(deploying(), result -> result.rollback(ROLLED_BACK_AT));
    }

    @Test
    @DisplayName("成功（終端状態）からは、成功・失敗・ロールバックのどれにも遷移しない")
    void fromSuccess() {
      assertRejectedWithoutChange(succeeded(), result -> result.succeed(ROLLED_BACK_AT));
      assertRejectedWithoutChange(
          succeeded(), result -> result.fail(ERROR_MESSAGE, ROLLED_BACK_AT));
      assertRejectedWithoutChange(succeeded(), result -> result.rollback(ROLLED_BACK_AT));
    }

    @Test
    @DisplayName("失敗からは、成功・失敗へは遷移しない")
    void fromFailed() {
      assertRejectedWithoutChange(failed(), result -> result.succeed(ROLLED_BACK_AT));
      assertRejectedWithoutChange(failed(), result -> result.fail("別のエラー", ROLLED_BACK_AT));
    }

    @Test
    @DisplayName("ロールバック（終端状態）からは、成功・失敗・ロールバックのどれにも遷移しない")
    void fromRollback() {
      assertRejectedWithoutChange(rolledBack(), result -> result.succeed(ROLLED_BACK_AT));
      assertRejectedWithoutChange(
          rolledBack(), result -> result.fail("別のエラー", ROLLED_BACK_AT));
      assertRejectedWithoutChange(rolledBack(), result -> result.rollback(ROLLED_BACK_AT));
    }

    @Test
    @DisplayName("終端状態からの遷移は、引数が不正（最大文字数超過）でも状態の判定を優先してIllegalStateExceptionで拒否する")
    void terminalCheckPrecedesArgumentValidation() {
      assertRejectedWithoutChange(
          succeeded(),
          result ->
              result.fail("え".repeat(DeployResult.ERROR_MESSAGE_MAX_LENGTH + 1), ROLLED_BACK_AT));
    }
  }
}
