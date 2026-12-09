package undecided.agiloom.productDiscovery.spi;

/**
 * Kano質問票への 1 回答（機能的質問への回答と非機能的質問への回答の対、UC-DIS-023）。
 *
 * @param functionalAnswer 機能的質問（機能がある場合）への回答
 * @param nonFunctionalAnswer 非機能的質問（機能がない場合）への回答
 */
public record KanoResponse(KanoAnswer functionalAnswer, KanoAnswer nonFunctionalAnswer) {

  public KanoResponse {
    // 回答は必須（UC-DIS-023 制約 1）
    if (functionalAnswer == null) {
      throw new IllegalArgumentException("KanoResponse functionalAnswer must not be null");
    }
    if (nonFunctionalAnswer == null) {
      throw new IllegalArgumentException("KanoResponse nonFunctionalAnswer must not be null");
    }
  }
}
