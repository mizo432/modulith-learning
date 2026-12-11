package undecided.agiloom.outcomeAdaptation.spi;

/**
 * Review 参加者の役割を表す区分値（INF-SR-02、UC-SR-003 基本フロー3）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、保存するのはコード値のみで、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum ReviewParticipantRole {
  PRODUCT_OWNER("プロダクトオーナー"),
  SCRUM_MASTER("スクラムマスター"),
  DEVELOPER("開発者"),
  STAKEHOLDER("ステークホルダー");

  private final String label;

  ReviewParticipantRole(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。保存や分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
