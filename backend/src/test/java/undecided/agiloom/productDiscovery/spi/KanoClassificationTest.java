package undecided.agiloom.productDiscovery.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("small")
@DisplayName("KanoClassificationのテスト")
class KanoClassificationTest {

  @ParameterizedTest(name = "機能的回答 {0} × 非機能的回答 {1} は {2}")
  @CsvSource({
    "LIKE, LIKE, QUESTIONABLE",
    "LIKE, EXPECT, ATTRACTIVE",
    "LIKE, NEUTRAL, ATTRACTIVE",
    "LIKE, TOLERATE, ATTRACTIVE",
    "LIKE, DISLIKE, ONE_DIMENSIONAL",
    "EXPECT, LIKE, REVERSE",
    "EXPECT, EXPECT, INDIFFERENT",
    "EXPECT, NEUTRAL, INDIFFERENT",
    "EXPECT, TOLERATE, INDIFFERENT",
    "EXPECT, DISLIKE, MUST_BE",
    "NEUTRAL, LIKE, REVERSE",
    "NEUTRAL, EXPECT, INDIFFERENT",
    "NEUTRAL, NEUTRAL, INDIFFERENT",
    "NEUTRAL, TOLERATE, INDIFFERENT",
    "NEUTRAL, DISLIKE, MUST_BE",
    "TOLERATE, LIKE, REVERSE",
    "TOLERATE, EXPECT, INDIFFERENT",
    "TOLERATE, NEUTRAL, INDIFFERENT",
    "TOLERATE, TOLERATE, INDIFFERENT",
    "TOLERATE, DISLIKE, MUST_BE",
    "DISLIKE, LIKE, REVERSE",
    "DISLIKE, EXPECT, REVERSE",
    "DISLIKE, NEUTRAL, REVERSE",
    "DISLIKE, TOLERATE, REVERSE",
    "DISLIKE, DISLIKE, QUESTIONABLE"
  })
  @DisplayName("Kano評価表に従って回答の対を分類し、矛盾回答は分類しない")
  void shouldClassifyByKanoEvaluationTable(
      KanoAnswer functionalAnswer, KanoAnswer nonFunctionalAnswer, String expected) {
    if ("QUESTIONABLE".equals(expected)) {
      assertThat(KanoClassification.classify(functionalAnswer, nonFunctionalAnswer)).isEmpty();
    } else {
      assertThat(KanoClassification.classify(functionalAnswer, nonFunctionalAnswer))
          .contains(KanoClassification.valueOf(expected));
    }
  }
}
