package undecided.authorization.presentation.controller;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 認証レスポンスDTO
 *
 * <p>ユーザー認証レスポンスのデータを保持するDTOクラスです。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {

  private boolean success;
  private @Nullable String username;
  private @Nullable String message;
  private boolean firstLogin;

  /**
   * 従業員ID（SnowflakeId）。JSONでは文字列として返す。
   * null可。EMPLOYEE以外や未設定の場合はnull。
   */
  private @Nullable String employeeId;
}
