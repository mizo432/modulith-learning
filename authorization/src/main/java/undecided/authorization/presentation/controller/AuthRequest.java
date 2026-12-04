package undecided.authorization.presentation.controller;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 認証リクエストDTO
 *
 * <p>ユーザー認証リクエストのデータを保持するDTOクラスです。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
public class AuthRequest {

  private String username;
  private String password;
}
