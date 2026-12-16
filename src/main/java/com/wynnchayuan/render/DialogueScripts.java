package com.wynnchayuan.render;

import com.wynnchayuan.game.Game;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

final class DialogueScripts {

    private DialogueScripts() {}

    record Run(String text, String script) {}

    record Seen(String whole, List<Run> runs) {

        static final Seen NONE = new Seen(null, List.of());

        boolean empty() {
            return whole == null && runs.isEmpty();
        }
    }

    private static volatile Seen seen = Seen.NONE;

    static final class Reader {
        private final List<Run> runs = new ArrayList<>();
        private final StringBuilder run = new StringBuilder();
        private String runScript;
        private String whole;
        private boolean mixed;
        private boolean broke;

        void add(String text, Style style) {
            if (DialogueLayout.offsetOf(text) != null) {
                broke = true;
                return;
            }
            if (!DialogueFonts.readable(text)) {
                return;
            }
            String script = DialogueLook.script(style);
            if (!mixed) {
                if (script == null || (whole != null && !whole.equals(script))) {
                    mixed = true;
                    whole = null;
                } else {
                    whole = script;
                }
            }
            if (script == null || !script.equals(runScript)) {
                close();
                runScript = script;
            } else if (broke && !run.isEmpty() && run.charAt(run.length() - 1) != ' '
                    && !text.startsWith(" ")) {
                run.append(' ');
            }
            broke = false;
            if (script != null) {
                run.append(text);
            }
        }

        private void close() {
            String text = run.toString().strip();
            if (runScript != null && worth(text)) {
                runs.add(new Run(text, runScript));
            }
            run.setLength(0);
            runScript = null;
        }

        Seen done() {
            close();
            return new Seen(mixed ? null : whole, List.copyOf(runs));
        }
    }

    static boolean note(Reader reader) {
        Seen now = reader.done();
        if (now.equals(seen)) {
            return false;
        }
        seen = now;
        return true;
    }

    static void forget() {
        seen = Seen.NONE;
    }

    static Component forPanel(Component line) {
        Seen now = seen;
        if (line == null || now.empty()) {
            return line;
        }
        String flat = line.getString();
        String[] marks = new String[flat.length()];
        if (now.whole() != null) {
            Arrays.fill(marks, now.whole());
        } else {
            for (Run each : now.runs()) {
                for (int at = flat.indexOf(each.text()); at >= 0;
                        at = flat.indexOf(each.text(), at + each.text().length())) {
                    Arrays.fill(marks, at, at + each.text().length(), each.script());
                }
            }
        }
        MutableComponent out = Component.empty();
        int[] pos = {0};
        Game.get().visit(line, (style, text) -> {
            int from = 0;
            for (int k = 1; k <= text.length(); k++) {
                boolean cut = k == text.length()
                        || !Objects.equals(markAt(marks, text, pos[0], k), markAt(marks, text, pos[0], from));
                if (cut) {
                    String script = markAt(marks, text, pos[0], from);
                    Style worn = script == null ? style : style.withFont(DialogueLook.panelFont(script));
                    out.append(Component.literal(text.substring(from, k)).withStyle(worn));
                    from = k;
                }
            }
            pos[0] += text.length();
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    private static String markAt(String[] marks, String text, int base, int k) {
        char c = text.charAt(k);
        return c >= 0x20 && c < 0x7F ? marks[base + k] : null;
    }

    private static boolean worth(String text) {
        return text.length() >= 2 && text.chars().anyMatch(Character::isLetter);
    }
}
