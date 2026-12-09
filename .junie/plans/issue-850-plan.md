# Issue #850 UC-DIS-015 ステークホルダーを更新する 実装計画

## 対象

- UC-DIS-015「ステークホルダーを更新する」（RDRA: AG-01 プロダクトディスカバリー）
- 更新対象は INF-DIS-06 ステークホルダー、更新後に EVT-DIS-011「ステークホルダーが更新された」を発行する

## 前提

- origin/develop を基点にする（#849 Stakeholder 集約・#854 はマージ済み）
- #849 で確定した仕様（spi/Stakeholder、テーブル undecided_ag.stakeholders、name 必須100／organization 任意100／interest 任意200／impactScope 任意・カテゴリーコード50／contactMethod 必須・カテゴリーコード50、バージョン列・状態なし、コードは形式 ^[A-Z_]+$ と長さのみ検証）を前提にする
- 更新の型は #843（課題の更新）・#846（仮説の更新）に倣う

## 調査結果（2026-12-09）

- UC-DIS-015: 説明は「既存のステークホルダー情報を修正する」。前置条件は「ログイン済み」「ステークホルダーが存在する」。基本フロー 4 は「関心事、影響範囲、連絡方法を修正する」。代替フローは必須項目未入力でエラー。制約は「名前、連絡方法は必須入力」「関心事は1000文字以内」。後置条件で EVT-DIS-011 を発行
- 状態を持たない情報のため、状態遷移の制約は無い
- 食い違い:
  - UC-DIS-015 制約 2「関心事は1000文字以内」と EVT-DIS-011 の桁数（名前500／組織200／関心事1000／影響範囲1000／連絡方法200）は、項目辞書 2.9（name 100、organization 100、interest 200、impact_scope・contact_method 50）と食い違う
  - UC-DIS-015 基本フロー 4 は修正対象を関心事・影響範囲・連絡方法に絞っているが、制約 1 では名前を必須入力としている
  - EVT-DIS-011 のペイロード名（stakeholderName／interests／impact）と必須性（名前・連絡方法が任意）は、#849 の StakeholderRegistered と食い違う

## 判断

| # | 論点 | 判断 | 根拠（優先した資料） |
|---|------|------|---------------------|
| 1 | 桁数 | 項目辞書 2.9 に従う（登録時と同じ Stakeholder の定数）。UC・EVT の桁数は採らない | 桁数は項目辞書が正 |
| 2 | 必須性 | 名前・連絡方法は必須、組織・関心事・影響範囲は任意（空白は null） | 必須性はユースケース記述（UC-DIS-015 制約 1）が正。登録時と同じ |
| 3 | 更新可能項目 | 名前・組織・関心事・影響範囲・連絡方法のすべて。登録日時は変更しない | 依頼（登録項目すべて）。制約 1 で名前が入力対象であることとも整合 |
| 4 | 入力検証 | 登録時と同じルール（カテゴリーコードは形式と長さのみ。マスタ存在チェックなし）。違反は IllegalArgumentException（400） | #849 の確定仕様 |
| 5 | API | PUT /api/v1/stakeholders/{stakeholderId}、200 + 再読込した StakeholderResponse。不在は EntityNotFoundException（404）、エラーは RFC 9457 | #843／#846 の先例、依頼 |
| 6 | 更新イベント | StakeholderUpdated(stakeholderId, name, organization, interest, impactScope, contactMethod, occurredAt)。EVT-DIS-011 のフィールド名は採らず登録イベントに揃える | 依頼（属性は登録イベントに準じる） |
| 7 | 楽観ロック | 入れない（@Version なし）。DB 変更なし | #849 の確定仕様、依頼 |

## Tidy First

- RegisterStakeholderCommandService の入力検証・整形（名前・連絡方法の必須と最大長、カテゴリーコード形式、任意項目の空白→null と最大長）を、パッケージプライベートの StakeholderInputs に抽出する。更新サービスと共用するため（振る舞いは変えない。refactor コミット）

## 実装内容

- spi: Stakeholder#update(name, organization, interest, impactScope, contactMethod, updatedAt)、StakeholderUpdated
- internal/command: UpdateStakeholderCommand（@Data @Builder）、UpdateStakeholderCommandService（入力検証→IAE、対象不在→EntityNotFoundException、Clock・ApplicationEventPublisher）
- internal/presentation: UpdateStakeholderRequest（@NotBlank／@Size）、StakeholderCommandController に PUT エンドポイント、StakeholderExceptionHandler に EntityNotFoundException→404 を追加

## テスト（TDD、アサーションは AssertJ のみ）

- small: UpdateStakeholderCommandServiceTest（全項目更新・登録日時不変・更新日時更新・イベント発行・任意項目の空白は null・必須チェック・各桁数の境界・コード形式・対象不在）
- medium: StakeholderMediumTest に更新と StakeholderUpdated 発行のケース、StakeholderCommandEndpointMediumTest に PUT のケース（200 で永続化、入力不備 400、不在 404、いずれも RFC 9457）

## 検証

- 対象 small／medium（`--tests '*Stakeholder*'`）、backend small 全体（`:backend:test`）
