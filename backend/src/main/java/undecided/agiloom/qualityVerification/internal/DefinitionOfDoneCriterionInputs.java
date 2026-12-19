package undecided.agiloom.qualityVerification.internal;

import java.util.List;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneCriterion;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** 完成基準の項目の入力（内容の文字列）を、Definition of Done の項目にする。定義（UC-QL-001）と更新（UC-QL-002）で同じ変換を使う。 */
final class DefinitionOfDoneCriterionInputs {

  private DefinitionOfDoneCriterionInputs() {}

  /**
   * 入力の項目を、それぞれ Snowflake ID を採番して入力の順に完成基準の項目にする。
   *
   * @throws IllegalArgumentException 内容が空白だけの場合、または最大文字数を超える場合
   */
  static List<DefinitionOfDoneCriterion> toCriteria(
      List<String> contents, SnowflakeIdGenerator snowflakeIdGenerator) {
    return contents.stream()
        .map(content -> DefinitionOfDoneCriterion.define(snowflakeIdGenerator.nextIdValue(), content))
        .toList();
  }
}
