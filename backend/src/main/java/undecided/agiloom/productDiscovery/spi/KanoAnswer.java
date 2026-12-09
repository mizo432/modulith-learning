package undecided.agiloom.productDiscovery.spi;

/**
 * Kano質問票への回答の選択肢（UC-DIS-023 制約 2「所定の選択肢」）。
 *
 * <p>Kano モデル標準の 5 段階回答です。機能的質問・非機能的質問のそれぞれに対して 1 つ選びます。
 */
public enum KanoAnswer {
  /** 好き（気に入る）。 */
  LIKE,
  /** 当然（そうあって当たり前）。 */
  EXPECT,
  /** 何とも感じない。 */
  NEUTRAL,
  /** 仕方ない（受け入れられる）。 */
  TOLERATE,
  /** 嫌だ。 */
  DISLIKE
}
