package undecided.agiloom.productDiscovery.spi;

import static undecided.agiloom.productDiscovery.spi.KanoAnswer.DISLIKE;
import static undecided.agiloom.productDiscovery.spi.KanoAnswer.LIKE;

import java.util.Optional;

/**
 * Kano分類（当たり前品質／一元品質／魅力的品質／無関心品質／逆品質、INF-DIS-14・項目辞書 2.8）。
 *
 * <p>定数の宣言順は、最頻の分類が同数のときの優先順（Kano の推奨 M &gt; O &gt; A &gt; I に R を加えたもの）を兼ねます。
 */
public enum KanoClassification {
  MUST_BE,
  ONE_DIMENSIONAL,
  ATTRACTIVE,
  INDIFFERENT,
  REVERSE;

  /**
   * Kano 評価表に従って 1 回答を分類します（UC-DIS-023）。
   *
   * @param functionalAnswer 機能的質問への回答
   * @param nonFunctionalAnswer 非機能的質問への回答
   * @return 分類。矛盾回答（Questionable：好き×好き、嫌だ×嫌だ）の場合は空
   */
  public static Optional<KanoClassification> classify(
      KanoAnswer functionalAnswer, KanoAnswer nonFunctionalAnswer) {
    if (functionalAnswer == LIKE) {
      return switch (nonFunctionalAnswer) {
        case LIKE -> Optional.empty();
        case DISLIKE -> Optional.of(ONE_DIMENSIONAL);
        case EXPECT, NEUTRAL, TOLERATE -> Optional.of(ATTRACTIVE);
      };
    }
    if (functionalAnswer == DISLIKE) {
      return nonFunctionalAnswer == DISLIKE ? Optional.empty() : Optional.of(REVERSE);
    }
    // 機能的回答が 当然／何とも感じない／仕方ない の場合
    return switch (nonFunctionalAnswer) {
      case LIKE -> Optional.of(REVERSE);
      case DISLIKE -> Optional.of(MUST_BE);
      case EXPECT, NEUTRAL, TOLERATE -> Optional.of(INDIFFERENT);
    };
  }
}
