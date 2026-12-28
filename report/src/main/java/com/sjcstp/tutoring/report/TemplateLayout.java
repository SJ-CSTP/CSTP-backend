package com.sjcstp.tutoring.report;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTP;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTR;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTbl;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTc;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcBorders;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTText;

/**
 * 값을 채우기 전에 템플릿의 행과 문단 수를 맞춘다. {{묶음.이름}} 이 든 행이 견본이고,
 * i 번째 행의 표식을 {{묶음i.이름}} 으로 바꾼 뒤 그 값을 model 에 넣는다.
 */
final class TemplateLayout {

    private static final Pattern GAP = Pattern.compile("\\{\\{gap\\.(\\d+)}}");

    private final List<CTTbl> tables = new ArrayList<>();
    private final Map<String, Object> model;

    TemplateLayout(XWPFDocument document, Map<String, Object> model) {
        this.model = model;
        document.getDocument().getBody().getTblList().forEach(this::collect);
    }

    private void collect(CTTbl table) {
        tables.add(table);
        for (CTRow row : table.getTrList())
            for (CTTc cell : row.getTcList()) cell.getTblList().forEach(this::collect);
    }

    /** 견본 행은 테두리가 다른 [첫 행, 가운데 행, 마지막 행] 이거나 그 일부다. 없는 자리는 이웃 견본을 쓴다. */
    void repeatRows(String group, List<Map<String, Object>> items) {
        for (CTTbl table : tables) {
            int first = 0;
            while (first < table.sizeOfTrArray() && !tagged(table.getTrArray(first), group)) first++;
            List<CTRow> samples = new ArrayList<>();
            while (first < table.sizeOfTrArray() && tagged(table.getTrArray(first), group)) {
                samples.add((CTRow) table.getTrArray(first).copy());
                table.removeTr(first);
            }
            if (samples.isEmpty()) continue;
            CTRow last = samples.getLast();
            for (int i = 0; i < items.size(); i++) {
                CTRow sample = i == items.size() - 1 ? last : samples.get(i == 0 ? 0 : Math.min(1, samples.size() - 1));
                CTRow row = table.insertNewTr(first + i);
                row.set(sample);
                for (CTTc cell : row.getTcList()) for (CTP p : cell.getPList()) rename(p, group, i);
            }
            if (items.isEmpty() && first > 0 && first == table.sizeOfTrArray()) {
                copyBottomBorders(last, table.getTrArray(first - 1));
            }
        }
        put(group, items);
    }

    void repeatParagraphs(String group, List<Map<String, Object>> items) {
        for (CTTc cell : cells()) {
            for (int at = cell.sizeOfPArray() - 1; at >= 0; at--) {
                if (!textOf(cell.getPArray(at)).contains("{{" + group + ".")) continue;
                CTP sample = (CTP) cell.getPArray(at).copy();
                for (int i = 0; i < items.size(); i++) {
                    CTP p = cell.insertNewP(at + i);
                    p.set(sample);
                    rename(p, group, i);
                }
                cell.removeP(at + items.size());
            }
        }
        put(group, items);
    }

    /** 표지가 한 쪽을 넘지 않게, 튜티가 N 명보다 많으면 {{gap.N}} 빈 줄을 뺀다. */
    void removeGaps(int tutees) {
        Map<String, Object> blanks = new HashMap<>();
        for (CTTc cell : cells()) {
            for (int at = cell.sizeOfPArray() - 1; at >= 0; at--) {
                Matcher gap = GAP.matcher(textOf(cell.getPArray(at)));
                if (!gap.find()) continue;
                if (tutees > Integer.parseInt(gap.group(1))) cell.removeP(at);
                else blanks.put(gap.group(1), "");
            }
        }
        model.put("gap", blanks);
    }

    private void put(String group, List<Map<String, Object>> items) {
        for (int i = 0; i < items.size(); i++) model.put(group + i, items.get(i));
    }

    private List<CTTc> cells() {
        return tables.stream().flatMap(t -> t.getTrList().stream()).flatMap(r -> r.getTcList().stream()).toList();
    }

    private static boolean tagged(CTRow row, String group) {
        return row.getTcList().stream().flatMap(c -> c.getPList().stream())
                .anyMatch(p -> textOf(p).contains("{{" + group + "."));
    }

    private static String textOf(CTP p) {
        StringBuilder text = new StringBuilder();
        for (CTR r : p.getRList()) for (CTText t : r.getTList()) text.append(t.getStringValue());
        return text.toString();
    }

    private static void rename(CTP p, String group, int index) {
        for (CTR r : p.getRList())
            for (CTText t : r.getTList())
                t.setStringValue(t.getStringValue().replace("{{" + group + ".", "{{" + group + index + "."));
    }

    private static void copyBottomBorders(CTRow from, CTRow to) {
        for (int i = 0; i < Math.min(from.sizeOfTcArray(), to.sizeOfTcArray()); i++) {
            CTTcBorders source = from.getTcArray(i).getTcPr().getTcBorders();
            to.getTcArray(i).getTcPr().getTcBorders().setBottom(source.getBottom());
        }
    }
}
