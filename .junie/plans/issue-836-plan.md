# Issue #836 UC-DIS-001 Product Visionを作成する 実装計画

## 対象

- UC-DIS-001「Product Visionを作成する」（RDRA: AG-01 プロダクトディスカバリー）
- 作成対象は INF-DIS-01 Product Vision、作成後に EVT-DIS-001「Product Visionが作成された」を発行する

## 調査結果（2026-12-07）

- ProductVision のコードは存在しない（新規）。同一モジュール productDiscovery の Persona 一式（UC-DIS-017、#1128）が最も近い実装パターン
- INF-DIS-01 の属性: id、対象者（必須）、課題（必須）、目指す将来像（必須）、作成日時、更新日時、作成者・更新者（任意）
- UC の制約: 対象者・課題・将来像は必須入力、各項目1000文字以内。前置条件「プロダクトビジョンが未作成であること」
- 状態遷移（ステートマシン図_プロダクトビジョン）: Draft →（UC-DIS-001）→ Published →（UC-DIS-002）→ Updating → Published
- EVT-DIS-001 の属性: productVisionId、対象者、課題、目指す将来像、作成日時、作成者

## 設計判断（Persona の先例に倣う）

- エンティティ `spi/ProductVision`（テーブル undecided_ag.product_visions）: id（SnowflakeId）、targetUsers、problem、futureVision（いずれも TEXT・必須）、status、createdAt、updatedAt。@Version は付けない（Persona と同じ）
- 状態は `spi/ProductVisionStatus` 列挙型（DRAFT／PUBLISHED／UPDATING）。作成は Published で登録する（状態遷移図で UC-DIS-001 の遷移先が Published のため）
- 前置条件「未作成であること」は、既存の Product Vision がある場合に IllegalStateException（API では 409）として実装する
- イベント `spi/ProductVisionCreated(productVisionId, targetUsers, problem, futureVision, occurredAt)`。作成者はコマンドにアクター情報が渡らないため含めない（PersonaCreated と同じ）
- 作成者・更新者（INF では任意）は保持しない（モジュールの先例どおり、コマンドにアクター情報が無い）
- バリデーションは Persona と同じ方式: サービスで checkNonEmpty＋最大長チェック（各1000文字、UC の制約）→ IllegalArgumentException（API では 400）。リクエスト側にも @NotBlank／@Size を付ける
- 参照系（UC-DIS-003）は本 Issue の対象外。ただしコマンドコントローラが作成結果を返すために `ProductVisionQueryService#findById` は用意する
- フロントエンドは対象外（バックエンド API のみ）

## 実装内容

- spi: ProductVision、ProductVisionStatus、ProductVisionCreated
- internal: ProductVisionRepository、command/CreateProductVisionCommand・CreateProductVisionCommandService、query/ProductVisionQueryService、presentation/CreateProductVisionRequest・ProductVisionResponse・ProductVisionResponseConverter・ProductVisionCommandController・ProductVisionExceptionHandler（IAE→400、ISE→409）
- API: POST /api/v1/product-visions → 200 + ProductVisionResponse（Persona と同じ）
- Flyway: ag/V20261207170000__add_product_visions_table.sql

## テスト（TDD、AssertJ）

- small: CreateProductVisionCommandServiceTest（全項目保存・状態 PUBLISHED・イベント発行・必須チェック・文字数チェック・作成済みの場合は ISE）
- medium: ProductVisionMediumTest（保存と参照、イベント発行、2件目の作成が ISE）

## 検証

- 対象 small／medium、backend small 全体、マイグレーションは実 PostgreSQL へ適用して確認
