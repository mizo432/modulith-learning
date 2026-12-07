# Issue #840 UC-DIS-005 Product Goalを更新する 実装計画

## 対象

- UC-DIS-005「Product Goalを更新する」（RDRA: AG-01 プロダクトディスカバリー）
- 更新対象は INF-DIS-02 Product Goal、更新後に EVT-DIS-004「Product Goalが更新された」を発行する

## 前提

- UC-DIS-004 Product Goal の作成（#839）は develop 未マージのため、origin/develop を基点に origin/modulith-learning-839 をマージしてから着手する
- #839 で確定した仕様（title／description 必須・各1000文字以内、startDate／endDate 必須で startDate ≦ endDate、ProductGoalStatus、テーブル undecided_ag.product_goals）をそのまま前提にする
- 更新の型は #837（Product Vision の更新）に倣う

## 調査結果（2026-12-07）

- UC-DIS-005: 説明は「既存のProduct Goalの期間・状態・指標を修正・更新する」。前置条件は「ログイン済み」「Product Goal が存在する」。基本フローは「期間、状態、関連指標を修正する」。代替フローは必須項目未入力でエラー。制約は「プロダクト目標、期間は必須入力」「目標は1000文字以内」。後置条件で EVT-DIS-004 を発行
- Product Vision の付け替えについて UC-DIS-005 には記述が無い
- ステートマシン図_プロダクトゴール: NotSet →（UC-DIS-004）→ InProgress →（UC-DIS-005）→ Achieved／Cancelled。Achieved・Cancelled からの遷移は無い（終端）
- EVT-DIS-004 イベント属性一覧: 目標ID（必須）、発生日時、目標、期間開始日、期間終了日、状態、関連指標（任意）

## 判断（coordinator 承認済み）

| # | 論点 | 判断 | 根拠 |
|---|------|------|------|
| 1 | Product Vision の付け替え | 認めない。更新リクエストに productVisionId を持たない（よって Vision の存在確認も不要） | UC-DIS-005 の修正対象は期間・状態・関連指標で、Vision への言及が無い |
| 2 | 入力項目と検証 | title・description・startDate・endDate・status を全て必須で受ける。検証は作成と同じ（必須・最大長 1000・startDate ≦ endDate）＋status 必須。違反は IllegalArgumentException（400） | UC-DIS-005 制約、#839 の仕様 |
| 3 | 指定できる状態 | IN_PROGRESS（据え置き）／ACHIEVED／CANCELLED のみ。NOT_SET の指定は IllegalArgumentException（400） | ステートマシン図（UC-DIS-005 の遷移は 進行中→達成／見送り） |
| 4 | 終端状態の Goal | 現在が ACHIEVED／CANCELLED の Goal は内容も含め一切更新不可。IllegalStateException（409） | ステートマシンに終端からの遷移が無い。#795（INACTIVE の組織は更新不可）の先例 |
| 5 | 関連指標 | INF-DIS-12（Product Goalと成功指標）は対象外 | #839 と同じく成功指標は未実装 |
| 6 | 更新イベント | ProductGoalUpdated(productGoalId, productVisionId, title, description, startDate, endDate, status, occurredAt) | EVT-DIS-004 の属性（目標ID・目標・期間・状態・発生日時）。ProductGoalCreated と同じ形に揃える |

- 対象が無ければ EntityNotFoundException（404）

## Tidy First

- 既存コードの整理は不要（エンティティへのメソッド追加、コントローラへのエンドポイント追加、新規クラスの追加のみ）

## 実装内容

- spi: ProductGoal#update(title, description, startDate, endDate, status, updatedAt)（終端状態なら ISE、NOT_SET 指定なら IAE）、ProductGoalUpdated
- internal/command: UpdateProductGoalCommand（@Data @Builder）、UpdateProductGoalCommandService（入力検証→IAE、対象不在→EntityNotFoundException、Clock・ApplicationEventPublisher）
- internal/presentation: UpdateProductGoalRequest（@NotBlank／@Size／@NotNull）、ProductGoalCommandController に PUT /api/v1/product-goals/{productGoalId}（200 + 再読込した ProductGoalResponse）
- 例外ハンドラは #839 の ProductGoalExceptionHandler（IAE→400、EntityNotFoundException→404、ISE→409）をそのまま使う
- DB 変更なし

## テスト（TDD、AssertJ のみ）

- small: UpdateProductGoalCommandServiceTest（全項目更新・createdAt 不変・updatedAt 更新・イベント発行・ACHIEVED／CANCELLED への遷移・必須チェック・1000文字境界・期間の前後関係（同日は可）・NOT_SET 指定不可・終端状態は更新不可・対象不在で EntityNotFoundException）
- small: ProductGoalCommandControllerTest に PUT のケース（200、入力不備 400、404、409）
- medium: UpdateProductGoalMediumTest（更新内容の永続化、イベント発行、達成後は更新不可、対象不在）

## 検証

- 対象 small／medium、backend small 全体
