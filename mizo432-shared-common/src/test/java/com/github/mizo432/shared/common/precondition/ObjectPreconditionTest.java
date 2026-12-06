package com.github.mizo432.shared.common.precondition;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class ObjectPreconditionTest {

  @Test
  void checkStateWithBooleanAndSupplier_ExceptionThrown() {
    Supplier<IllegalStateException> exceptionSupplier =
        () -> new IllegalStateException("State not expected");

    assertThatThrownBy(
            () -> {
              ObjectPrecondition.checkState(false, exceptionSupplier);
            })
        .isInstanceOf(RuntimeException.class)
        .hasMessageContaining("State not expected");
  }

  @Test
  void checkStateWithBooleanAndSupplier_NoExceptionThrown() {
    Supplier<IllegalStateException> exceptionSupplier =
        () -> new IllegalStateException("State not expected");

    assertThatCode(
            () -> {
              ObjectPrecondition.checkState(true, exceptionSupplier);
            })
        .doesNotThrowAnyException();
  }

  @Test
  void checkStateWithBooleanAndString_ExceptionThrown() {
    String label = "test state";

    assertThatThrownBy(
            () -> {
              ObjectPrecondition.checkState(false, label);
            })
        .isInstanceOf(RuntimeException.class)
        .hasMessageContaining(label + " の状態が不正です。");
  }

  @Test
  void checkStateWithBooleanAndString_NoExceptionThrown() {
    String label = "test state";

    assertThatCode(
            () -> {
              ObjectPrecondition.checkState(true, label);
            })
        .doesNotThrowAnyException();
  }

  @Test
  void checkArgumentWithBooleanAndSupplier_ExceptionThrown() {
    final Supplier<IllegalArgumentException> exceptionSupplier =
        () -> new IllegalArgumentException("Invalid argument");

    assertThatThrownBy(
            () -> {
              ObjectPrecondition.checkArgument(false, exceptionSupplier);
            })
        .isInstanceOf(RuntimeException.class)
        .hasMessageContaining("Invalid argument");
  }

  @Test
  void checkArgumentWithBooleanAndSupplier_NoExceptionThrown() {
    final Supplier<IllegalArgumentException> exceptionSupplier =
        () -> new IllegalArgumentException("Invalid argument");

    assertThatCode(
            () -> {
              ObjectPrecondition.checkArgument(true, exceptionSupplier);
            })
        .doesNotThrowAnyException();
  }

  @Test
  void checkArgumentWithBooleanAndString_ExceptionThrown() {
    String label = "test argument";

    assertThatThrownBy(
            () -> {
              ObjectPrecondition.checkArgument(false, label);
            })
        .isInstanceOf(RuntimeException.class)
        .hasMessageContaining(String.format("引数: %s が不正です。", label));
  }

  @Test
  void checkArgumentWithBooleanAndString_NoExceptionThrown() {
    String label = "test argument";

    assertThatCode(
            () -> {
              ObjectPrecondition.checkArgument(true, label);
            })
        .doesNotThrowAnyException();
  }

  @Test
  void checkNotNullWithReferAndSupplier_NullReference_ExceptionThrown() {
    final Supplier<NullPointerException> exceptionSupplier =
        () -> new NullPointerException("Null reference");

    assertThatThrownBy(
            () -> {
              ObjectPrecondition.checkNotNull(null, exceptionSupplier);
            })
        .isInstanceOf(RuntimeException.class)
        .hasMessageContaining("Null reference");
  }

  @Test
  void checkNotNullWithReferAndSupplier_ValidReference_NoExceptionThrown() {
    final Supplier<NullPointerException> exceptionSupplier =
        () -> new NullPointerException("Null reference");

    assertThatCode(
            () -> {
              ObjectPrecondition.checkNotNull(new Object(), exceptionSupplier);
            })
        .doesNotThrowAnyException();
  }

  @Test
  void checkNotNullWithReferAndString_NullReference_ExceptionThrown() {
    String label = "test reference";

    assertThatThrownBy(
            () -> {
              ObjectPrecondition.checkNotNull(null, label);
            })
        .isInstanceOf(RuntimeException.class)
        .hasMessageContaining(String.format("%s がnullです。", label));
  }

  @Test
  void checkNotNullWithReferAndString_ValidReference_NoExceptionThrown() {
    String label = "test reference";

    assertThatCode(
            () -> {
              ObjectPrecondition.checkNotNull(new Object(), label);
            })
        .doesNotThrowAnyException();
  }
}
