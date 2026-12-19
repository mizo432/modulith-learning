package undecided.agiloom.qualityVerification.internal;

import java.time.LocalDateTime;
import java.util.List;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneCriterion;

/**
 * Definition of Done（INF-QL-01）の API の応答。ID は JavaScript の Number 精度対策のため文字列で返す。完成基準の項目は入力の順で返す。
 *
 * @param id DoD の ID
 * @param scrumTeamId DoD を定義したスクラムチームの ID
 * @param title タイトル
 * @param criteria 完成基準の項目の内容（入力の順）
 * @param createdBy 定義者（従業員の ID）
 * @param createdAt 定義日時
 * @param updatedAt 更新日時
 */
record DefinitionOfDoneResponse(
    String id,
    String scrumTeamId,
    String title,
    List<String> criteria,
    String createdBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static DefinitionOfDoneResponse from(DefinitionOfDone definition) {
    return new DefinitionOfDoneResponse(
        ResponseIds.of(definition.getId()),
        ResponseIds.of(definition.getScrumTeamId()),
        definition.getTitle(),
        definition.getCriteria().stream().map(DefinitionOfDoneCriterion::getContent).toList(),
        ResponseIds.of(definition.getCreatedBy()),
        definition.getCreatedAt(),
        definition.getUpdatedAt());
  }
}
