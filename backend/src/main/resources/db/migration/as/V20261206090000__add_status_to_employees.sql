-- SimpleEmployeeに従業員の状態（status）カラムを追加する（Issue #808: UC-AS-PERSON-003 従業員を無効化する）
-- コード値: ACTIVE（有効）／INACTIVE（無効＝退社）。既存行は有効として扱う

alter table undecided_as.employees
    add column status varchar(20) not null default 'ACTIVE';
