package undecided.agiloom.releaseManagement.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * デプロイ結果（INF-AD-03、UC-AD-007）。
 *
 * <p>1 つのリリース計画（INF-AD-01）に複数のデプロイ結果が関連付く（多対1）。初期状態はデプロイ中で、許す遷移はデプロイ中→成功、
 * デプロイ中→失敗、失敗→ロールバックだけ。成功とロールバックは終端状態で、どの遷移もできない（INF-AD-03 状態遷移、ステートマシン図の
 * {@code <<exit>>}）。項目の最大文字数は定数を正とし、検証・列定義・テストはこの定数を参照する（ADR-002）。
 */
@Entity
@Table(schema = "undecided_ag", name = "deploy_results")
@Getter
public class DeployResult {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected DeployResult() {}

  /** 環境の最大文字数（資料に定めがないため EVT-AD-005 の制約に合わせる、docs/plans/issue-780-plan.md D4）。 */
  public static final int ENVIRONMENT_MAX_LENGTH = 100;

  /** バージョンの最大文字数（資料に定めがないため EVT-AD-005 の制約に合わせる、docs/plans/issue-780-plan.md D4）。 */
  public static final int DEPLOY_VERSION_MAX_LENGTH = 100;

  /** ロールバック手順の最大文字数（資料に定めがないため長文項目の先例に合わせる、docs/plans/issue-780-plan.md D4）。 */
  public static final int ROLLBACK_PROCEDURE_MAX_LENGTH = 5000;

  /** エラーメッセージの最大文字数（資料に定めがないため長文項目の先例に合わせる、docs/plans/issue-780-plan.md D4）。 */
  public static final int ERROR_MESSAGE_MAX_LENGTH = 5000;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** デプロイ結果の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 関連付けたリリース計画の ID。 */
  @Column(name = "release_plan_id", nullable = false, updatable = false)
  protected SnowflakeId releasePlanId;

  /** デプロイ対象環境（必須）。 */
  @Column(nullable = false, updatable = false, length = ENVIRONMENT_MAX_LENGTH)
  protected String environment;

  /** デプロイしたバージョン（必須）。楽観ロックの {@link #version} と区別するため、列名は deploy_version とする。 */
  @Column(
      name = "deploy_version",
      nullable = false,
      updatable = false,
      length = DEPLOY_VERSION_MAX_LENGTH)
  protected String deployVersion;

  /** ロールバック手順（任意。未入力は null）。 */
  @Column(name = "rollback_procedure", updatable = false, length = ROLLBACK_PROCEDURE_MAX_LENGTH)
  protected @Nullable String rollbackProcedure;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected DeployResultStatus status;

  /** デプロイ開始日時。 */
  @Column(name = "started_at", nullable = false, updatable = false)
  protected LocalDateTime startedAt;

  /** デプロイ終了日時（デプロイ中の間は null）。 */
  @Column(name = "finished_at")
  protected @Nullable LocalDateTime finishedAt;

  /** 失敗時のエラーメッセージ（任意。未設定は null）。 */
  @Column(name = "error_message", length = ERROR_MESSAGE_MAX_LENGTH)
  protected @Nullable String errorMessage;

  /** 実行者（デプロイを実行した従業員の ID）。 */
  @Column(name = "executed_by", nullable = false, updatable = false)
  protected SnowflakeId executedBy;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private DeployResult(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String environment,
      String deployVersion,
      @Nullable String rollbackProcedure,
      SnowflakeId executedBy,
      LocalDateTime startedAt) {
    this.id = id;
    this.releasePlanId = releasePlanId;
    this.environment = environment;
    this.deployVersion = deployVersion;
    this.rollbackProcedure = rollbackProcedure;
    this.status = DeployResultStatus.DEPLOYING;
    this.startedAt = startedAt;
    this.finishedAt = null;
    this.errorMessage = null;
    this.executedBy = executedBy;
    this.createdAt = startedAt;
    this.updatedAt = startedAt;
  }

  /**
   * デプロイを開始した結果を作る（UC-AD-007 基本フロー3〜4）。状態はデプロイ中（初期状態）、終了日時とエラーメッセージは未設定に
   * なり、作成日時・更新日時は開始日時になる。操作者の権限の検証は呼び出し側で行う。
   *
   * @param id デプロイ結果の ID
   * @param releasePlanId 関連付けるリリース計画の ID
   * @param environment デプロイ対象環境
   * @param deployVersion デプロイするバージョン
   * @param rollbackProcedure ロールバック手順（任意）。空白だけの場合は未入力として null にする
   * @param executedBy 実行した従業員の ID
   * @param startedAt デプロイ開始日時
   * @return デプロイ中のデプロイ結果
   * @throws NullPointerException ID・計画 ID・環境・バージョン・実行者・開始日時のいずれかが null の場合
   * @throws IllegalArgumentException 環境・バージョンが空白の場合、または最大文字数を超える項目がある場合
   */
  public static DeployResult start(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String environment,
      String deployVersion,
      @Nullable String rollbackProcedure,
      SnowflakeId executedBy,
      LocalDateTime startedAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(releasePlanId, "releasePlanId");
    Objects.requireNonNull(environment, "environment");
    Objects.requireNonNull(deployVersion, "deployVersion");
    Objects.requireNonNull(executedBy, "executedBy");
    Objects.requireNonNull(startedAt, "startedAt");
    ReleaseTextRules.requireText(environment, "Environment", ENVIRONMENT_MAX_LENGTH);
    ReleaseTextRules.requireText(deployVersion, "Deploy version", DEPLOY_VERSION_MAX_LENGTH);
    return new DeployResult(
        id,
        releasePlanId,
        environment,
        deployVersion,
        ReleaseTextRules.normalizeOptionalText(
            rollbackProcedure, "Rollback procedure", ROLLBACK_PROCEDURE_MAX_LENGTH),
        executedBy,
        startedAt);
  }

  /**
   * デプロイ中から成功へ遷移し、終了日時・更新日時を記録する。
   *
   * @throws IllegalStateException デプロイ中でない場合
   */
  public void succeed(LocalDateTime now) {
    Objects.requireNonNull(now, "now");
    requireStatus(DeployResultStatus.DEPLOYING);
    this.status = DeployResultStatus.SUCCESS;
    this.finishedAt = now;
    this.updatedAt = now;
  }

  /**
   * デプロイ中から失敗へ遷移し、エラーメッセージ・終了日時・更新日時を記録する。状態を検証してからエラーメッセージを検証し、項目を
   * 書き換えるため、拒否した場合はどの項目も変わらない。
   *
   * @param errorMessage エラーメッセージ（任意）。null・空白だけの場合は未設定（null）にする
   * @throws IllegalStateException デプロイ中でない場合
   * @throws IllegalArgumentException エラーメッセージが最大文字数を超える場合
   */
  public void fail(@Nullable String errorMessage, LocalDateTime now) {
    Objects.requireNonNull(now, "now");
    requireStatus(DeployResultStatus.DEPLOYING);
    String normalizedErrorMessage =
        ReleaseTextRules.normalizeOptionalText(
            errorMessage, "Error message", ERROR_MESSAGE_MAX_LENGTH);
    this.status = DeployResultStatus.FAILED;
    this.errorMessage = normalizedErrorMessage;
    this.finishedAt = now;
    this.updatedAt = now;
  }

  /**
   * 失敗からロールバックへ遷移し、終了日時・更新日時を記録する。失敗時のエラーメッセージは残す。
   *
   * @throws IllegalStateException 失敗でない場合
   */
  public void rollback(LocalDateTime now) {
    Objects.requireNonNull(now, "now");
    requireStatus(DeployResultStatus.FAILED);
    this.status = DeployResultStatus.ROLLBACK;
    this.finishedAt = now;
    this.updatedAt = now;
  }

  /**
   * 遷移元の状態であることを確かめる。終端状態の判定はこのメソッドだけが担う。遷移メソッドが遷移元として要求するのはデプロイ中（成功・
   * 失敗へ）と失敗（ロールバックへ）だけで、成功・ロールバックを遷移元とするメソッドはないため、終端状態（ステートマシン図の
   * {@code <<exit>>}）からの遷移はすべて拒否される（docs/plans/issue-780-plan.md D3）。
   */
  private void requireStatus(DeployResultStatus expected) {
    if (status != expected) {
      throw new IllegalStateException(
          "Deploy result cannot change in status " + status + ": deploy result " + id.value());
    }
  }
}
