// このパッケージには @NullMarked を付けない。
// package-info.class が存在すると Hibernate 7.4.15 が EntityManagerFactory の起動時に
// パッケージ名をクラスとして読み込もうとして ClassNotFoundException で失敗するため
// （medium テスト全件で実証済み。詳細は Issue #1144 のサブ Issue を参照）。
package undecided.association.relationshipMgmt.personRole.spi.employee;
