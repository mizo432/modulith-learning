# Issue #852 UC-DIS-017 ペルソナを作成する 実装計画

## 概要
- UC-DIS-017「ペルソナを作成する」（AG-01 プロダクトディスカバリー、BUC-DIS-04、アクター ACT-02）
- #1128（UC-BL-023 Persona設定）の前提。Persona マスタが存在しないため本Issueで新設する
- 関連: INF-DIS-07 ペルソナ、EVT-DIS-012 ペルソナが作成された、SCR-005 ペルソナ管理

## 設計前提
- Persona は productDiscovery モジュールのグローバルマスタとする（INF-DIS-07 に productId / scrumTeamId の属性がないため、プロダクト・チームには紐付けない）
- 項目は INF-DIS-07 の属性（ペルソナ名、ユーザー像、ニーズ、利用状況、前提、根拠、作成日時、更新日時）
- 必須・文字数は UC-DIS-017 の制約を正とする: ペルソナ名・ユーザー像が必須、ユーザー像は1000文字以内
  - 補完（SCR-005 から）: ペルソナ名255文字、ニーズ2000文字、利用状況・前提・根拠は各1000文字まで
  - SCR-005 のみの項目（年齢層・職業）は INF-DIS-07 に定義がないため対象外とする
- 権限: productDiscovery の既存方式に合わせ、作成にアクターチェックは設けない（Product 作成と同様。SCR-005 の「編集はPOのみ」は PO のレジストリがプロダクトレベルに存在せず強制できないため、本Issueでは扱わない）
- 状態（INF-DIS-07 の状態遷移: 下書き/確定/更新中）は UC-DIS-017 のフローに現れないため対象外とする
- ID は SnowflakeIdGenerator で明示的に採番する（requirementBacklog の方式。productDiscovery の Product / ScrumTeam 作成サービスは ID を設定しておらず、Hibernate の自動採番設定も存在しないことを実測で確認した。本Issueではその不整合には触れない）
- 作成イベント EVT-DIS-012 として spi レコード PersonaCreated を発行する
- Tidy First: 新規ファイルのみのため、既存ファイルの整理は行わず、モジュールの既存規約（command / query / presentation のサブパッケージ構成、Clock 経由の時刻取得）を最初から適用する

## バックエンド
### spi（undecided.agiloom.productDiscovery.spi）
- Persona エンティティ（テーブル undecided_ag.personas）
  - id（SnowflakeId）、name（VARCHAR 255、必須）、userProfile（TEXT、必須）、needs（TEXT）、usageContext（TEXT）、assumptions（TEXT）、rationale（TEXT）、createdAt、updatedAt
  - 定数: NAME_MAX_LENGTH=255、USER_PROFILE_MAX_LENGTH=1000、NEEDS_MAX_LENGTH=2000、USAGE_CONTEXT_MAX_LENGTH=1000、ASSUMPTIONS_MAX_LENGTH=1000、RATIONALE_MAX_LENGTH=1000
  - Product と同じスタイル（@Getter、@Builder、protected フィールド、@Version なし）
- PersonaCreated レコード（EVT-DIS-012: personaId、name、occurredAt）

### internal
- PersonaRepository（internal 直下、ProductRepository と同位置）
- command/CreatePersonaCommand（@Data @Builder: name、userProfile、needs、usageContext、assumptions、rationale）
- command/CreatePersonaCommandService（public、@Service @Transactional）
  - 検証順: 名前が空→400、名前>255→400、ユーザー像が空→400、ユーザー像>1000→400、ニーズ>2000→400、利用状況>1000→400、前提>1000→400、根拠>1000→400（いずれも IllegalArgumentException）
  - SnowflakeIdGenerator で採番、Clock で createdAt / updatedAt を設定、保存後に PersonaCreated を発行
- query/PersonaQueryService（findAll(Pageable)、findById）
- presentation/CreatePersonaRequest（jakarta validation で同等の制約）
- presentation/PersonaResponse / PersonaResponseConverter
- presentation/PersonaCommandController: POST /api/v1/personas → 200 PersonaResponse（Product 作成と同じく ResponseEntity.ok）
- presentation/PersonaQueryController: GET /api/v1/personas（page / size、createdAt 降順）、GET /api/v1/personas/{id}
- presentation/PersonaExceptionHandler（@RestControllerAdvice、両コントローラ対象。IllegalArgumentException→400 ProblemDetail。RFC 9457 に統一）

### Flyway
- V20261202143000__add_personas_table.sql（db/migration/ag/）

## テストリスト（backend small: command）
- ペルソナを作成したとき、名前・ユーザー像・ニーズ・利用状況・前提・根拠が保存される
- ペルソナを作成したとき、PersonaCreated イベントが発行される
- 名前が空のとき、IllegalArgumentException となる
- 名前が255文字を超えるとき、IllegalArgumentException となる
- ユーザー像が空のとき、IllegalArgumentException となる
- ユーザー像が1000文字を超えるとき、IllegalArgumentException となる
- ニーズが2000文字を超えるとき、IllegalArgumentException となる
- 利用状況が1000文字を超えるとき、IllegalArgumentException となる
- 前提が1000文字を超えるとき、IllegalArgumentException となる
- 根拠が1000文字を超えるとき、IllegalArgumentException となる
- 任意項目（ニーズ・利用状況・前提・根拠）が未入力でも作成できる

## テストリスト（backend small: query）
- ペルソナ一覧を取得したとき、作成日時の降順で返る
- IDでペルソナを取得したとき、該当ペルソナが返る
- 存在しないIDで取得したとき、空が返る

## テストリスト（backend medium）
- ペルソナを作成したとき、DBに保存され一覧と詳細で参照できる
- ペルソナを作成したとき、作成イベントが発行される（リスナーで確認）

## フロントエンド
- services/personaService.ts（getPersonas、getPersona、createPersona）
- pages/products/PersonaList.tsx（SCR-005: 一覧表示、作成ダイアログ（名前・ユーザー像・ニーズ・利用状況・前提・根拠）、作成成功メッセージ「ペルソナを作成しました。」）
- ルート /personas を追加

## テストリスト（frontend）
- ペルソナ一覧が表示される
- ペルソナが未登録のとき、未登録メッセージが表示される
- 作成ダイアログで入力して保存したとき、createPersona が呼ばれ成功メッセージが表示される
- 名前が未入力のとき、保存ボタンが無効になる
- 一覧の取得に失敗したとき、エラーメッセージが表示される

## 検証
- backend small（対象テスト→全体）、medium（PersonaMediumTest）、frontend（npm test + npmBuild）
