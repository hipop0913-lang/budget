package kr.co.pocketledger;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/* loaded from: classes.dex */
final class ImportedAsset {
    ImportedAsset() {
    }

    static String match(List<Asset> list, String str) {
        String normalize = normalize(str);
        String str2 = "";
        for (Asset asset : list) {
            String normalize2 = normalize(asset.name);
            if (!asset.hidden && !asset.archived && normalize2.length() >= 3 && !Arrays.asList("미지정", "현금", "은행", "기타", "신용카드", "체크카드").contains(normalize2) && normalize.contains(normalize2)) {
                if (!str2.isEmpty()) {
                    return "";
                }
                str2 = asset.name;
            }
        }
        return str2;
    }

    private static String normalize(String str) {
        return str == null ? "" : str.toLowerCase(Locale.ROOT).replaceAll("[\\s()\\[\\]_-]", "");
    }
}
