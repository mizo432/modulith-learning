package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("Review参加者（INF-SR-02）と attendees 列（JSON）との変換の単体テスト（UC-SR-003）")
class ReviewParticipantTest {

  private static final LocalDateTime REGISTERED_AT = LocalDateTime.of(2026, 12, 11, 15, 0, 30);

  private final ReviewParticipant.ReviewParticipantListConverter converter =
      new ReviewParticipant.ReviewParticipantListConverter();

  private static ReviewParticipant productOwner() {
    return ReviewParticipant.create(
        SnowflakeId.of(9001L),
        SnowflakeId.of(8001L),
        "山田 太郎",
        ReviewParticipantRole.PRODUCT_OWNER,
        REGISTERED_AT);
  }

  /** 従業員として選択せず、新規に入力したステークホルダー（代替フロー2b）。 */
  private static ReviewParticipant newStakeholder() {
    return ReviewParticipant.create(
        SnowflakeId.of(9002L), null, "顧客 花子", ReviewParticipantRole.STAKEHOLDER, REGISTERED_AT);
  }

  @Test
  @DisplayName("参加者名の最大文字数は100（項目辞書の氏名 VARCHAR(100) に合わせた設計判断）")
  void nameMaxLengthIs100() {
    assertThat(ReviewParticipant.NAME_MAX_LENGTH).isEqualTo(100);
  }

  @Test
  @DisplayName("役割はPO・SM・開発者・ステークホルダーの4つ（UC-SR-003 基本フロー3）")
  void rolesAreTheFourDefinedInUseCase() {
    assertThat(ReviewParticipantRole.values())
        .containsExactlyInAnyOrder(
            ReviewParticipantRole.PRODUCT_OWNER,
            ReviewParticipantRole.SCRUM_MASTER,
            ReviewParticipantRole.DEVELOPER,
            ReviewParticipantRole.STAKEHOLDER);
  }

  @Test
  @DisplayName("参加者のリストをJSONにして読み戻したとき、ID・従業員ID・名前・役割・登録日時が同じ値で復元される")
  void shouldRoundTripParticipants() {
    String json = converter.convertToDatabaseColumn(List.of(productOwner(), newStakeholder()));

    List<ReviewParticipant> restored = converter.convertToEntityAttribute(json);

    assertThat(restored).containsExactly(productOwner(), newStakeholder());
    assertThat(restored.get(1).employeeId()).isNull();
  }

  @Test
  @DisplayName("JSONには役割をコード値で保存し、表示ラベルを保存しない（ADR-003）")
  void shouldStoreRoleAsCode() {
    String json = converter.convertToDatabaseColumn(List.of(productOwner()));

    assertThat(JsonPath.<String>read(json, "$[0].role")).isEqualTo("PRODUCT_OWNER");
    assertThat(json).doesNotContain(ReviewParticipantRole.PRODUCT_OWNER.label());
  }

  @Test
  @DisplayName("JSONにはIDと従業員IDを数値で保存する")
  void shouldStoreIdsAsNumbers() {
    String json = converter.convertToDatabaseColumn(List.of(productOwner()));

    assertThat(JsonPath.<Number>read(json, "$[0].id").longValue()).isEqualTo(9001L);
    assertThat(JsonPath.<Number>read(json, "$[0].employeeId").longValue()).isEqualTo(8001L);
    assertThat(JsonPath.<String>read(json, "$[0].name")).isEqualTo("山田 太郎");
  }

  @ParameterizedTest(name = "attendees が [{0}] のとき")
  @NullAndEmptySource
  @DisplayName("attendees が NULL または空文字のとき、参加者なし（空のリスト）として読み込む（参加者未登録の既存行）")
  void shouldReadNullOrEmptyAsNoParticipants(String column) {
    assertThat(converter.convertToEntityAttribute(column)).isEmpty();
  }

  @Test
  @DisplayName("attendees が壊れたJSONのとき、空のリストにせず例外にする（400・409 に変換される例外にはしない）")
  void shouldFailOnMalformedJson() {
    assertThatThrownBy(() -> converter.convertToEntityAttribute("{not json"))
        .isNotInstanceOf(IllegalArgumentException.class)
        .isNotInstanceOf(IllegalStateException.class);
  }
}
