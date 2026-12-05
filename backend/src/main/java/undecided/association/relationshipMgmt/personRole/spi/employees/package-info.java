// このパッケージは旧 spi.employee からリネームした（Issue #1155）。
// 旧名では末尾セグメント employee が親パッケージの Employee クラスと衝突し、
// 大文字小文字を区別しないファイルシステム上で Hibernate がパッケージ名を
// クラス名と誤認して EntityManagerFactory の起動に失敗したため。
@NullMarked
package undecided.association.relationshipMgmt.personRole.spi.employees;

import org.jspecify.annotations.NullMarked;
