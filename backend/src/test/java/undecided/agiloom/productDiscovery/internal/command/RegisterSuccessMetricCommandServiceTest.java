package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.productDiscovery.internal.ProductGoalRepository;
import undecided.agiloom.productDiscovery.internal.SuccessMetricRepository;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.agiloom.productDiscovery.spi.SuccessMetricRegistered;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("RegisterSuccessMetricCommandServiceのテスト")
class RegisterSuccessMetricCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 9, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SuccessMetricRepository successMetricRepository;
  @Mock private ProductGoalRepository productGoalRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RegisterSuccessMetricCommandService service;
  private SnowflakeId successMetricId;
  private SnowflakeId productGoalId;

  @BeforeEach
  void setUp() {
    successMetricId = SnowflakeId.of(855L);
    productGoalId = SnowflakeId.of(804L);
    service =
        new RegisterSuccessMetricCommandService(
            successMetricRepository,
            productGoalRepository,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private RegisterSuccessMetricCommand.RegisterSuccessMetricCommandBuilder validCommand() {
    return RegisterSuccessMetricCommand.builder()
        .productGoalId(productGoalId)
        .name("週次アクティブユーザー数")
        .definition("1週間に1回以上ログインしたユーザーの数");
  }

  private RegisterSuccessMetricCommand fullCommand() {
    return validCommand()
        .unit("人")
        .baseline(new BigDecimal("120.5"))
        .targetValue(new BigDecimal("300"))
        .dataSource("アクセスログ")
        .updateFrequency("WEEKLY")
        .build();
  }

  private void stubSave() {
    when(productGoalRepository.existsById(productGoalId)).thenReturn(true);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(successMetricId);
    when(successMetricRepository.save(any(SuccessMetric.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private SuccessMetric capturedSaved() {
    ArgumentCaptor<SuccessMetric> captor = ArgumentCaptor.forClass(SuccessMetric.class);
    verify(successMetricRepository).save(captor.capture());
    return captor.getValue();
  }

  private void assertRejected(RegisterSuccessMetricCommand command) {
    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(successMetricRepository, eventPublisher);
  }

  @Test
  @DisplayName("成功指標を登録したとき、全項目が保存されIDが返る")
  void shouldSaveSuccessMetricWithAllFields() {
    stubSave();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(successMetricId);
    SuccessMetric saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(successMetricId);
    assertThat(saved.getProductGoalId()).isEqualTo(productGoalId);
    assertThat(saved.getName()).isEqualTo("週次アクティブユーザー数");
    assertThat(saved.getDefinition()).isEqualTo("1週間に1回以上ログインしたユーザーの数");
    assertThat(saved.getUnit()).isEqualTo("人");
    assertThat(saved.getBaseline()).isEqualByComparingTo("120.5");
    assertThat(saved.getTargetValue()).isEqualByComparingTo("300");
    assertThat(saved.getDataSource()).isEqualTo("アクセスログ");
    assertThat(saved.getUpdateFrequency()).isEqualTo("WEEKLY");
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("任意項目を省略したとき、nullで保存される")
  void shouldSaveWithoutOptionalFields() {
    stubSave();

    service.execute(validCommand().build());

    SuccessMetric saved = capturedSaved();
    assertThat(saved.getUnit()).isNull();
    assertThat(saved.getBaseline()).isNull();
    assertThat(saved.getTargetValue()).isNull();
    assertThat(saved.getDataSource()).isNull();
    assertThat(saved.getUpdateFrequency()).isNull();
  }

  @Test
  @DisplayName("任意の文字列項目が空白のとき、nullとして保存される")
  void shouldSaveBlankOptionalTextsAsNull() {
    stubSave();

    service.execute(validCommand().unit(" ").dataSource("  ").updateFrequency("").build());

    SuccessMetric saved = capturedSaved();
    assertThat(saved.getUnit()).isNull();
    assertThat(saved.getDataSource()).isNull();
    assertThat(saved.getUpdateFrequency()).isNull();
  }

  @Test
  @DisplayName("成功指標を登録したとき、SuccessMetricRegisteredイベントが発行される")
  void shouldPublishSuccessMetricRegisteredEvent() {
    stubSave();

    service.execute(fullCommand());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            SuccessMetricRegistered.class,
            event -> {
              assertThat(event.successMetricId()).isEqualTo(successMetricId);
              assertThat(event.productGoalId()).isEqualTo(productGoalId);
              assertThat(event.name()).isEqualTo("週次アクティブユーザー数");
              assertThat(event.definition()).isEqualTo("1週間に1回以上ログインしたユーザーの数");
              assertThat(event.unit()).isEqualTo("人");
              assertThat(event.baseline()).isEqualByComparingTo("120.5");
              assertThat(event.targetValue()).isEqualByComparingTo("300");
              assertThat(event.dataSource()).isEqualTo("アクセスログ");
              assertThat(event.updateFrequency()).isEqualTo("WEEKLY");
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("Product Goalが存在しないとき、EntityNotFoundExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenProductGoalNotFound() {
    when(productGoalRepository.existsById(productGoalId)).thenReturn(false);
    RegisterSuccessMetricCommand command = fullCommand();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(successMetricRepository, eventPublisher);
  }

  @Test
  @DisplayName("Product Goal IDがnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenProductGoalIdIsNull() {
    // Lombok の @NonNull により builder では null を渡せないため、引数なしコンストラクタで組み立てる
    RegisterSuccessMetricCommand command = new RegisterSuccessMetricCommand();
    command.setName("週次アクティブユーザー数");
    command.setDefinition("定義");

    assertRejected(command);
    verifyNoInteractions(productGoalRepository);
  }

  @Test
  @DisplayName("指標名が空白のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenNameIsBlank() {
    assertRejected(validCommand().name(" ").build());
  }

  @Test
  @DisplayName("指標名がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenNameIsNull() {
    RegisterSuccessMetricCommand command = new RegisterSuccessMetricCommand();
    command.setProductGoalId(productGoalId);
    command.setDefinition("定義");

    assertRejected(command);
  }

  @Test
  @DisplayName("定義が空白のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenDefinitionIsBlank() {
    assertRejected(validCommand().definition("  ").build());
  }

  @Test
  @DisplayName("定義がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenDefinitionIsNull() {
    RegisterSuccessMetricCommand command = new RegisterSuccessMetricCommand();
    command.setProductGoalId(productGoalId);
    command.setName("週次アクティブユーザー数");

    assertRejected(command);
  }

  @Test
  @DisplayName("指標名がちょうど100文字のとき、登録できる")
  void shouldAcceptNameAtMaxLength() {
    stubSave();

    service.execute(validCommand().name("あ".repeat(SuccessMetric.NAME_MAX_LENGTH)).build());

    assertThat(capturedSaved().getName()).hasSize(100);
  }

  @Test
  @DisplayName("指標名が100文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenNameTooLong() {
    assertRejected(validCommand().name("あ".repeat(SuccessMetric.NAME_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("単位がちょうど20文字のとき、登録できる")
  void shouldAcceptUnitAtMaxLength() {
    stubSave();

    service.execute(validCommand().unit("あ".repeat(SuccessMetric.UNIT_MAX_LENGTH)).build());

    assertThat(capturedSaved().getUnit()).hasSize(20);
  }

  @Test
  @DisplayName("単位が20文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenUnitTooLong() {
    assertRejected(validCommand().unit("あ".repeat(SuccessMetric.UNIT_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("データ元がちょうど200文字のとき、登録できる")
  void shouldAcceptDataSourceAtMaxLength() {
    stubSave();

    service.execute(
        validCommand().dataSource("あ".repeat(SuccessMetric.DATA_SOURCE_MAX_LENGTH)).build());

    assertThat(capturedSaved().getDataSource()).hasSize(200);
  }

  @Test
  @DisplayName("データ元が200文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenDataSourceTooLong() {
    assertRejected(
        validCommand().dataSource("あ".repeat(SuccessMetric.DATA_SOURCE_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("更新頻度がちょうど50文字のとき、登録できる")
  void shouldAcceptUpdateFrequencyAtMaxLength() {
    stubSave();

    service.execute(
        validCommand().updateFrequency("A".repeat(SuccessMetric.CATEGORY_CODE_MAX_LENGTH)).build());

    assertThat(capturedSaved().getUpdateFrequency()).hasSize(50);
  }

  @Test
  @DisplayName("更新頻度が50文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenUpdateFrequencyTooLong() {
    assertRejected(
        validCommand()
            .updateFrequency("A".repeat(SuccessMetric.CATEGORY_CODE_MAX_LENGTH + 1))
            .build());
  }

  @Test
  @DisplayName("更新頻度がコード形式でないとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenUpdateFrequencyIsNotCode() {
    assertRejected(validCommand().updateFrequency("週次").build());
  }

  @Test
  @DisplayName("基準値・目標値が整数部16桁・小数部4桁のとき、登録できる")
  void shouldAcceptMetricValuesAtMaxDigits() {
    stubSave();
    BigDecimal max = new BigDecimal("9999999999999999.9999");

    service.execute(validCommand().baseline(max.negate()).targetValue(max).build());

    SuccessMetric saved = capturedSaved();
    assertThat(saved.getBaseline()).isEqualByComparingTo(max.negate());
    assertThat(saved.getTargetValue()).isEqualByComparingTo(max);
  }

  @Test
  @DisplayName("基準値の整数部が16桁を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenBaselineIntegerDigitsExceeded() {
    assertRejected(validCommand().baseline(new BigDecimal("10000000000000000")).build());
  }

  @Test
  @DisplayName("基準値の小数部が4桁を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenBaselineFractionDigitsExceeded() {
    assertRejected(validCommand().baseline(new BigDecimal("1.00001")).build());
  }

  @Test
  @DisplayName("目標値の整数部が16桁を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTargetValueIntegerDigitsExceeded() {
    assertRejected(validCommand().targetValue(new BigDecimal("-10000000000000000")).build());
  }

  @Test
  @DisplayName("目標値の小数部が4桁を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTargetValueFractionDigitsExceeded() {
    assertRejected(validCommand().targetValue(new BigDecimal("0.12345")).build());
  }

  @Test
  @DisplayName("小数部の末尾の0は桁数に数えない")
  void shouldIgnoreTrailingZerosInFraction() {
    stubSave();

    service.execute(validCommand().baseline(new BigDecimal("1.500000")).build());

    assertThat(capturedSaved().getBaseline()).isEqualByComparingTo("1.5");
  }
}
