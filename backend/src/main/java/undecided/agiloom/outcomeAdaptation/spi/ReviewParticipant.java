package undecided.agiloom.outcomeAdaptation.spi;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import jakarta.persistence.PersistenceException;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Review 参加者（INF-SR-02、UC-SR-003）。
 *
 * <p>Sprint Review の {@code attendees} 列（JSON）に、参加者のリストとして保存する（物理データモデル）。
 * 既存の従業員を選択した参加者は従業員 ID を持ち（代替フロー2a）、新規に入力した参加者は持たない（代替フロー2b）。
 *
 * @param id 参加者の ID（Snowflake ID）
 * @param employeeId 選択した従業員の ID（新規に入力した参加者は null）
 * @param name 参加者名
 * @param role 役割
 * @param registeredAt 登録日時
 */
public record ReviewParticipant(
    SnowflakeId id,
    @Nullable SnowflakeId employeeId,
    String name,
    ReviewParticipantRole role,
    LocalDateTime registeredAt) {

  /** 参加者名の最大文字数（項目辞書の氏名 VARCHAR(100) に合わせた設計判断、ADR-002）。 */
  public static final int NAME_MAX_LENGTH = 100;

  public ReviewParticipant {
    Objects.requireNonNull(id);
    Objects.requireNonNull(name);
    Objects.requireNonNull(role);
    Objects.requireNonNull(registeredAt);
  }

  /**
   * Review 参加者を作成する。
   *
   * @param id 参加者の ID
   * @param employeeId 選択した従業員の ID（新規に入力した参加者は null）
   * @param name 参加者名
   * @param role 役割
   * @param registeredAt 登録日時
   * @return Review 参加者
   */
  public static ReviewParticipant create(
      SnowflakeId id,
      @Nullable SnowflakeId employeeId,
      String name,
      ReviewParticipantRole role,
      LocalDateTime registeredAt) {
    return new ReviewParticipant(id, employeeId, name, role, registeredAt);
  }

  /**
   * Review 参加者のリストと {@code attendees} 列（JSON）とを相互に変換する。
   *
   * <p>ID・従業員 ID は数値、役割はコード値、登録日時は ISO 形式の文字列で保存する。列が NULL・空白なら参加者なし
   * として読み、参加者がいなければ NULL を書く（参加者を登録していない行の値を変えない）。壊れた JSON は
   * {@link PersistenceException} とし、入力エラー（400）や状態不整合（409）に変換される例外にはしない。
   */
  @Converter
  public static class ReviewParticipantListConverter
      implements AttributeConverter<List<ReviewParticipant>, String> {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    public @Nullable String convertToDatabaseColumn(@Nullable List<ReviewParticipant> attribute) {
      if (attribute == null || attribute.isEmpty()) {
        return null;
      }
      ArrayNode array = OBJECT_MAPPER.createArrayNode();
      for (ReviewParticipant participant : attribute) {
        ObjectNode node = array.addObject();
        node.put("id", participant.id().value());
        SnowflakeId employeeId = participant.employeeId();
        if (employeeId == null) {
          node.putNull("employeeId");
        } else {
          node.put("employeeId", employeeId.value());
        }
        node.put("name", participant.name());
        node.put("role", participant.role().name());
        node.put("registeredAt", participant.registeredAt().toString());
      }
      try {
        return OBJECT_MAPPER.writeValueAsString(array);
      } catch (JsonProcessingException e) {
        throw new PersistenceException("Failed to write Sprint Review attendees", e);
      }
    }

    @Override
    public List<ReviewParticipant> convertToEntityAttribute(@Nullable String dbData) {
      if (dbData == null || dbData.isBlank()) {
        return List.of();
      }
      JsonNode array;
      try {
        array = OBJECT_MAPPER.readTree(dbData);
      } catch (JsonProcessingException e) {
        throw new PersistenceException("Sprint Review attendees is not valid JSON", e);
      }
      if (!array.isArray()) {
        throw new PersistenceException("Sprint Review attendees must be a JSON array");
      }
      List<ReviewParticipant> participants = new ArrayList<>();
      for (JsonNode node : array) {
        participants.add(read(node));
      }
      return List.copyOf(participants);
    }

    private static ReviewParticipant read(JsonNode node) {
      try {
        JsonNode employeeId = node.path("employeeId");
        return new ReviewParticipant(
            SnowflakeId.of(requireField(node, "id").asLong()),
            employeeId.isNull() || employeeId.isMissingNode()
                ? null
                : SnowflakeId.of(employeeId.asLong()),
            requireField(node, "name").asText(),
            ReviewParticipantRole.valueOf(requireField(node, "role").asText()),
            LocalDateTime.parse(requireField(node, "registeredAt").asText()));
      } catch (IllegalArgumentException | DateTimeParseException e) {
        throw new PersistenceException("Sprint Review attendees has an invalid participant", e);
      }
    }

    private static JsonNode requireField(JsonNode node, String field) {
      JsonNode value = node.get(field);
      if (value == null || value.isNull()) {
        throw new PersistenceException("Sprint Review attendees is missing field: " + field);
      }
      return value;
    }
  }
}
