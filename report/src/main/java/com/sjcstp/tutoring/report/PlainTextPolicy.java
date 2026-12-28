package com.sjcstp.tutoring.report;

import com.deepoove.poi.policy.AbstractRenderPolicy;
import com.deepoove.poi.render.RenderContext;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.xmlbeans.XmlCursor;
import org.apache.xmlbeans.impl.xb.xmlschema.SpaceAttribute;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTP;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTR;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTText;

/**
 * 입력을 글자 그대로 쓴다. 양쪽 정렬 칸에서 줄바꿈 앞 줄이 벌어지지 않도록 줄마다 문단을 나눈다.
 */
final class PlainTextPolicy extends AbstractRenderPolicy<String> {

    @Override
    public void doRender(RenderContext<String> context) {
        String[] lines = clean(context.getData()).split("\n", -1);
        CTP first = ((XWPFParagraph) context.getRun().getParent()).getCTP();
        int run = first.getRList().indexOf(context.getRun().getCTR());
        List<CTP> paragraphs = new ArrayList<>(List.of(first));
        for (int i = 1; i < lines.length; i++) paragraphs.add(copyAfter(first, paragraphs.getLast()));
        for (int i = 0; i < lines.length; i++) write(paragraphs.get(i).getRArray(run), lines[i]);
    }

    private static CTP copyAfter(CTP source, CTP target) {
        XmlCursor from = source.newCursor();
        XmlCursor to = target.newCursor();
        try {
            to.toEndToken();
            to.toNextToken();
            from.copyXml(to);
            to.toPrevSibling();
            return (CTP) to.getObject();
        } finally {
            from.dispose();
            to.dispose();
        }
    }

    private static void write(CTR run, String line) {
        while (run.sizeOfTArray() > 0) run.removeT(0);
        String[] parts = line.split("\t", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) run.addNewTab();
            CTText text = run.addNewT();
            text.setStringValue(parts[i]);
            text.setSpace(SpaceAttribute.Space.PRESERVE);
        }
    }

    /** 줄바꿈을 \n 으로 통일하고 XML 에 쓸 수 없는 글자를 뺀다. 남겨 두면 Word 가 파일을 열지 못한다. */
    static String clean(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length());
        s.replaceAll("\r\n|[\r\u000B\f\u0085\u2028\u2029]", "\n").codePoints()
                .filter(c -> c == '\n' || c == '\t' || (c >= 0x20 && c < 0xD800) || (c >= 0xE000 && c < 0xFFFE) || c > 0xFFFF)
                .forEach(out::appendCodePoint);
        return out.toString();
    }
}
