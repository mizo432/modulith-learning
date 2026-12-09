package undecided.agiloom.productDiscovery.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static undecided.agiloom.productDiscovery.spi.KanoAnswer.DISLIKE;
import static undecided.agiloom.productDiscovery.spi.KanoAnswer.EXPECT;
import static undecided.agiloom.productDiscovery.spi.KanoAnswer.LIKE;
import static undecided.agiloom.productDiscovery.spi.KanoAnswer.NEUTRAL;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("KanoEvaluationのテスト")
class KanoEvaluationTest {

  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 9, 17, 0);
  private static final LocalDateTime EVALUATED_AT = LocalDateTime.of(2026, 12, 10, 9, 0);

  // 機能的回答×非機能的回答の組で各分類になる回答
  private static final KanoResponse ATTRACTIVE = new KanoResponse(LIKE, NEUTRAL);
  private static final KanoResponse ONE_DIMENSIONAL = new KanoResponse(LIKE, DISLIKE);
  private static final KanoResponse MUST_BE = new KanoResponse(EXPECT, DISLIKE);
  private static final KanoResponse INDIFFERENT = new KanoResponse(NEUTRAL, NEUTRAL);
  private static final KanoResponse REVERSE = new KanoResponse(DISLIKE, LIKE);
  private static final KanoResponse QUESTIONABLE = new KanoResponse(LIKE, LIKE);

  private KanoEvaluation createKanoEvaluation() {
    return KanoEvaluation.builder()
        .id(SnowflakeId.of(857L))
        .requestId(SnowflakeId.of(848L))
        .functionalQuestion("バックログをCSVで出力できたら、どう感じますか？")
        .nonFunctionalQuestion("バックログをCSVで出力できなかったら、どう感じますか？")
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .build();
  }

  @Test
  @DisplayName("回答を評価したとき、最頻の分類と回答数が設定され更新日時が評価日時になる")
  void shouldSetMostFrequentClassificationAndResponseCount() {
    KanoEvaluation kanoEvaluation = createKanoEvaluation();

    kanoEvaluation.evaluate(List.of(ATTRACTIVE, MUST_BE, ATTRACTIVE, INDIFFERENT), EVALUATED_AT);

    assertThat(kanoEvaluation.getClassification()).isEqualTo(KanoClassification.ATTRACTIVE);
    assertThat(kanoEvaluation.getResponseCount()).isEqualTo(4);
    assertThat(kanoEvaluation.getUpdatedAt()).isEqualTo(EVALUATED_AT);
    assertThat(kanoEvaluation.getCreatedAt()).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("最頻の分類が同数のとき、当たり前品質を一元品質より優先する")
  void shouldPreferMustBeOverOneDimensionalOnTie() {
    KanoEvaluation kanoEvaluation = createKanoEvaluation();

    kanoEvaluation.evaluate(List.of(ONE_DIMENSIONAL, MUST_BE), EVALUATED_AT);

    assertThat(kanoEvaluation.getClassification()).isEqualTo(KanoClassification.MUST_BE);
  }

  @Test
  @DisplayName("最頻の分類が同数のとき、一元品質を魅力的品質より優先する")
  void shouldPreferOneDimensionalOverAttractiveOnTie() {
    KanoEvaluation kanoEvaluation = createKanoEvaluation();

    kanoEvaluation.evaluate(List.of(ATTRACTIVE, ONE_DIMENSIONAL), EVALUATED_AT);

    assertThat(kanoEvaluation.getClassification()).isEqualTo(KanoClassification.ONE_DIMENSIONAL);
  }

  @Test
  @DisplayName("最頻の分類が同数のとき、魅力的品質を無関心品質より優先する")
  void shouldPreferAttractiveOverIndifferentOnTie() {
    KanoEvaluation kanoEvaluation = createKanoEvaluation();

    kanoEvaluation.evaluate(List.of(INDIFFERENT, ATTRACTIVE), EVALUATED_AT);

    assertThat(kanoEvaluation.getClassification()).isEqualTo(KanoClassification.ATTRACTIVE);
  }

  @Test
  @DisplayName("最頻の分類が同数のとき、無関心品質を逆品質より優先する")
  void shouldPreferIndifferentOverReverseOnTie() {
    KanoEvaluation kanoEvaluation = createKanoEvaluation();

    kanoEvaluation.evaluate(List.of(REVERSE, INDIFFERENT), EVALUATED_AT);

    assertThat(kanoEvaluation.getClassification()).isEqualTo(KanoClassification.INDIFFERENT);
  }

  @Test
  @DisplayName("逆品質が最頻のとき、逆品質に分類される")
  void shouldClassifyAsReverseWhenMostFrequent() {
    KanoEvaluation kanoEvaluation = createKanoEvaluation();

    kanoEvaluation.evaluate(List.of(REVERSE, REVERSE, MUST_BE), EVALUATED_AT);

    assertThat(kanoEvaluation.getClassification()).isEqualTo(KanoClassification.REVERSE);
  }

  @Test
  @DisplayName("矛盾回答は分類の集計から除くが、回答数には含める")
  void shouldExcludeQuestionableFromClassificationButCountIt() {
    KanoEvaluation kanoEvaluation = createKanoEvaluation();

    kanoEvaluation.evaluate(List.of(QUESTIONABLE, QUESTIONABLE, MUST_BE), EVALUATED_AT);

    assertThat(kanoEvaluation.getClassification()).isEqualTo(KanoClassification.MUST_BE);
    assertThat(kanoEvaluation.getResponseCount()).isEqualTo(3);
  }

  @Test
  @DisplayName("全回答が矛盾回答のとき、IllegalArgumentExceptionとなり評価されない")
  void shouldThrowWhenAllResponsesAreQuestionable() {
    KanoEvaluation kanoEvaluation = createKanoEvaluation();

    assertThatThrownBy(() -> kanoEvaluation.evaluate(List.of(QUESTIONABLE), EVALUATED_AT))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(kanoEvaluation.getClassification()).isNull();
    assertThat(kanoEvaluation.getResponseCount()).isNull();
    assertThat(kanoEvaluation.getUpdatedAt()).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("回答が空のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenResponsesAreEmpty() {
    KanoEvaluation kanoEvaluation = createKanoEvaluation();

    assertThatThrownBy(() -> kanoEvaluation.evaluate(List.of(), EVALUATED_AT))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("再評価したとき、回答数と分類が上書きされる")
  void shouldOverwriteOnReevaluation() {
    KanoEvaluation kanoEvaluation = createKanoEvaluation();
    kanoEvaluation.evaluate(List.of(ATTRACTIVE, ATTRACTIVE, ATTRACTIVE), EVALUATED_AT);
    LocalDateTime reevaluatedAt = EVALUATED_AT.plusDays(1);

    kanoEvaluation.evaluate(List.of(MUST_BE), reevaluatedAt);

    assertThat(kanoEvaluation.getClassification()).isEqualTo(KanoClassification.MUST_BE);
    assertThat(kanoEvaluation.getResponseCount()).isEqualTo(1);
    assertThat(kanoEvaluation.getUpdatedAt()).isEqualTo(reevaluatedAt);
  }
}
