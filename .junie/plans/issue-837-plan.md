# Issue #837 実装計画: UC-DIS-002 Product Visionを更新する

## 対象

- UC-DIS-002「Product Visionを更新する」（対象者・課題・目指す将来像の修正）
- 前置条件: Product Vision（INF-DIS-01）が既に存在すること
- 制約: 3項目とも必須、各1000文字以内（UC-DIS-001 と同じ）
- 後置条件: EVT-DIS-002「Product Visionが更新された」を発行する

## 方針（#836 の構成を拡張）

- `ProductVision#update(targetUsers, problem, futureVision, updatedAt)` を追加する。状態遷移図では更新は Published → Updating → Published で、本 UC は1回の保存操作のため Updating は実行中の遷移として扱い、完了後の状態は PUBLISHED とする
- イベント `spi/ProductVisionUpdated(productVisionId, targetUsers, problem, futureVision, occurredAt)` を新設する（EVT-DIS-002 の属性一覧ファイルは無いため EVT-DIS-001 と同じ形にする。更新者はコマンドにアクター情報が渡らないため持たない）
- `UpdateProductVisionCommand`（@Data @Builder）と `UpdateProductVisionCommandService` を internal/command に追加する
  - バリデーションは作成時と同じ（必須・1000文字以内、IllegalArgumentException）
  - 対象が存在しない場合は jakarta.persistence.EntityNotFoundException とし、API では 404（RFC 9457）で返す。ハンドラへ 404 のマッピングを追加する
- API: `PUT /api/v1/product-visions/{productVisionId}` → 200 OK で更新後の ProductVisionResponse を返す（ProductVisionCommandController へ追加）
- リクエスト DTO は `UpdateProductVisionRequest` を新設する（作成用と検証内容は同じ）
- フロントエンドは対象外

## テスト

- small: UpdateProductVisionCommandServiceTest（更新の保存・イベント発行・必須／文字数チェック・存在しない場合）
- medium: UpdateProductVisionMediumTest（更新の永続化と参照・イベント発行・存在しない ID の拒否）

## 検証

- 対象 small／medium、backend small 全体（想定 2910 + 新規 small 件数）
