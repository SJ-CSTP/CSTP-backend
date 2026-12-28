package com.sjcstp.tutoring.report;

import com.deepoove.poi.XWPFTemplate;
import com.deepoove.poi.config.Configure;
import com.deepoove.poi.config.GramerSymbol;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

/**
 * 센터 양식 docx 생성. 행 수를 먼저 맞춘 뒤 poi-tl 로 값을 한 번만 채우므로 입력에 든 {{ }} 는 해석되지 않는다.
 * 상태가 없고 템플릿을 매번 새로 열어 스레드 안전하다.
 */
public final class DocxReportGenerator implements ReportGenerator {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME = format("HH:mm");
    private static final DateTimeFormatter WEEKLY_DATE = format("yyyy. M. d.(E)");
    private static final DateTimeFormatter SW_WEEKLY_DATE = format("yyyy.MM.dd.");
    private static final DateTimeFormatter ROW_DATE = format("M.d(E)");
    private static final DateTimeFormatter PERIOD_DATE = format("yyyy년 M월 d일");

    private static final int STUDENT_ATTENDEE_COLUMNS = 3;
    private static final int STUDENT_ATTENDEE_ROWS = 2;
    private static final int SW_ATTENDEE_ROWS = 5;
    private static final int SW_EVALUATION_ROWS = 5;

    private static final Person EMPTY = new Person("", "", "", null);

    // 사진 칸의 안쪽 크기(96dpi 픽셀)
    private static final Photo.Box STUDENT_GROUP_PHOTO = new Photo.Box(224, 203);
    private static final Photo.Box STUDENT_CONTENT_PHOTO = new Photo.Box(261, 203);
    private static final Photo.Box SW_PHOTO = new Photo.Box(300, 370);

    @Override
    public byte[] weekly(WeeklyReportData d) {
        boolean sw = d.program() == ReportProgram.FRESHMAN_SW;
        String time = timeRange(d.startedAt(), d.endedAt());
        Map<String, Object> model = new HashMap<>();
        model.put("teamName", d.teamName());
        model.put("sessionNo", d.sessionNumber() + "차");
        model.put("learningMethod", d.learningMethod());
        model.put("textbook", d.textbook());
        model.put("content", joinLines(d.topic(), d.content()));
        model.put("achievements", d.achievements());
        if (sw) {
            model.put("dateTime", SW_WEEKLY_DATE.format(d.startedAt()) + " (" + time + ")");
            model.put("onlinePlace", d.online() ? (isBlank(d.onlineTool()) ? "온라인" : d.onlineTool()) : "-");
            model.put("offlinePlace", d.online() ? "-" : d.place());
            model.put("nextPlan", d.nextPlan());
            model.put("groupPhoto", Photo.fit(d.groupPhoto(), SW_PHOTO));
            model.put("contentPhoto", Photo.fit(d.contentPhoto(), SW_PHOTO));
        } else {
            String timeAndMinutes = time + " (" + d.durationMinutes() + "분)";
            model.put("author", d.author().name());
            model.put("date", WEEKLY_DATE.format(d.startedAt()));
            model.put("onlineTime", d.online() ? timeAndMinutes : "-");
            model.put("offlineTime", d.online() ? "-" : timeAndMinutes);
            model.put("place", d.online() ? onlinePlace(d.onlineTool(), " (", ")") : d.place());
            model.put("suggestions", d.suggestions());
            model.put("groupPhoto", Photo.fit(d.groupPhoto(), STUDENT_GROUP_PHOTO));
            model.put("contentPhoto", Photo.fit(d.contentPhoto(), STUDENT_CONTENT_PHOTO));
        }
        return render(sw ? "freshman-sw-weekly" : "student-learning-weekly", model, layout -> {
            if (sw) {
                layout.repeatRows("attendee", swAttendees(d.attendees()));
                layout.repeatRows("evaluation", evaluations(d));
            } else {
                layout.repeatRows("attendee", studentAttendees(d.attendees()));
            }
        });
    }

    @Override
    public byte[] result(ResultReportData d) {
        boolean sw = d.program() == ReportProgram.FRESHMAN_SW;
        Map<String, Object> model = new HashMap<>();
        model.put("teamName", d.teamName());
        if (!sw) model.put("subject", d.subject());
        model.put("tutor", person(d.tutor()));
        model.put("period", d.periodStart() == null || d.periodEnd() == null
                ? "년    월    일 ~      년    월    일"
                : PERIOD_DATE.format(d.periodStart()) + " ~ " + PERIOD_DATE.format(d.periodEnd()));
        int minutes = d.totalMinutes() % 60;
        String hours = String.valueOf(d.totalMinutes() / 60);
        model.put("total", "총 ( " + d.totalSessions() + " ) 차 ( "
                + (minutes == 0 ? hours + " )시간" : hours + "시간 " + minutes + "분 )"));
        model.put("done", "총 " + hours + "시간" + (minutes == 0 ? "" : " " + minutes + "분")
                + ", 총 " + d.totalSessions() + "회 진행 완료");

        List<Map<String, Object>> tutees = d.tutees().stream().map(t -> person(t.person())).toList();
        List<Map<String, Object>> scores = d.tutees().stream().map(t -> {
            Map<String, Object> row = person(t.person());
            row.put("absences", String.valueOf(t.absences()));
            return row;
        }).toList();
        List<Map<String, Object>> signs = Collections.nCopies(tutees.size(), Map.of("mark", ""));
        return render(sw ? "freshman-sw-result" : "student-learning-result", model, layout -> {
            layout.repeatRows("tutee", tutees);
            layout.repeatRows("score", scores);
            layout.repeatRows("row", d.rows().stream().map(DocxReportGenerator::resultRow).toList());
            if (sw) layout.repeatRows("signRow", signs);
            else layout.repeatParagraphs("signLine", signs);
            layout.removeGaps(tutees.size());
        });
    }

    @Override
    public byte[] essay(EssayData d) {
        Map<String, Object> model = person(d.tutee());
        model.put("title", "『 " + (isBlank(d.semester()) ? "" : d.semester() + " ") + "창의나눔튜터링(신입생SW역량) 』");
        model.put("teamAndName", d.teamName() + " / " + d.tutee().name());
        return render("freshman-sw-essay", model, layout -> {});
    }

    private interface LayoutStep {
        void apply(TemplateLayout layout);
    }

    private static byte[] render(String template, Map<String, Object> model, LayoutStep step) {
        String path = "/report-templates/" + template + ".docx";
        try (InputStream in = DocxReportGenerator.class.getResourceAsStream(path);
                XWPFDocument document = new XWPFDocument(in);
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            step.apply(new TemplateLayout(document, model));
            // 템플릿과 값이 어긋나면 빈칸으로 넘기지 않고 실패하게 한다
            Configure config = Configure.builder()
                    .useDefaultEL(true)
                    .addPlugin(GramerSymbol.TEXT.getSymbol(), new PlainTextPolicy())
                    .build();
            try (XWPFTemplate rendered = XWPFTemplate.compile(document, config).render(model)) {
                rendered.write(out);
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("보고서 파일을 만들지 못했습니다: " + template, e);
        }
    }

    private static List<Map<String, Object>> studentAttendees(List<Person> attendees) {
        int rows = Math.max(STUDENT_ATTENDEE_ROWS, Math.ceilDiv(attendees.size(), STUDENT_ATTENDEE_COLUMNS));
        List<Map<String, Object>> result = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            Map<String, Object> row = new HashMap<>();
            for (int c = 0; c < STUDENT_ATTENDEE_COLUMNS; c++) {
                int i = r * STUDENT_ATTENDEE_COLUMNS + c;
                row.put("name" + (c + 1), i < attendees.size() ? attendees.get(i).name() : "");
            }
            result.add(row);
        }
        return result;
    }

    private static List<Map<String, Object>> swAttendees(List<Person> attendees) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < Math.max(SW_ATTENDEE_ROWS, attendees.size()); i++) {
            Map<String, Object> row = i < attendees.size() ? person(attendees.get(i)) : person(EMPTY);
            row.put("no", String.valueOf(i + 1));
            result.add(row);
        }
        return result;
    }

    private static List<Map<String, Object>> evaluations(WeeklyReportData d) {
        List<Map<String, Object>> result = new ArrayList<>();
        result.add(evaluation("튜터 " + d.author().name(), d.tutorEvaluation()));
        d.tuteeEvaluations().forEach(e -> result.add(evaluation("튜티 " + e.name(), e.text())));
        while (result.size() < SW_EVALUATION_ROWS) result.add(evaluation("", ""));
        return result;
    }

    private static Map<String, Object> evaluation(String who, String text) {
        Map<String, Object> row = new HashMap<>();
        row.put("who", who);
        row.put("text", text);
        return row;
    }

    private static Map<String, Object> resultRow(ResultReportData.Row r) {
        Map<String, Object> row = new HashMap<>();
        row.put("no", r.sessionNumber() + "차");
        row.put("when", ROW_DATE.format(r.startedAt()) + "\n" + timeRange(r.startedAt(), r.endedAt()));
        row.put("place", r.online() ? onlinePlace(r.onlineTool(), "\n", "") : r.place());
        row.put("method", r.learningMethod());
        row.put("topic", r.topic());
        return row;
    }

    private static Map<String, Object> person(Person p) {
        Map<String, Object> map = new HashMap<>();
        map.put("name", p.name());
        map.put("studentId", p.studentId());
        map.put("department", p.department());
        map.put("grade", p.grade() == null ? "" : p.grade().toString());
        return map;
    }

    private static String onlinePlace(String tool, String before, String after) {
        return isBlank(tool) ? "온라인" : "온라인" + before + tool + after;
    }

    private static String joinLines(String first, String second) {
        if (isBlank(first)) return second;
        return isBlank(second) ? first : first + "\n" + second;
    }

    private static String timeRange(Instant start, Instant end) {
        return TIME.format(start) + "~" + TIME.format(end);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static DateTimeFormatter format(String pattern) {
        return DateTimeFormatter.ofPattern(pattern, Locale.KOREAN).withZone(SEOUL);
    }
}
