package undecided.agiloom.qualityVerification.internal;

import java.util.Objects;
import undecided.supporting.snowflake.SnowflakeId;

/** API の応答で返す ID を文字列にする（JavaScript の Number 精度対策）。 */
final class ResponseIds {

  private ResponseIds() {}

  static String of(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }
}
