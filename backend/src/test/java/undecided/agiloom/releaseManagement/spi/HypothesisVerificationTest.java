package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説検証（INF-AD-06）の単体テスト（UC-AD-013）。
 *
 * <p>仮説（仮説内容）と期待結果は必須（UC-AD-013 制約1）、仮説は 1000 文字以内（制約2、docs/plans/issue-786-plan.md H1）、仮説名は
 * 必須（INF-AD-06）。検証結果は任意で、空白だけなら未入力として扱う。初期状態は検証中（項目辞書が初期状態の正本）で、検証結果が
 * 入力されていれば同じ記録の中で検証完了へ遷移する（H4）。最大文字数は HypothesisVerification の定数を基準に組み立て、数値を
 * 直書きしない（ADR-002）。ただし UC 本文が明示する仮説の上限（1000）だけは、定数がその値であることを直接確かめる。
 */
@Tag("small")
@DisplayName("仮説検証の単体テスト（UC-AD-013、INF-AD-06）")
class HypothesisVerificationTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId VERIFICATION_ID = SnowflakeId.of(9401L);
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);

  private static final String HYPOTHESIS_NAME = "オンボーディング短縮仮説";
  private static final String HYPOTHESIS_CONTENT = "初回ログイン時のチュートリアルを短くすると、7日継続率が上がる";
  private static final String EXPECTED_RESULT = "7日継続率が10ポイント上がる";
  private static final String VERIFICATION_RESULT = "7日継続率は12ポイント上がった";

  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);

  private static HypothesisVerification record(
      String hypothesisName,
      String hypothesisContent,
      String expectedResult,
      @Nullable String verificationResult) {
    return HypothesisVerification.record(
        VERIFICATION_ID,
        RELEASE_PLAN_ID,
        hypothesisName,
        hypothesisContent,
        expectedResult,
        verificationResult,
        CREATED_BY,
        CREATED_AT);
  }

  private static HypothesisVerification recordWithResult(@Nullable String verificationResult) {
    return record(HYPOTHESIS_NAME, HYPOTHESIS_CONTENT, EXPECTED_RESULT, verificationResult);
  }

  @Nested
  @DisplayName("記録（基本フロー3〜5、状態）")
  class Record {

    @Test
    @DisplayName("検証結果なしで記録したとき、入力値・計画ID・作成者・作成日時を持ち、状態は検証中（初期状態）、更新日時は作成日時になる")
    void shouldRecordInProgressWithoutResult() {
      HypothesisVerification verification = recordWithResult(null);

      assertThat(verification.getId()).isEqualTo(VERIFICATION_ID);
      assertThat(verification.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(verification.getHypothesisName()).isEqualTo(HYPOTHESIS_NAME);
      assertThat(verification.getHypothesisContent()).isEqualTo(HYPOTHESIS_CONTENT);
      assertThat(verification.getExpectedResult()).isEqualTo(EXPECTED_RESULT);
      assertThat(verification.getVerificationResult()).isNull();
      assertThat(verification.getStatus()).isEqualTo(HypothesisVerificationStatus.IN_PROGRESS);
      assertThat(verification.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(verification.getCreatedAt()).isEqualTo(CREATED_AT);
      assertThat(verification.getUpdatedAt()).isEqualTo(CREATED_AT);
      assertThat(verification.getVersion()).isNull();
    }

    @Test
    @DisplayName("検証結果ありで記録したとき、検証結果を持ち、状態は検証完了になる（検証中→検証完了、トリガー UC-AD-013）")
    void shouldRecordCompletedWithResult() {
      HypothesisVerification verification = recordWithResult(VERIFICATION_RESULT);

      assertThat(verification.getVerificationResult()).isEqualTo(VERIFICATION_RESULT);
      assertThat(verification.getStatus()).isEqualTo(HypothesisVerificationStatus.COMPLETED);
      assertThat(verification.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("検証結果が空文字・空白だけのとき、未入力として null を持ち、状態は検証中になる（検証結果は任意）")
    void shouldTreatBlankResultAsMissing() {
      HypothesisVerification empty = recordWithResult("");
      HypothesisVerification blank = recordWithResult("   ");

      assertThat(empty.getVerificationResult()).isNull();
      assertThat(empty.getStatus()).isEqualTo(HypothesisVerificationStatus.IN_PROGRESS);
      assertThat(blank.getVerificationResult()).isNull();
      assertThat(blank.getStatus()).isEqualTo(HypothesisVerificationStatus.IN_PROGRESS);
    }
  }

  @Nested
  @DisplayName("必須項目（UC-AD-013 制約1・代替フロー3a、INF-AD-06 必須）")
  class Required {

    @Test
    @DisplayName("仮説（仮説内容）が空文字・空白だけのとき、IllegalArgumentExceptionとなる（制約1）")
    void shouldRejectBlankHypothesisContent() {
      assertThatThrownBy(() -> record(HYPOTHESIS_NAME, "", EXPECTED_RESULT, null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> record(HYPOTHESIS_NAME, "  ", EXPECTED_RESULT, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("期待結果が空文字・空白だけのとき、IllegalArgumentExceptionとなる（制約1）")
    void shouldRejectBlankExpectedResult() {
      assertThatThrownBy(() -> record(HYPOTHESIS_NAME, HYPOTHESIS_CONTENT, "", null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> record(HYPOTHESIS_NAME, HYPOTHESIS_CONTENT, "  ", null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("仮説名が空文字・空白だけのとき、IllegalArgumentExceptionとなる（INF-AD-06 必須）")
    void shouldRejectBlankHypothesisName() {
      assertThatThrownBy(() -> record("", HYPOTHESIS_CONTENT, EXPECTED_RESULT, null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> record("  ", HYPOTHESIS_CONTENT, EXPECTED_RESULT, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("検証結果以外の引数が null のとき、NullPointerExceptionとなる")
    void shouldRejectNullArguments() {
      assertThatThrownBy(
              () ->
                  HypothesisVerification.record(
                      null,
                      RELEASE_PLAN_ID,
                      HYPOTHESIS_NAME,
                      HYPOTHESIS_CONTENT,
                      EXPECTED_RESULT,
                      null,
                      CREATED_BY,
                      CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  HypothesisVerification.record(
                      VERIFICATION_ID,
                      null,
                      HYPOTHESIS_NAME,
                      HYPOTHESIS_CONTENT,
                      EXPECTED_RESULT,
                      null,
                      CREATED_BY,
                      CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> record(null, HYPOTHESIS_CONTENT, EXPECTED_RESULT, null))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> record(HYPOTHESIS_NAME, null, EXPECTED_RESULT, null))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> record(HYPOTHESIS_NAME, HYPOTHESIS_CONTENT, null, null))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  HypothesisVerification.record(
                      VERIFICATION_ID,
                      RELEASE_PLAN_ID,
                      HYPOTHESIS_NAME,
                      HYPOTHESIS_CONTENT,
                      EXPECTED_RESULT,
                      null,
                      null,
                      CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  HypothesisVerification.record(
                      VERIFICATION_ID,
                      RELEASE_PLAN_ID,
                      HYPOTHESIS_NAME,
                      HYPOTHESIS_CONTENT,
                      EXPECTED_RESULT,
                      null,
                      CREATED_BY,
                      null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("最大文字数（UC-AD-013 制約2、ADR-002）")
  class MaxLength {

    @Test
    @DisplayName("仮説（仮説内容）の上限は UC-AD-013 制約2 の1000文字である（EVT-AD-009 の2000ではない、H1）")
    void hypothesisContentMaxLengthShouldBe1000() {
      assertThat(HypothesisVerification.HYPOTHESIS_CONTENT_MAX_LENGTH).isEqualTo(1000);
    }

    @Test
    @DisplayName("仮説が1000文字ちょうどなら記録でき、1001文字ならIllegalArgumentExceptionとなる（制約2）")
    void shouldBoundHypothesisContent() {
      String max = "あ".repeat(HypothesisVerification.HYPOTHESIS_CONTENT_MAX_LENGTH);
      String over = "あ".repeat(HypothesisVerification.HYPOTHESIS_CONTENT_MAX_LENGTH + 1);

      assertThat(record(HYPOTHESIS_NAME, max, EXPECTED_RESULT, null).getHypothesisContent())
          .isEqualTo(max);
      assertThatThrownBy(() -> record(HYPOTHESIS_NAME, over, EXPECTED_RESULT, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("仮説名・期待結果・検証結果は最大文字数ちょうどなら記録でき、1文字超えるとIllegalArgumentExceptionとなる")
    void shouldBoundOtherTextFields() {
      String name = "い".repeat(HypothesisVerification.HYPOTHESIS_NAME_MAX_LENGTH);
      String expected = "う".repeat(HypothesisVerification.EXPECTED_RESULT_MAX_LENGTH);
      String result = "え".repeat(HypothesisVerification.VERIFICATION_RESULT_MAX_LENGTH);

      HypothesisVerification atMax = record(name, HYPOTHESIS_CONTENT, expected, result);
      assertThat(atMax.getHypothesisName()).isEqualTo(name);
      assertThat(atMax.getExpectedResult()).isEqualTo(expected);
      assertThat(atMax.getVerificationResult()).isEqualTo(result);

      assertThatThrownBy(() -> record(name + "い", HYPOTHESIS_CONTENT, EXPECTED_RESULT, null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> record(HYPOTHESIS_NAME, HYPOTHESIS_CONTENT, expected + "う", null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> recordWithResult(result + "え"))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
