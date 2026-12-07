-- 所属対応表（affiliation）テーブルを作成します（Issue #1183、INF-AS-PERSON-03）。
-- 列は Affiliation エンティティの定義に合わせます。楽観ロック用の version 列は、
-- relationshipMgmt の他のエンティティにも無いため追加しません。
CREATE TABLE undecided_as.affiliation (
    affiliation_id BIGINT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    organization_id BIGINT NOT NULL,
    position VARCHAR(50),
    is_primary BOOLEAN NOT NULL,
    valid_from TIMESTAMP NOT NULL,
    valid_to TIMESTAMP
);

COMMENT ON TABLE undecided_as.affiliation IS '所属対応表（INF-AS-PERSON-03）';
COMMENT ON COLUMN undecided_as.affiliation.affiliation_id IS '所属ID';
COMMENT ON COLUMN undecided_as.affiliation.employee_id IS '従業員ID';
COMMENT ON COLUMN undecided_as.affiliation.organization_id IS '組織ID';
COMMENT ON COLUMN undecided_as.affiliation.position IS '役職';
COMMENT ON COLUMN undecided_as.affiliation.is_primary IS '主所属フラグ';
COMMENT ON COLUMN undecided_as.affiliation.valid_from IS '有効開始日時';
COMMENT ON COLUMN undecided_as.affiliation.valid_to IS '有効終了日時';
