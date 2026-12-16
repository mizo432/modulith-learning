# Issue #1016 UC-PR-001 評価基準を定義する 実装計画

## 対象

- UC-PR-001「評価基準を定義する」（RDRA: AG-03 優先順位決定、BUC-PR-01 優先順位評価基準の定義）
- 説明: 優先順位付けの評価基準（価値、Kano、リスク、コスト）を定義する
- 関連アクター: ACT-02（プロダクトオーナー）。EVT-PR-001 の権限要件も「プロダクトオーナーのみ」
- 前置条件: PO がログインしていること、評価基準が未定義であること
- 基本フロー: 1. SCR-010 にアクセスする → 2.「評価基準を定義」を押す → 3. 評価項目（価値、Kano、リスク、コストなど）を定義する → 4. 各評価項目の重みを設定する → 5. 保存する → 6. 評価基準（INF-PR-01）を登録する → 7. 登録完了メッセージを表示する
- 代替フロー 3a: 必須評価項目が未定義の場合はエラーメッセージを表示し、利用者が修正して再試行する
- 後置条件: 評価基準（INF-PR-01）が登録され、EVT-PR-001「評価基準が定義された」が発行される（基本フロー6の完了後）
- 制約1: 価値、Kano、リスク、コストは必須。制約2: 重みの合計は 100%

## 前提

- 仕様: `spec1016-task.md`
- UC 定義（正本）: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-03 優先順位決定/03.システム境界/01.ユースケース/UC-PR-001 評価基準を定義する.md`
- BUC-PR-01、情報（INF-PR-01・INF-PR-02）、ステート一覧（ST-PR-01 未定義・ST-PR-02 定義済み）、ビジネスルール（BR-PR-01・VAR-PR-02）、EVT-PR-001（正本ではない）
- 手本: releaseManagement の UC-AD-010 成功指標の定義（#783）。子要素を持つ集約は outcomeAdaptation の SprintReview

## RDRA の矛盾の解決

| # | 矛盾 | 解決 | 根拠 |
|---|------|------|------|
| M1 | spec1016-task.md の「UC定義」は `UC-PR-001 優先順位を設定する.md` を指すが、同じディレクトリに `UC-PR-001 評価基準を定義する.md` がある | 正本を `UC-PR-001 評価基準を定義する.md` にする。`優先順位を設定する.md`（バックログ項目の優先度 1〜10、SCR-012）は別の機能で対象外 | Issue #1016 のタイトル、spec の見出し、ユースケース一覧（UC-PR-001 評価基準を定義する／SCR-010）、BUC-PR-01 の関連 UC、EVT-PR-001 がすべて「評価基準を定義する」を指す |
| M2 | INF-PR-01（情報属性）は「1 つの評価基準 = 評価項目名 + 重み」、INF-PR-02（属性）は「name・category・weight、名前とカテゴリの組で一意」 | 集約 EvaluationCriteria（INF-PR-01）に評価項目 EvaluationCriterionItem（INF-PR-02 の name・category・weight）を複数持たせる | 「4 カテゴリ必須」「合計 100%」は複数の項目にまたがる規則で、1 つの集約で検証しないと成立しない |
| M3 | INF-PR-01 の重み付けの型は Double | 小数 2 桁までの 10 進数（BigDecimal、NUMERIC(5,2)）にする | Double では「合計がちょうど 100」を正確に判定できない |
| M4 | BUC-PR-01 の状態は「未定義・定義済み・更新中」、ステート一覧の評価基準の状態は ST-PR-01 未定義・ST-PR-02 定義済み | 状態のコード値は DEFINED（定義済み）だけ。未定義は評価基準がないことで表す。「更新中」は UC-PR-002 の範囲 | 項目辞書に定義がないため、ステート一覧と UC-PR-001 の後置条件に従う |
| M5 | 項目辞書（`2_RDRASpec/項目辞書.md`）・物理データモデルに評価基準の定義がない | 桁数を下の「定数」で決める | spec「止まらずに自分で解決し、計画ドキュメントに記録する」 |
| M6 | INF-PR-02 の modelId（優先順位モデル） | 持たない | UC-PR-001 に優先順位モデルの操作がない |

## 設計判断

| # | 判断 | 理由 |
|---|------|------|
| D1 | 評価基準はプロダクトごとに 1 つ（product_id に一意制約） | PO の役割はプロダクトのチームで決まり、BUC-PR-01 で PO が優先順位付けの方針を決める。前置条件「評価基準が未定義であること」はプロダクトごとに判定する |
| D2 | 定数（ADR-002）: 項目名 100 文字、備考 1000 文字、カテゴリ・状態のコード値 20 文字、重み 0.01〜100.00（整数部 3 桁・小数部 2 桁）、合計 100 | 項目辞書に定義がないため。文字数は既存の名称・備考の桁数の範囲で決めた |
| D3 | 重みが 0 以下の項目は受け付けない（下限 0.01） | 重み 0 の必須カテゴリは評価に効かず、制約1 の意味をなくす |
| D4 | カテゴリと状態は enum（区分値、ADR-003）。カテゴリはコード値（VALUE・KANO・RISK・COST）だけを受け付ける | 必須カテゴリの判定という分岐に使うため |
| D5 | 同じカテゴリに複数の評価項目を持てる。カテゴリが異なれば同じ項目名を使える | 制約1・BUC 制約3 は「少なくとも含む」。単一性は名前とカテゴリの組（INF-PR-02） |
| D6 | 備考は任意。空白だけなら未入力として扱う | INF-PR-01 の備考は任意。既存の任意項目の扱いに合わせた |
| D7 | 権限はポート `PriorityDecisionRoleCheck`（spi）で照会し、実装は productDiscovery に置く。存在しない・論理削除済みのプロダクトは PO と判定できず 403 | 他モジュールのエンティティ・テーブルを直接参照しない（spec 禁止事項）。既存のリリース計画の判定と同じ |
| D8 | 判定の順は 権限（403）→ 定義済み（409）→ 入力の規則（400） | 権限のない操作者に定義済みかどうかを明かさない（#783 と同じ） |
| D9 | 同時の定義による一意制約違反は 409 に変換し、DB のメッセージを返さない | 前置条件の違反と同じ扱いにする |
| D10 | 業務エラー（400・403・409）は `PriorityDecisionExceptionHandler` が応答に変換するときに、`LogIdBasedLogger` でメッセージID付きの WARN を 1 回だけ記録する。ID は `w.ag.pr.2001`（入力不正）・`w.ag.pr.2002`（権限なし）・`w.ag.pr.2003`（定義済み）で、`i18n/log-messages.properties` に登録し、文言の先頭に ID を書く（`LogIdBasedLogger` は ID を出力しないため）。ログには応答の detail と同じ文字列だけを渡し、例外オブジェクトや DB のメッセージは渡さない | 当初は既存の共通処理（`SpringMvcRestConfig` → `HandlerExceptionResolverLoggingInterceptor` → `ExceptionLogger`）に任せる方針だったが、medium テストのログで業務例外の WARN が 0 件で、共通の `ResultMessagesLoggingInterceptor` の ERROR（`msg p6`）だけが出ることを確かめたため変更した（下の「業務エラーのログ」） |
| D11 | 参照 API（GET）と、404 の対象は作らない | 参照は UC-PR-003 の範囲。このUCには 404 になる対象がない |
| D12 | EVT-PR-001 はペイロード（criteriaId・definedBy・definedAt）に加え、プロダクトの ID を持つ | 評価基準はプロダクトごとに定義するため、受信側が対象を特定できるようにする |

## 業務エラーのログ

| # | 方式 | 結果 |
|---|------|------|
| 1 | 既存の共通処理に任せ、モジュールではログを出さない（当初の D10） | `DefineEvaluationCriteriaMediumTest` のログで、業務例外の WARN は 0 件。`ResultMessagesLoggingInterceptor` が ERROR（`msg p6`）で記録するだけだった |
| 2 | 例外ハンドラで `LogIdBasedLogger.warn(id, detail)` を呼ぶ（現在の D10） | `PriorityDecisionExceptionHandlerLoggingTest` で、6 つの分岐それぞれについて WARN が 1 件・ID を含む・`UNDEFINED-MESSAGE` を含まない・例外オブジェクトなし、を確かめた |

- 共通の `ResultMessagesLoggingInterceptor`（`@Service`・`@RestController` の全メソッドに適用）は、業務例外も ERROR（`msg p6`、スタックトレース付き）で記録する。これは全モジュールが使う共通基盤の既存の挙動のため、この Issue では変更しない。止める必要があるかは別途判断する。

## API

- `POST /api/v1/products/{productId}/evaluation-criteria`
- 本文: `{"actorEmployeeId": "…", "remarks": "…"（任意）, "items": [{"category": "VALUE", "name": "…", "weight": 40}, …]}`
- 201: `{id, productId, status, remarks, items: [{category, name, weight}], createdBy, createdAt, updatedAt}`（ID は文字列）
- 400: 必須項目の未入力・空白、最大文字数の超過、重みの範囲外・小数 3 桁以上、コード値でないカテゴリ、空の items、必須カテゴリの不足、合計が 100 でない、カテゴリと項目名の組の重複、数値でない ID、読めない本文
- 403: 操作者がプロダクトの PO でない（存在しない・論理削除済みのプロダクトを含む）
- 409: プロダクトに評価基準が定義済み
- エラー応答は RFC 9457（application/problem+json）で、スタックトレースを含めない

## 永続化

- `V20261223100000__add_evaluation_criteria_tables.sql`（ag フォルダ。既存の最新 V20261222100000 より後で、重複しない）
- `evaluation_criteria`: id、product_id（FK なし・一意）、status（CHECK）、remarks、created_by、version（DEFAULT 0）、created_at、updated_at
- `evaluation_criterion_items`: id、evaluation_criteria_id（同じスキーマへの FK）、category（CHECK）、name、weight（NUMERIC(5,2)、CHECK）、display_order、一意制約（evaluation_criteria_id, category, name）

## Tidy First（振る舞いを変えない整理）

1. T1: `priorityDecision/package-info.java` に、モジュールの役割（AG-03 優先順位決定）と、他モジュールの情報を spi のポートで照会する方針の Javadoc を書いた
2. T2: `productDiscovery/internal/ProductTeamRoles` を作り、`ReleasePlanningRoleCheckImpl.anyTeamMatches` と同じ判定（未削除のプロダクトのいずれかのチームが条件を満たすか）を移した
3. T3: `ReleasePlanningRoleCheckImpl` を `ProductTeamRoles` の呼び出しに置き換え、使われなくなった private メソッドを削除した（コンストラクタの引数は変えていない）

整理の間は新しいテストを作業ツリーの外へ退避し、`./gradlew :backend:test --tests 'undecided.agiloom.productDiscovery.*' --tests 'undecided.ModulithTest' --tests 'undecided.ArchitectureTest*'` が通ること（623 件、失敗 0、スキップ 1。変更していない `ReleasePlanningRoleCheckImplTest` 40 件を含む）を確かめてから、新しいテストを戻した。

## TDD

- テストを先に作成し、`./gradlew :backend:compileTestJava` が未実装の型（EvaluationCriteria、DefineEvaluationCriteriaCommandService など）の不足だけで失敗すること（Red）を確かめた
- small: `EvaluationCategoryTest`、`EvaluationCriteriaStatusTest`、`EvaluationCriteriaTest`、`DefineEvaluationCriteriaCommandServiceTest`、`EvaluationCriteriaCommandControllerTest`、`EvaluationCriteriaMigrationTest`、`PriorityDecisionRoleCheckImplTest`、`PriorityDecisionExceptionHandlerLoggingTest`（業務エラーの WARN。先に書いて、WARN が 0 件で失敗する Red を確かめてから実装した）
- medium（Testcontainers）: `DefineEvaluationCriteriaMediumTest`
- アサーションは AssertJ のみ

## スコープ外

- `UC-PR-001 優先順位を設定する.md` の内容（M1）
- SCR-010 の画面と登録完了メッセージ（spec の実装方針はバックエンドのみ）
- 評価基準の更新（UC-PR-002）・参照（UC-PR-003）、状態「更新中」
- EVT-PR-001 を受信する側（購読する UC が定義されていない）
- 変更履歴の記録（BUC-PR-01 制約2。更新時の要求）
