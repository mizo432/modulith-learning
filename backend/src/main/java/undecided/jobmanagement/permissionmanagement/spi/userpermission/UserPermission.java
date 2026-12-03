package undecided.jobmanagement.permissionmanagement.spi.userpermission;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

import java.time.LocalDateTime;

@Entity
@Table(name = "user_permission", schema = "job_management")
// JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Getter
@Setter
public class UserPermission {

  @Id
  private SnowflakeId id;

  @Column(name = "user_id", nullable = false, length = 50, unique = true)
  private String userId;

  @Enumerated(EnumType.STRING)
  @Column(name = "role", nullable = false, length = 20)
  private Role role;

  @Column(name = "company_code", length = 20)
  private @Nullable String companyCode;

  @Column(name = "store_code", length = 20)
  private @Nullable String storeCode;

  @Column(name = "is_active", nullable = false)
  private Boolean isActive = true;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "created_by", length = 50)
  private @Nullable String createdBy;
}
