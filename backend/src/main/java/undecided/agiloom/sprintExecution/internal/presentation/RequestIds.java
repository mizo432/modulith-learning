package undecided.agiloom.sprintExecution.internal.presentation;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * API で文字列として受け取った ID を {@link SnowflakeId} に変換する。
 *
 * <p>String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する。数値でなければ
 * {@link NumberFormatException}（{@link IllegalArgumentException} のサブクラス）となり、400 に変換される。
 */
final class RequestIds {

  private RequestIds() {}

  static SnowflakeId of(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
