package undecided.agiloom.productDiscovery.internal.command;

import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.blankToNull;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.checkMaxLength;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.checkRequiredText;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.normalizeOptionalText;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.Stakeholder;

/** ステークホルダーの登録・更新で共通する入力の検証と整形（項目辞書 2.9、UC-DIS-014／015 の制約 1）。 */
final class StakeholderInputs {

  private StakeholderInputs() {}

  /**
   * 名前の必須・最大長を検証して返します。
   *
   * @throws IllegalArgumentException 未入力・空白のみ、または最大文字数を超える場合
   */
  static String checkName(@Nullable String name) {
    return checkRequiredText(name, Stakeholder.NAME_MAX_LENGTH, "Stakeholder name");
  }

  /**
   * 連絡方法（カテゴリーコード）の必須・最大長・形式を検証して返します。
   *
   * @throws IllegalArgumentException 未入力・空白のみ、最大文字数超過、またはコード形式でない場合
   */
  static String checkContactMethod(@Nullable String contactMethod) {
    String value = blankToNull(contactMethod);
    if (value == null) {
      throw new IllegalArgumentException("Stakeholder contactMethod must not be blank");
    }
    checkCategoryCode(value, "Stakeholder contactMethod");
    return value;
  }

  /**
   * 組織の最大長を検証して返します。空白のみは null に正規化します。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合
   */
  static @Nullable String normalizeOrganization(@Nullable String organization) {
    return normalizeOptionalText(
        organization, Stakeholder.ORGANIZATION_MAX_LENGTH, "Stakeholder organization");
  }

  /**
   * 関心事の最大長を検証して返します。空白のみは null に正規化します。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合
   */
  static @Nullable String normalizeInterest(@Nullable String interest) {
    return normalizeOptionalText(
        interest, Stakeholder.INTEREST_MAX_LENGTH, "Stakeholder interest");
  }

  /**
   * 影響範囲（カテゴリーコード）の最大長・形式を検証して返します。空白のみは null に正規化します。
   *
   * @throws IllegalArgumentException 最大文字数超過、またはコード形式でない場合
   */
  static @Nullable String normalizeImpactScope(@Nullable String impactScope) {
    String value = blankToNull(impactScope);
    if (value != null) {
      checkCategoryCode(value, "Stakeholder impactScope");
    }
    return value;
  }

  /** カテゴリーコード（項目辞書 CS-CODE、最大 50 文字）であることを検証します。値集合の存在チェックは行いません。 */
  private static void checkCategoryCode(String value, String fieldName) {
    checkMaxLength(value, Stakeholder.CATEGORY_CODE_MAX_LENGTH, fieldName);
    if (!Stakeholder.CATEGORY_CODE_PATTERN.matcher(value).matches()) {
      throw new IllegalArgumentException(
          fieldName + " must consist of uppercase letters and underscores");
    }
  }
}
