package undecided.agiloom.releaseManagement.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説検証（INF-AD-06）。記録の規則は {@link #record} に書く。
 *
 * <p>1 つのリリース計画（INF-AD-01）に複数の仮説検証が関連付く（多対1）。仮説名が同じなら同じ仮説検証とみなし（INF-AD-06 同一性）、
 * 同じ計画の中で仮説名を一意にする（docs/plans/issue-786-plan.md H5）。初期状態は検証中で、検証結果が入力されていれば同じ記録の
 * 中で検証完了へ遷移する（H4）。UC の「仮説」は仮説内容とし、必須・1000 文字以内にする（UC-AD-013 制約1・制約2、H1）。
 * 項目の最大文字数は定数を正とし、検証・列定義・テストはこの定数を参照する（ADR-002）。AG-01 の仮説（productDiscovery の
 * Hypothesis）とは別の情報。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "hypothesis_verifications",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_hypothesis_verifications_plan_name",
          columnNames = {"release_plan_id", "hypothesis_name"})
    })
@Getter
public class HypothesisVerification {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected HypothesisVerification() {}

  /** 仮説名の最大文字数（資料に定めがないため EVT-AD-009 の制約に合わせる、docs/plans/issue-786-plan.md H2）。 */
  public static final int HYPOTHESIS_NAME_MAX_LENGTH = 255;

  /** 仮説内容の最大文字数（UC-AD-013 制約2。EVT-AD-009 の 2000 は採らない、docs/plans/issue-786-plan.md H1）。 */
  public static final int HYPOTHESIS_CONTENT_MAX_LENGTH = 1000;

  /** 期待結果の最大文字数（資料に定めがないため EVT-AD-009 の制約に合わせる、docs/plans/issue-786-plan.md H3）。 */
  public static final int EXPECTED_RESULT_MAX_LENGTH = 1000;

  /** 検証結果の最大文字数（資料に定めがないため EVT-AD-009 の制約に合わせる、docs/plans/issue-786-plan.md H3）。 */
  public static final int VERIFICATION_RESULT_MAX_LENGTH = 2000;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** 仮説検証の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 関連付けたリリース計画の ID。 */
  @Column(name = "release_plan_id", nullable = false, updatable = false)
  protected SnowflakeId releasePlanId;

  /** 仮説名（必須。計画の中で一意）。 */
  @Column(
      name = "hypothesis_name",
      nullable = false,
      updatable = false,
      length = HYPOTHESIS_NAME_MAX_LENGTH)
  protected String hypothesisName;

  /** 仮説内容（必須、UC-AD-013 制約1・制約2）。 */
  @Column(
      name = "hypothesis_content",
      nullable = false,
      updatable = false,
      length = HYPOTHESIS_CONTENT_MAX_LENGTH)
  protected String hypothesisContent;

  /** 期待結果（必須、UC-AD-013 制約1）。 */
  @Column(
      name = "expected_result",
      nullable = false,
      updatable = false,
      length = EXPECTED_RESULT_MAX_LENGTH)
  protected String expectedResult;

  /** 検証結果（任意。未入力なら null）。 */
  @Column(name = "verification_result", updatable = false, length = VERIFICATION_RESULT_MAX_LENGTH)
  protected @Nullable String verificationResult;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected HypothesisVerificationStatus status;

  /** 作成者（記録した従業員の ID）。 */
  @Column(name = "created_by", nullable = false, updatable = false)
  protected SnowflakeId createdBy;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private HypothesisVerification(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String hypothesisName,
      String hypothesisContent,
      String expectedResult,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    this.id = id;
    this.releasePlanId = releasePlanId;
    this.hypothesisName = hypothesisName;
    this.hypothesisContent = hypothesisContent;
    this.expectedResult = expectedResult;
    this.status = HypothesisVerificationStatus.IN_PROGRESS;
    this.createdBy = createdBy;
    this.createdAt = createdAt;
    this.updatedAt = createdAt;
  }

  /**
   * 仮説検証を記録する（UC-AD-013 基本フロー3〜5）。検証中（初期状態）で作り、検証結果が入力されていれば検証完了へ遷移させる
   * （docs/plans/issue-786-plan.md H4）。検証結果が空白だけなら未入力として扱う。更新日時は作成日時になる。操作者の権限と
   * 仮説名の一意性の検証は呼び出し側で行う。
   *
   * @param id 仮説検証の ID
   * @param releasePlanId 関連付けるリリース計画の ID
   * @param hypothesisName 仮説名
   * @param hypothesisContent 仮説内容
   * @param expectedResult 期待結果
   * @param verificationResult 検証結果（任意。null または空白なら未入力）
   * @param createdBy 記録した従業員の ID
   * @param createdAt 作成日時
   * @return 検証中、または検証結果があれば検証完了の仮説検証
   * @throws NullPointerException 検証結果以外の引数のいずれかが null の場合
   * @throws IllegalArgumentException 必須の文字列項目が空白の場合、または文字列項目が最大文字数を超える場合
   */
  public static HypothesisVerification record(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String hypothesisName,
      String hypothesisContent,
      String expectedResult,
      @Nullable String verificationResult,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(releasePlanId, "releasePlanId");
    Objects.requireNonNull(hypothesisName, "hypothesisName");
    Objects.requireNonNull(hypothesisContent, "hypothesisContent");
    Objects.requireNonNull(expectedResult, "expectedResult");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(createdAt, "createdAt");
    ReleaseTextRules.requireText(hypothesisName, "Hypothesis name", HYPOTHESIS_NAME_MAX_LENGTH);
    ReleaseTextRules.requireText(
        hypothesisContent, "Hypothesis content", HYPOTHESIS_CONTENT_MAX_LENGTH);
    ReleaseTextRules.requireText(expectedResult, "Expected result", EXPECTED_RESULT_MAX_LENGTH);
    String normalizedResult =
        ReleaseTextRules.normalizeOptionalText(
            verificationResult, "Verification result", VERIFICATION_RESULT_MAX_LENGTH);

    HypothesisVerification verification =
        new HypothesisVerification(
            id,
            releasePlanId,
            hypothesisName,
            hypothesisContent,
            expectedResult,
            createdBy,
            createdAt);
    if (normalizedResult != null) {
      verification.complete(normalizedResult);
    }
    return verification;
  }

  /** 検証中から検証完了へ遷移させ、検証結果を記録する（INF-AD-06 状態遷移、トリガー UC-AD-013）。 */
  private void complete(String result) {
    this.verificationResult = result;
    this.status = HypothesisVerificationStatus.COMPLETED;
  }
}
