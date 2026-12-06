package com.github.mizo432.shared.common.precondition;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumSet;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class EnumPreconditionTest {

  enum TestEnum {
    VALUE2,
    VALUE1
  }

  @Nested
  @DisplayName("Enumの存在確認テスト")
  class CheckContainsTest {

    @Test
    @DisplayName("Enumが存在する場合、例外は発生しない")
    void enumPresentNoExceptionExpected() {
      EnumSet<TestEnum> enumSet = EnumSet.of(TestEnum.VALUE1, TestEnum.VALUE2);
      Supplier<RuntimeException> supplier = () -> new RuntimeException("Enum not contained in set");
      assertThatCode(() -> EnumPrecondition.checkContains(TestEnum.VALUE1, enumSet, supplier))
          .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Enumが存在しない場合、例外が発生する")
    void enumNotPresentExceptionExpected() {
      EnumSet<TestEnum> enumSet = EnumSet.of(TestEnum.VALUE1);
      Supplier<RuntimeException> supplier = () -> new RuntimeException("Enum not contained in set");
      assertThatThrownBy(
              () -> EnumPrecondition.checkContains(TestEnum.VALUE2, enumSet, supplier))
          .isInstanceOf(RuntimeException.class);
    }
  }

  @Nested
  @DisplayName("Enumの値の等価性確認テスト")
  class CheckNotEqualTest {

    @Test
    @DisplayName("値が等しくない場合、例外が発生しない")
    void valuesNotEqualNoExceptionExpected() {
      Supplier<RuntimeException> supplier = () -> new RuntimeException("Values are equal");
      assertThatCode(
              () -> EnumPrecondition.checkNotEqual(TestEnum.VALUE1, TestEnum.VALUE2, supplier))
          .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("値が等しい場合、例外が発生する")
    void valuesEqualExceptionExpected() {
      Supplier<RuntimeException> supplier = () -> new RuntimeException("Values are equal");
      assertThatThrownBy(
              () -> EnumPrecondition.checkNotEqual(TestEnum.VALUE1, TestEnum.VALUE1, supplier))
          .isInstanceOf(RuntimeException.class);
    }
  }
}
