package undecided.agiloom.requirementBacklog.spi;

import org.jspecify.annotations.Nullable;

/**
 * ES-03 から取得した関連付け候補1件（UC-BL-025、Issue #1131）。
 *
 * @param linkType 種別
 * @param identifier 識別子（コミットSHA、ブランチ名、PR番号）
 * @param title 表示用タイトル
 * @param url ソース管理システム上のURL。ブランチの場合は null
 */
public record SourceControlCandidate(
    SourceControlLinkType linkType,
    String identifier,
    @Nullable String title,
    @Nullable String url) {}
