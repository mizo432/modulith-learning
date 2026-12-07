# Issue #838 実装計画: UC-DIS-003 Product Visionを参照する

## 対象

- UC-DIS-003「Product Visionを参照する」（現在の Product Vision の内容を確認する）
- 前置条件: Product Vision（INF-DIS-01）が既に存在すること。イベントは無い
- Product Vision はプロダクト全体で1つだけ（#836 のシングルトン前提）

## 方針

- `ProductVisionQueryService#findCurrent()` を追加する（登録済みの1件を返す。無ければ空）
- `ProductVisionQueryController` を新設し、`GET /api/v1/product-visions` で現在の Product Vision を返す
  - 未作成の場合は EntityNotFoundException とし、404（RFC 9457）で返す。`ProductVisionExceptionHandler` の対象に QueryController を追加する
  - ID 指定の参照は本 UC の範囲外（画面 SCR-002 は現在のビジョンを表示する）
- フロントエンドは対象外

## テスト

- small: ProductVisionQueryServiceTest（findCurrent の委譲）
- small: ProductVisionQueryControllerTest（200 で内容を返す、未作成時は例外）
- medium: ProductVisionQueryMediumTest（作成後に findCurrent で参照できる、未作成時は空）

## 検証

- 対象 small／medium、backend small 全体（想定 2919 + 新規 small 件数）
