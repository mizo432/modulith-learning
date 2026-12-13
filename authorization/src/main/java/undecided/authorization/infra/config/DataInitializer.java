package undecided.authorization.infra.config;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import undecided.authorization.domain.model.permission.Permission;
import undecided.authorization.domain.model.permission.PermissionRepository;
import undecided.authorization.domain.model.role.Role;
import undecided.authorization.domain.model.role.RoleRepository;
import undecided.authorization.domain.model.user.User;
import undecided.authorization.domain.model.user.UserRepository;
import undecided.authorization.domain.model.user.UserType;

/**
 * データ初期化
 *
 * <p>アプリケーション起動時に初期データを作成するクラスです。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

  private final UserRepository userRepository;
  private final RoleRepository roleRepository;
  private final PermissionRepository permissionRepository;
  private final PasswordEncoder passwordEncoder;

  // Issue #1252: 管理者の初期パスワードは環境変数から受け取る。未設定（空・空白）なら管理者を作らない
  // @Value で Spring がリフレクション経由で設定するため、生成直後の未初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  @Value("${auth.admin.initial-password:}")
  private String adminInitialPassword;

  @Override
  public void run(String... args) {
    // 既存のユーザーがある場合は初期化をスキップ
    if (userRepository.count() > 0) {
      return;
    }

    System.out.println("Initializing data...");

    // 権限の作成
    List<Permission> permissions = createPermissions();

    // ロールの作成
    List<Role> roles = createRoles(permissions);

    // ユーザーの作成
    createUsers(roles);

    System.out.println("Data initialization completed.");
  }

  private List<Permission> createPermissions() {
    List<Permission> permissions =
        Arrays.asList(
            Permission.builder().name("user:read").description("ユーザー情報の読み取り権限").build(),
            Permission.builder().name("user:write").description("ユーザー情報の書き込み権限").build(),
            Permission.builder().name("user:delete").description("ユーザー情報の削除権限").build(),
            Permission.builder().name("role:read").description("ロール情報の読み取り権限").build(),
            Permission.builder().name("role:write").description("ロール情報の書き込み権限").build(),
            Permission.builder().name("role:delete").description("ロール情報の削除権限").build());

    return permissionRepository.saveAll(permissions);
  }

  private List<Role> createRoles(List<Permission> permissions) {
    // 管理者ロール（すべての権限を持つ）
    Role adminRole = Role.builder().name("ROLE_ADMIN").description("管理者ロール").build();
    permissions.forEach(adminRole::addPermission);

    // ユーザーロール（読み取り権限のみ）
    Role userRole = Role.builder().name("ROLE_USER").description("一般ユーザーロール").build();
    permissions.stream()
        .filter(p -> p.getName().endsWith(":read"))
        .forEach(userRole::addPermission);

    return roleRepository.saveAll(Arrays.asList(adminRole, userRole));
  }

  private void createUsers(List<Role> roles) {
    // 引数からROLE_ADMINとROLE_USERを取得
    Role adminRole =
        roles.stream().filter(r -> "ROLE_ADMIN".equals(r.getName())).findFirst().orElseThrow();
    Role userRole =
        roles.stream().filter(r -> "ROLE_USER".equals(r.getName())).findFirst().orElseThrow();

    createAdminUser(adminRole);

    // ビジネスパートナー社員ユーザーを作成
    User bpEmployeeUser =
        User.builder()
            .username("partner_employee")
            .password(passwordEncoder.encode("password"))
            .email("partner_employee@example.com")
            .firstName("Partner")
            .lastName("Employee")
            .initials("PE")
            .enabled(true)
            .createdAt(LocalDateTime.now())
            .userType(UserType.BUSINESS_PARTNER_EMPLOYEE)
            .build();
    bpEmployeeUser.addRole(userRole);
    userRepository.save(bpEmployeeUser);

    // ビジネスパートナー（個人）ユーザーを作成
    User individualBpUser =
        User.builder()
            .username("individual_partner")
            .password(passwordEncoder.encode("password"))
            .email("individual_partner@example.com")
            .firstName("Individual")
            .lastName("Partner")
            .initials("IP")
            .enabled(true)
            .createdAt(LocalDateTime.now())
            .userType(UserType.INDIVIDUAL_BUSINESS_PARTNER)
            .build();
    individualBpUser.addRole(userRole);
    userRepository.save(individualBpUser);
  }

  /**
   * 管理者ユーザー（社員）を作成します。
   *
   * <p>Issue #1252: 空パスワード＋初回ログインの管理者は、未認証の第三者がパスワードを設定して乗っ取れるため作りません。
   * 初期パスワードを環境変数で受け取り、ハッシュ化して設定します。初期パスワードが未設定なら管理者を作りません。
   *
   * @param adminRole 管理者ロール
   */
  private void createAdminUser(Role adminRole) {
    if (adminInitialPassword.isBlank()) {
      log.warn(
          "auth.admin.initial-password（AUTH_ADMIN_INITIAL_PASSWORD）が未設定のため、admin ユーザーを作成しません。");
      return;
    }

    User adminUser =
        User.builder()
            .username("admin")
            .password(passwordEncoder.encode(adminInitialPassword))
            .email("admin@example.com")
            .firstName("Admin")
            .lastName("User")
            .initials("AU")
            .enabled(true)
            .createdAt(LocalDateTime.now())
            .userType(UserType.EMPLOYEE)
            .firstLogin(false)
            .build();
    adminUser.addRole(adminRole);
    userRepository.save(adminUser);
  }
}
