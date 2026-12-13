package undecided.authorization.domain.model.user;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.hibernate.proxy.HibernateProxy;
import org.jspecify.annotations.Nullable;
import undecided.authorization.domain.model.role.Role;
import undecided.authorization.infra.converter.EncryptedStringConverter;

/**
 * ユーザーエンティティ
 *
 * <p>システムのユーザーを表すエンティティクラスです。 ユーザー名、パスワード、メールアドレスなどの基本情報と、 ユーザーに割り当てられたロールのコレクションを持ちます。
 *
 * <p>ユーザーは以下の3種類のタイプに分類されます：
 *
 * <ul>
 *   <li>社員（EMPLOYEE）
 *   <li>ビジネスパートナー社員（BUSINESS_PARTNER_EMPLOYEE）
 *   <li>ビジネスパートナー（個人）（INDIVIDUAL_BUSINESS_PARTNER）
 * </ul>
 */
@Entity
@Table(name = "users")
@Getter
@Setter
@RequiredArgsConstructor
@Builder
@AllArgsConstructor
public class User {

  @ManyToMany(fetch = FetchType.EAGER)
  @JoinTable(
      name = "user_roles",
      joinColumns = @JoinColumn(name = "user_id"),
      inverseJoinColumns = @JoinColumn(name = "role_id"))
  private final Set<Role> roles = new HashSet<>();

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true)
  private String username;

  // Issue #1253: User を応答に直接返す経路（作成・更新など）でもパスワードハッシュを出さない
  @Column(nullable = false)
  @lombok.ToString.Exclude
  @JsonIgnore
  private String password;

  @Column(nullable = false, unique = true)
  private String email;

  @Column(name = "first_name")
  @Convert(converter = EncryptedStringConverter.class)
  @lombok.ToString.Exclude
  private @Nullable String firstName;

  @Column(name = "last_name")
  @Convert(converter = EncryptedStringConverter.class)
  @lombok.ToString.Exclude
  private @Nullable String lastName;

  @Column(name = "initials")
  private @Nullable String initials;

  @Column(nullable = false)
  private boolean enabled;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at")
  private @Nullable LocalDateTime updatedAt;

  @Column(name = "last_login_at")
  private @Nullable LocalDateTime lastLoginAt;

  @Column(name = "first_login", nullable = false)
  @Builder.Default
  private boolean firstLogin = false;

  /**
   * ユーザータイプを表す変数。
   *
   * <p>ユーザーの種類（社員、ビジネスパートナー社員、ビジネスパートナー（個人））を示します。 データベース上の "user_type" カラムに対応し、デフォルト値は
   * EMPLOYEE（社員）です。
   */
  @Enumerated(EnumType.STRING)
  @Column(name = "user_type", nullable = false)
  @Builder.Default
  private UserType userType = UserType.EMPLOYEE;

  /**
   * 従業員ID（SnowflakeId）。EMPLOYEEタイプのユーザーに設定され、それ以外はnull。
   * 内部保持はLong型。JSONシリアライズは行わない。
   */
  @Column(name = "employee_id")
  @JsonIgnore
  private @Nullable Long employeeId;

  /**
   * 従業員IDを文字列として返す。
   * SnowflakeIdはJavaScriptの安全整数を超える可能性があるため、JSONでは文字列としてシリアライズする。
   *
   * @return 従業員IDの文字列表現（nullの場合はnull）
   */
  @JsonProperty("employeeId")
  public @Nullable String getEmployeeIdAsString() {
    return employeeId != null ? String.valueOf(employeeId) : null;
  }

  /**
   * ユーザーにロールを追加します。
   *
   * @param role 追加するロール
   */
  public void addRole(Role role) {
    this.roles.add(role);
  }

  /**
   * ユーザーからロールを削除します。
   *
   * @param role 削除するロール
   */
  public void removeRole(Role role) {
    this.roles.remove(role);
  }

  /**
   * ユーザーが特定のロールを持っているかチェックします。
   *
   * @param roleName チェックするロール名
   * @return ロールを持っている場合はtrue、そうでない場合はfalse
   */
  public boolean hasRole(String roleName) {
    return this.roles.stream().anyMatch(role -> role.getName().equals(roleName));
  }

  /**
   * ユーザーが特定の権限を持っているかチェックします。
   *
   * @param permissionName チェックする権限名
   * @return 権限を持っている場合はtrue、そうでない場合はfalse
   */
  public boolean hasPermission(String permissionName) {
    return this.roles.stream()
        .flatMap(role -> role.getPermissions().stream())
        .anyMatch(permission -> permission.getName().equals(permissionName));
  }

  /**
   * 初回ログインかどうかを確認します。
   *
   * @return 初回ログインの場合はtrue、そうでない場合はfalse
   */
  public boolean isFirstLogin() {
    return this.firstLogin;
  }

  /** 初回ログインを完了としてマークします。 */
  public void setFirstLoginComplete() {
    this.firstLogin = false;
  }

  /**
   * ユーザーの文字列表現を返します。
   * 機微な情報（氏名）はマスクされます。
   *
   * @return マスクされたユーザー情報
   */
  @Override
  public String toString() {
    return "User{" +
        "id=" + id +
        ", username='" + username + '\'' +
        ", email='" + maskEmail(email) + '\'' +
        ", firstName='" + maskName(firstName) + '\'' +
        ", lastName='" + maskName(lastName) + '\'' +
        ", initials='" + initials + '\'' +
        ", enabled=" + enabled +
        ", userType=" + userType +
        ", firstLogin=" + firstLogin +
        ", createdAt=" + createdAt +
        ", updatedAt=" + updatedAt +
        ", lastLoginAt=" + lastLoginAt +
        '}';
  }

  private static @Nullable String maskName(@Nullable String name) {
    if (name == null || name.length() <= 1) {
      return name;
    }
    return name.charAt(0) + "*";
  }

  private static @Nullable String maskEmail(@Nullable String email) {
    if (email == null || email.isEmpty()) {
      return email;
    }
    int atIndex = email.indexOf('@');
    if (atIndex <= 0) {
      return email;
    }
    return email.charAt(0) + "***" + email.substring(atIndex);
  }

  @Override
  public final boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null) {
      return false;
    }
    Class<?> oEffectiveClass =
        o instanceof HibernateProxy
            ? ((HibernateProxy) o).getHibernateLazyInitializer().getPersistentClass()
            : o.getClass();
    Class<?> thisEffectiveClass =
        this instanceof HibernateProxy
            ? ((HibernateProxy) this).getHibernateLazyInitializer().getPersistentClass()
            : this.getClass();
    if (thisEffectiveClass != oEffectiveClass) {
      return false;
    }
    User user = (User) o;
    return getId() != null && Objects.equals(getId(), user.getId());
  }

  @Override
  public final int hashCode() {
    return this instanceof HibernateProxy
        ? ((HibernateProxy) this).getHibernateLazyInitializer().getPersistentClass().hashCode()
        : getClass().hashCode();
  }
}
