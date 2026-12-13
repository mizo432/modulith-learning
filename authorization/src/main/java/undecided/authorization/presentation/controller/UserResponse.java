package undecided.authorization.presentation.controller;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.authorization.domain.model.role.Role;
import undecided.authorization.domain.model.user.User;
import undecided.authorization.domain.model.user.UserType;

/**
 * ユーザー参照レスポンスDTO
 *
 * <p>Issue #1253: ユーザー参照 API の応答にパスワード（ハッシュ）を含めないため、User エンティティを直接返さずにこの DTO
 * へ変換して返します。項目名は従来のエンティティの JSON に合わせ、roles はロール名の一覧で返します。
 *
 * @param id ユーザーID
 * @param username ユーザー名
 * @param email メールアドレス
 * @param firstName 名前
 * @param lastName 姓
 * @param initials イニシャル
 * @param enabled 有効フラグ
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 * @param lastLoginAt 最終ログイン日時
 * @param firstLogin 初回ログインかどうか
 * @param userType ユーザータイプ
 * @param employeeId 従業員ID（SnowflakeId）。JavaScript の数値精度を超えるため文字列で返す
 * @param roles ロール名の一覧
 */
public record UserResponse(
    Long id,
    String username,
    String email,
    @Nullable String firstName,
    @Nullable String lastName,
    @Nullable String initials,
    boolean enabled,
    LocalDateTime createdAt,
    @Nullable LocalDateTime updatedAt,
    @Nullable LocalDateTime lastLoginAt,
    boolean firstLogin,
    UserType userType,
    @Nullable String employeeId,
    List<String> roles) {

  /**
   * User エンティティから、パスワードを除いたレスポンスを作成します。
   *
   * @param user ユーザー
   * @return ユーザー参照レスポンス
   */
  public static UserResponse from(User user) {
    return new UserResponse(
        user.getId(),
        user.getUsername(),
        user.getEmail(),
        user.getFirstName(),
        user.getLastName(),
        user.getInitials(),
        user.isEnabled(),
        user.getCreatedAt(),
        user.getUpdatedAt(),
        user.getLastLoginAt(),
        user.isFirstLogin(),
        user.getUserType(),
        user.getEmployeeIdAsString(),
        user.getRoles().stream().map(Role::getName).toList());
  }
}
