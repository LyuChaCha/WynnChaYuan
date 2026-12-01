package com.wynnchayuan.render;

import com.wynnchayuan.translate.ErrorDebug;
import com.wynnchayuan.translate.StatRows;
import com.wynnchayuan.translate.TranslationStore;
import com.wynntils.core.text.StyledText;

import java.util.List;

final class KeptStats {

    private KeptStats() {}

    static boolean[] of(List<StyledText> styled, TranslationStore store) {
        boolean[] kept = new boolean[styled.size()];
        if (!store.statsOriginal()) {
            return kept;
        }
        try {
            String prev = "";
            for (int k = 0; k < styled.size(); k++) {
                String plain = TooltipShape.plainRow(styled.get(k));
                kept[k] = !TooltipShape.continues(prev, plain)
                        && StatRows.isStat(styled.get(k), store);
                prev = plain;
            }
        } catch (RuntimeException e) {
            ErrorDebug.note("KeptStats#of", null, e);
            return new boolean[styled.size()];
        }
        return kept;
    }

    static int freeRun(boolean[] kept, int from, int limit) {
        int end = from;
        while (end < kept.length && end - from < limit && !kept[end]) {
            end++;
        }
        return end - from;
    }
}
