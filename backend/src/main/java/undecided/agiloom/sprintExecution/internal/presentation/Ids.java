package undecided.agiloom.sprintExecution.internal.presentation;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * JSON・パスで文字列として受け取った ID を {@link SnowflakeId} に変換する。
 *
 * <p>String→SnowflakeId の変換器は登録されていないため、各コントローラは文字列で受けてここで変換する。
 * 数値でない場合は {@link NumberFormatException}（{@link IllegalArgumentException} のサブクラス）を投げ、
 * 各例外ハンドラが 400 に変換する。
 */
final class Ids {

  private Ids() {}

  static SnowflakeId of(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
