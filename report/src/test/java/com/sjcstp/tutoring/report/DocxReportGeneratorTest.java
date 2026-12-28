package com.sjcstp.tutoring.report;

import static com.sjcstp.tutoring.report.ReportProgram.FRESHMAN_SW;
import static com.sjcstp.tutoring.report.ReportProgram.STUDENT_LEARNING;
import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFPictureData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTInline;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTbl;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTc;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STMerge;

class DocxReportGeneratorTest {

    private static final Person TUTOR = new Person("김튜터", "20230001", "컴퓨터공학과", 3);
    private final ReportGenerator generator = new DocxReportGenerator();

    // ---- 주간

    @Test
    void 재학생_주간_모든_칸을_원본_표기로_채운다() {
        Doc doc = open(generator.weekly(new Weekly(STUDENT_LEARNING).build()));
        CTTbl t = doc.table(0);
        assertThat(row(t, 0)).containsExactly("팀 명", "알고리즘팀", "작성자", "김튜터");
        assertThat(row(t, 1)).containsExactly("참석자", "김튜터", "튜티1", "튜티2");
        assertThat(row(t, 2)).containsExactly("", "튜티3", "", "");
        assertThat(row(t, 3)).containsExactly("모임날짜", "2025. 3. 13.(목)", "시간", "온라인", "-", "차수", "1차");
        assertThat(row(t, 4)).containsExactly("", "", "", "오프라인", "15:00~16:30 (90분)", "", "");
        assertThat(row(t, 5)).containsExactly("모임장소", "학술정보원 스터디룸7");
        assertThat(row(t, 6)).containsExactly("학습방식", "문제 풀이\n질문");
        assertThat(row(t, 7).get(1)).isEqualTo("교재 2판");
        assertThat(row(t, 8).get(2)).isEqualTo("정렬\n- 퀵 정렬\n- 병합 정렬");
        assertThat(row(t, 9).get(2)).isEqualTo("분할 정복을 이해함");
        assertThat(row(t, 10).get(2)).isEqualTo("시간이 부족함");
        doc.assertClean();
    }

    @Test
    void 온라인이면_시간_줄과_장소가_바뀐다() {
        Weekly w = new Weekly(STUDENT_LEARNING);
        w.online = true;
        w.place = null;
        w.onlineTool = "Zoom";
        CTTbl t = open(generator.weekly(w.build())).table(0);
        assertThat(row(t, 3).get(4)).isEqualTo("15:00~16:30 (90분)");
        assertThat(row(t, 4).get(4)).isEqualTo("-");
        assertThat(row(t, 5).get(1)).isEqualTo("온라인 (Zoom)");
        w.onlineTool = null;
        assertThat(row(open(generator.weekly(w.build())).table(0), 5).get(1)).isEqualTo("온라인");
        w.program = FRESHMAN_SW;
        t = open(generator.weekly(w.build())).table(0);
        assertThat(row(t, 2).get(2)).isEqualTo("온라인");
        assertThat(row(t, 3).get(2)).isEqualTo("-");
    }

    @Test
    void 신입생SW_주간_모든_칸을_원본_표기로_채운다() {
        Doc doc = open(generator.weekly(new Weekly(FRESHMAN_SW).build()));
        CTTbl t = doc.table(0);
        assertThat(t.sizeOfTrArray()).isEqualTo(23);
        assertThat(row(t, 0)).containsExactly("창의나눔튜터링 (신입생SW역량) 주간 학습보고서");
        assertThat(row(t, 1)).containsExactly("팀명", "알고리즘팀", "활동일시", "2025.03.13. (15:00~16:30)");
        assertThat(row(t, 2)).containsExactly("학습방법\n(장소)", "온라인", "-", "차수", "1차");
        assertThat(row(t, 3)).containsExactly("", "오프라인", "학술정보원 스터디룸7", "", "");
        assertThat(row(t, 7)).containsExactly("1", "컴퓨터공학과", "김튜터");
        assertThat(row(t, 10)).containsExactly("4", "학과3", "튜티3");
        assertThat(row(t, 11)).containsExactly("5", "", "");
        assertThat(row(t, 16)).containsExactly("활동 평가", "튜터 김튜터", "설명을 천천히");
        assertThat(row(t, 17)).containsExactly("", "튜티 튜티1", "반복문이 어려웠음");
        assertThat(row(t, 18)).containsExactly("", "", "");
        assertThat(row(t, 21)).containsExactly("다음 차주 활동계획", "그래프");
        assertThat(row(t, 22)).containsExactly("활동사진", "", "");
        doc.assertClean();
    }

    @Test
    void 시각은_서울_기준이라_UTC_와_날짜가_달라질_수_있다() {
        Weekly w = new Weekly(STUDENT_LEARNING);
        w.start = Instant.parse("2026-08-31T15:30:00Z");
        w.end = Instant.parse("2026-08-31T17:00:00Z");
        assertThat(row(open(generator.weekly(w.build())).table(0), 3).get(1)).isEqualTo("2026. 9. 1.(화)");
        w.program = FRESHMAN_SW;
        assertThat(row(open(generator.weekly(w.build())).table(0), 1).get(3)).isEqualTo("2026.09.01. (00:30~02:00)");
    }

    @ParameterizedTest
    @CsvSource({"STUDENT_LEARNING,1,12", "STUDENT_LEARNING,6,12", "STUDENT_LEARNING,7,13", "STUDENT_LEARNING,9,13",
            "STUDENT_LEARNING,10,14", "FRESHMAN_SW,1,23", "FRESHMAN_SW,5,23", "FRESHMAN_SW,9,27"})
    void 참석자가_칸보다_많으면_행을_늘린다(ReportProgram program, int attendees, int rows) {
        Weekly w = new Weekly(program);
        w.attendees = people(attendees);
        Doc doc = open(generator.weekly(w.build()));
        CTTbl t = doc.table(0);
        assertThat(t.sizeOfTrArray()).isEqualTo(rows);
        String all = doc.text();
        for (Person p : w.attendees) assertThat(all).contains(p.name());
        doc.assertClean();
    }

    @Test
    void 활동평가가_많으면_행을_늘린다() {
        Weekly w = new Weekly(FRESHMAN_SW);
        w.evaluations = IntStream.rangeClosed(1, 8)
                .mapToObj(i -> new WeeklyReportData.TuteeEvaluation("튜티" + i, "평가" + i)).toList();
        Doc doc = open(generator.weekly(w.build()));
        assertThat(doc.table(0).sizeOfTrArray()).isEqualTo(27);
        assertThat(row(doc.table(0), 24)).containsExactly("", "튜티 튜티8", "평가8");
        doc.assertClean();
    }

    // ---- 결과

    @ParameterizedTest
    @EnumSource(ReportProgram.class)
    void 결과보고서_차시와_튜티_수에_맞춰_행을_조정한다(ReportProgram program) {
        for (int sessions : new int[] {0, 1, 2, 12, 20}) {
            for (int tutees : new int[] {0, 1, 2, 4, 8}) {
                Doc doc = open(generator.result(result(program, sessions, tutees, 60 * sessions)));
                boolean sw = program == FRESHMAN_SW;
                CTTbl members = doc.table(1);
                assertThat(members.sizeOfTrArray()).isEqualTo((sw ? 4 : 5) + tutees);
                CTTbl rows = doc.table(sw ? 3 : 2);
                assertThat(rows.sizeOfTrArray()).isEqualTo(5 + sessions);
                CTTbl scores = doc.table(sw ? 4 : 3);
                assertThat(scores.sizeOfTrArray()).isEqualTo((sw ? 9 : 6) + tutees);
                String all = doc.text();
                assertThat(count(all, sw ? "팀   원" : "팀 원 :")).isEqualTo(tutees);
                // 표의 맨 아래 테두리는 행 수와 상관없이 실선이다
                for (CTTc c : last(members).getTcList()) {
                    assertThat(c.getTcPr().getTcBorders().getBottom().getVal()).isEqualTo(STBorder.SINGLE);
                }
                doc.assertClean();
            }
        }
    }

    @Test
    void 재학생_결과_값과_빈칸() {
        Doc doc = open(generator.result(result(STUDENT_LEARNING, 2, 2, 150)));
        assertThat(row(doc.table(1), 0)).containsExactly("팀 명", "알고리즘팀");
        assertThat(row(doc.table(1), 1)).containsExactly("과목명", "자료구조");
        assertThat(row(doc.table(1), 4)).containsExactly("튜터(Tutor)", "김튜터", "20230001", "3", "컴퓨터공학과");
        assertThat(row(doc.table(1), 6)).containsExactly("튜티(Tutee)", "튜티2", "2026002", "", "학과2");
        CTTbl t = doc.table(2);
        assertThat(row(t, 0)).containsExactly("팀 명", "알고리즘팀", "과 목 명", "자료구조");
        assertThat(row(t, 1).get(1)).isEqualTo("2026년 9월 1일 ~ 2026년 12월 1일");
        assertThat(row(t, 2).get(1)).isEqualTo("총 ( 2 ) 차 ( 2시간 30분 )");
        assertThat(row(t, 4)).containsExactly("", "1차", "9.1(화)\n10:00~12:30", "학술정보원", "퀴즈", "주제1");
        assertThat(row(t, 5)).containsExactly("", "2차", "9.2(수)\n10:00~12:30", "온라인\nZoom", "퀴즈", "주제2");
        assertThat(row(t, 6).get(1)).isEqualTo("총 2시간 30분, 총 2회 진행 완료");
        CTTbl e = doc.table(3);
        assertThat(row(e, 0).get(1)).isEmpty();
        assertThat(row(e, 1).get(1)).isEmpty();
        assertThat(row(e, 2).get(1)).isEmpty();
        assertThat(row(e, 5)).containsExactly("", "튜티1", "학과1", "1", "0", "", "", "", "", "");
        assertThat(row(e, 6)).containsExactly("", "튜티2", "학과2", "", "1", "", "", "", "", "");
        assertThat(row(e, 7).get(1)).isEqualTo("    년    월    일\n튜터 : ");
        assertThat(doc.text()).contains("팀대표 :             ()");
    }

    @Test
    void 신입생SW_결과_값과_빈칸() {
        Doc doc = open(generator.result(result(FRESHMAN_SW, 2, 2, 180)));
        assertThat(row(doc.table(1), 0)).containsExactly("팀  명", "알고리즘팀");
        assertThat(row(doc.table(1), 3)).containsExactly("튜터(Tutor)", "김튜터", "20230001", "3", "컴퓨터공학과");
        assertThat(row(doc.table(2), 0)).containsExactly("팀    장", ":", "(자필서명 必)");
        assertThat(row(doc.table(2), 2)).containsExactly("팀   원", ":", "(자필서명 必)");
        CTTbl t = doc.table(3);
        assertThat(row(t, 2).get(1)).isEqualTo("총 ( 2 ) 차 ( 3 )시간");
        assertThat(row(t, 5)).containsExactly("", "2차", "9.2(수)\n10:00~12:30", "온라인\nZoom", "퀴즈", "주제2");
        assertThat(row(t, 6).get(1)).isEqualTo("총 3시간, 총 2회 진행 완료");
        CTTbl e = doc.table(4);
        assertThat(row(e, 0)).containsExactly("최종\n학습성과", "", "");
        for (int r = 1; r <= 4; r++) assertThat(row(e, r).get(1)).isEmpty();
        assertThat(row(e, 7)).containsExactly("", "튜티1", "학과1", "1", "0", "", "", "", "", "");
        assertThat(row(e, 9)).containsExactly("우수 튜티 추천", "", "", "", "");
        assertThat(row(e, 10).get(1)).isEqualTo("    년    월    일\n튜터 :               (자필서명 必) ");
        assertThat(doc.text()).doesNotContain("2024년", "김세종", "85%");
    }

    @Test
    void 종료된_회차가_없으면_학습_기간을_비운다() {
        ResultReportData d = new ResultReportData(FRESHMAN_SW, "팀", null, TUTOR, List.of(), null, null, 0, 0, List.of());
        CTTbl t = open(generator.result(d)).table(3);
        assertThat(row(t, 1).get(1)).isEqualTo("년    월    일 ~      년    월    일");
        assertThat(row(t, 2).get(1)).isEqualTo("총 ( 0 ) 차 ( 0 )시간");
    }

    // ---- 소감문

    @Test
    void 소감문은_인적사항만_채운다() {
        Doc doc = open(generator.essay(new EssayData("27-1", "알고리즘팀", new Person("이튜티", "20270001", "소프트웨어학과", 1))));
        CTTbl t = doc.table(0);
        assertThat(doc.text()).contains("『 27-1 창의나눔튜터링(신입생SW역량) 』");
        assertThat(row(t, 0)).containsExactly("학과", "소프트웨어학과", "학년", "1");
        assertThat(row(t, 1)).containsExactly("학번", "20270001", "팀명 / 이름", "알고리즘팀 / 이튜티");
        for (int r = 3; r <= 9; r += 2) assertThat(row(t, r)).containsExactly("");
        doc.assertClean();
        assertThat(open(generator.essay(new EssayData(null, "팀", new Person("이", "1", null, null)))).text())
                .contains("『 창의나눔튜터링(신입생SW역량) 』").doesNotContain("null");
    }

    // ---- 이상한 입력

    @ParameterizedTest
    @EnumSource(ReportProgram.class)
    void 템플릿_문법과_특수문자를_글자_그대로_쓴다(ReportProgram program) {
        String nasty = "{{teamName}} {{@groupPhoto}} {{?a}} {{/a}} {{row0.no}} ${x} [name]\r\n<w:p>&amp; & \"'</w:t>\n😀👨‍👩‍👧 한글\t탭  두칸 ]]>";
        String expected = nasty.replace("\r\n", "\n");
        Weekly w = new Weekly(program);
        w.team = nasty;
        w.content = nasty;
        w.evaluations = List.of(new WeeklyReportData.TuteeEvaluation("{{evaluation1.who}}", nasty));
        Doc weekly = open(generator.weekly(w.build()));
        int contentRow = program == FRESHMAN_SW ? 14 : 8;
        assertThat(row(weekly.table(0), contentRow).get(2)).isEqualTo("정렬\n" + expected);
        weekly.assertStructure();

        Person p = new Person(nasty, "{{x}}", nasty, 1);
        ResultReportData.Row r = new ResultReportData.Row(1, at(9, 1, 10, 0), at(9, 1, 12, 30), true, null, nasty, nasty, nasty);
        Doc result = open(generator.result(new ResultReportData(program, nasty, nasty, p,
                List.of(new ResultReportData.Tutee(p, 0)), at(9, 1, 10, 0), at(9, 1, 12, 30), 1, 150, List.of(r))));
        assertThat(row(result.table(program == FRESHMAN_SW ? 3 : 2), 4).getLast()).isEqualTo(expected);
        result.assertStructure();

        Doc essay = open(generator.essay(new EssayData("{{title}}", nasty, p)));
        assertThat(row(essay.table(0), 0).get(1)).isEqualTo(expected);
        essay.assertStructure();
    }

    @Test
    void XML_에_쓸_수_없는_글자는_빼고_나머지는_남긴다() {
        Weekly w = new Weekly(STUDENT_LEARNING);
        w.content = "가\u0000\u0008\u001B나\uD800다\uFFFF라\u000B마\u2028바";
        Doc doc = open(generator.weekly(w.build()));
        assertThat(row(doc.table(0), 8).get(2)).isEqualTo("정렬\n가나다라\n마\n바");
    }

    @Test
    void 긴_글과_많은_줄도_모두_들어간다() {
        Weekly w = new Weekly(FRESHMAN_SW);
        w.content = "가나다라 ".repeat(4000) + "\n".repeat(300) + "끝";
        w.achievements = "a".repeat(10_000);
        Doc doc = open(generator.weekly(w.build()));
        assertThat(row(doc.table(0), 14).get(2)).isEqualTo("정렬\n" + w.content);
        assertThat(row(doc.table(0), 15).get(2)).isEqualTo(w.achievements);
        doc.assertClean();
    }

    @Test
    void 비어_있는_값은_null_이라고_쓰지_않는다() {
        for (ReportProgram program : ReportProgram.values()) {
            Weekly w = new Weekly(program);
            w.learningMethod = w.textbook = w.topic = w.content = w.achievements = w.suggestions = w.nextPlan = w.place = null;
            Doc doc = open(generator.weekly(w.build()));
            assertThat(doc.text()).doesNotContain("null");
            doc.assertClean();
        }
    }

    // ---- 사진

    @ParameterizedTest
    @CsvSource({"4000,3000", "3000,4000", "6000,500", "40,30"})
    void 사진은_비율을_지켜_칸_안에_들어간다(int width, int height) throws Exception {
        for (ReportProgram program : ReportProgram.values()) {
            Weekly w = new Weekly(program);
            w.groupPhoto = image(width, height, "jpg");
            w.contentPhoto = image(height, width, "png");
            byte[] file = generator.weekly(w.build());
            assertThat(file.length).isLessThan(1_500_000);
            Doc doc = open(file);
            doc.assertClean();
            assertThat(doc.document.getAllPictures()).hasSize(2);
            CTRow photos = last(doc.table(0));
            int cells = photos.sizeOfTcArray();
            for (int i : new int[] {cells - 2, cells - 1}) {
                CTTc cell = photos.getTcArray(i);
                CTInline inline = cell.getPArray(0).getRList().stream()
                        .filter(r -> r.sizeOfDrawingArray() > 0).findFirst().orElseThrow().getDrawingArray(0).getInlineArray(0);
                double cx = inline.getExtent().getCx();
                double cy = inline.getExtent().getCy();
                double ratio = i == cells - 2 ? (double) width / height : (double) height / width;
                assertThat(cx / cy).isCloseTo(ratio, org.assertj.core.data.Percentage.withPercentage(4));
                // 1 twip = 635 EMU, 칸 안쪽 여백은 좌우 102, 위아래 28
                double cellWidth = ((Number) cell.getTcPr().getTcW().getW()).doubleValue() - 204;
                double cellHeight = ((Number) photos.getTrPr().getTrHeightArray(0).getVal()).doubleValue() - 56;
                assertThat(cx / 635).isLessThanOrEqualTo(cellWidth);
                assertThat(cy / 635).isLessThanOrEqualTo(cellHeight);
            }
            for (XWPFPictureData p : doc.document.getAllPictures()) {
                BufferedImage stored = ImageIO.read(new ByteArrayInputStream(p.getData()));
                assertThat(Math.max(stored.getWidth(), stored.getHeight())).isLessThanOrEqualTo(1200);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"20000,1000", "1000,20000", "8000,6000"})
    void 한쪽만_아주_긴_사진도_필요한_크기의_2배쯤까지만_펼친다(int width, int height) throws Exception {
        Photo.Box box = new Photo.Box(300, 370);
        BufferedImage read = Photo.read(image(width, height, "png"), box);
        double needed = 3 * Math.min((double) box.width() / width, (double) box.height() / height);
        assertThat(read.getWidth()).isBetween((int) (width * needed), (int) (width * needed * 3));
        assertThat(read.getHeight()).isBetween((int) (height * needed), (int) (height * needed * 3) + 1);
    }

    @Test
    void 사진이_없거나_깨졌으면_빈칸이다() {
        Weekly w = new Weekly(FRESHMAN_SW);
        w.groupPhoto = "이미지가 아님".getBytes();
        w.contentPhoto = new byte[0];
        Doc doc = open(generator.weekly(w.build()));
        assertThat(doc.document.getAllPictures()).isEmpty();
        assertThat(row(doc.table(0), 22)).containsExactly("활동사진", "", "");
        doc.assertClean();
    }

    // ---- 템플릿, 동시 실행

    @ParameterizedTest
    @ValueSource(strings = {"student-learning-weekly", "student-learning-result", "freshman-sw-weekly", "freshman-sw-result", "freshman-sw-essay"})
    void 템플릿에_개인정보와_예시_이름이_없다(String name) throws IOException {
        StringBuilder all = new StringBuilder();
        try (ZipInputStream zip = new ZipInputStream(getClass().getResourceAsStream("/report-templates/" + name + ".docx"))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                assertThat(e.getName()).isNotEqualTo("docProps/custom.xml");
                all.append(new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        assertThat(all).doesNotContain("세종", "율곡", "dc:creator", "lastModifiedBy", "Grammarly", "315F97", "1C3D62", "w:rsid");
    }

    @Test
    void 만든_파일의_속성에_작성자가_없다() throws Exception {
        XWPFDocument d = open(generator.weekly(new Weekly(STUDENT_LEARNING).build())).document;
        assertThat(d.getProperties().getCoreProperties().getCreator()).isNullOrEmpty();
        assertThat(d.getProperties().getCoreProperties().getLastModifiedByUser()).isNullOrEmpty();
    }

    @Test
    void 여러_스레드가_함께_써도_섞이지_않는다() throws Exception {
        try (var pool = Executors.newFixedThreadPool(8)) {
            List<Callable<String>> jobs = IntStream.range(0, 40).<Callable<String>>mapToObj(i -> () -> {
                Weekly w = new Weekly(i % 2 == 0 ? STUDENT_LEARNING : FRESHMAN_SW);
                w.team = "팀" + i;
                return row(open(generator.weekly(w.build())).table(0), i % 2).get(1);
            }).toList();
            List<Future<String>> results = pool.invokeAll(jobs);
            for (int i = 0; i < results.size(); i++) assertThat(results.get(i).get()).isEqualTo("팀" + i);
        }
    }

    // ---- 도구

    private static Instant at(int month, int day, int hour, int minute) {
        return ZonedDateTime.of(2026, month, day, hour, minute, 0, 0, java.time.ZoneId.of("Asia/Seoul")).toInstant();
    }

    private static List<Person> people(int n) {
        List<Person> people = new ArrayList<>(List.of(TUTOR));
        for (int i = 1; i < n; i++) people.add(new Person("튜티" + i, "2026" + i, "학과" + i, 1));
        return people;
    }

    private static ResultReportData result(ReportProgram program, int sessions, int tutees, int minutes) {
        return new ResultReportData(program, "알고리즘팀", program == STUDENT_LEARNING ? "자료구조" : null, TUTOR,
                IntStream.rangeClosed(1, tutees).mapToObj(i -> new ResultReportData.Tutee(
                        new Person("튜티" + i, "202600" + i, "학과" + i, i % 2 == 0 ? null : 1), i - 1)).toList(),
                at(9, 1, 10, 0), at(12, 1, 12, 30), sessions, minutes,
                IntStream.rangeClosed(1, sessions).mapToObj(i -> new ResultReportData.Row(i, at(9, i, 10, 0), at(9, i, 12, 30),
                        i % 2 == 0, i % 2 == 0 ? null : "학술정보원", i % 2 == 0 ? "Zoom" : null, "퀴즈", "주제" + i)).toList());
    }

    private static byte[] image(int width, int height, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    private static int count(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }

    private static CTRow last(CTTbl t) {
        return t.getTrArray(t.sizeOfTrArray() - 1);
    }

    private static List<String> row(CTTbl t, int i) {
        return t.getTrArray(i).getTcList().stream().map(DocxReportGeneratorTest::text).toList();
    }

    private static String text(CTTc cell) {
        return cell.getPList().stream().map(p -> {
            StringBuilder s = new StringBuilder();
            p.getRList().forEach(r -> {
                for (int i = 0; i < r.sizeOfTArray(); i++) {
                    if (i > 0 && i <= r.sizeOfTabArray()) s.append('\t');
                    s.append(r.getTArray(i).getStringValue());
                }
            });
            return s.toString();
        }).collect(java.util.stream.Collectors.joining("\n"));
    }

    private static Doc open(byte[] file) {
        try {
            return new Doc(new XWPFDocument(new ByteArrayInputStream(file)));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static final class Doc {
        final XWPFDocument document;
        final List<CTTbl> tables = new ArrayList<>();

        Doc(XWPFDocument document) {
            this.document = document;
            document.getDocument().getBody().getTblList().forEach(this::collect);
        }

        private void collect(CTTbl t) {
            tables.add(t);
            t.getTrList().forEach(r -> r.getTcList().forEach(c -> c.getTblList().forEach(this::collect)));
        }

        /** 겉 표가 먼저, 안쪽 표가 다음 순서 */
        CTTbl table(int i) {
            return tables.get(i);
        }

        String text() {
            StringBuilder s = new StringBuilder();
            document.getParagraphs().forEach(p -> s.append(p.getText()).append('\n'));
            for (CTTbl t : tables) for (int i = 0; i < t.sizeOfTrArray(); i++) s.append(String.join("\n", row(t, i))).append('\n');
            return s.toString();
        }

        void assertClean() {
            assertThat(text()).doesNotContain("{{", "}}");
            assertStructure();
        }

        /** 모든 행의 칸 너비 합이 표와 같고, 이어지는 세로 병합 칸 위에는 같은 자리의 병합 칸이 있다. */
        void assertStructure() {
            for (CTTbl t : tables) {
                int columns = t.getTblGrid().sizeOfGridColArray();
                String[] above = new String[columns];
                for (CTRow r : t.getTrList()) {
                    String[] now = new String[columns];
                    int at = 0;
                    for (CTTc c : r.getTcList()) {
                        CTTcPr pr = c.getTcPr();
                        int span = pr.isSetGridSpan() ? pr.getGridSpan().getVal().intValue() : 1;
                        if (pr.isSetVMerge()) {
                            boolean restart = STMerge.RESTART.equals(pr.getVMerge().getVal());
                            if (!restart) assertThat(above[at]).as("세로 병합 시작 칸").isEqualTo("m" + span);
                            now[at] = "m" + span;
                        }
                        assertThat(c.sizeOfPArray()).as("칸마다 문단이 하나는 있어야 열린다").isPositive();
                        at += span;
                    }
                    assertThat(at).isEqualTo(columns);
                    above = Arrays.copyOf(now, columns);
                }
            }
        }
    }

    private static final class Weekly {
        ReportProgram program;
        String team = "알고리즘팀";
        List<Person> attendees = people(4);
        Instant start = Instant.parse("2025-03-13T06:00:00Z");
        Instant end = Instant.parse("2025-03-13T07:30:00Z");
        boolean online;
        String place = "학술정보원 스터디룸7";
        String onlineTool;
        String learningMethod = "문제 풀이\n질문";
        String textbook = "교재 2판";
        String topic = "정렬";
        String content = "- 퀵 정렬\n- 병합 정렬";
        String achievements = "분할 정복을 이해함";
        String suggestions = "시간이 부족함";
        String nextPlan = "그래프";
        List<WeeklyReportData.TuteeEvaluation> evaluations = List.of(new WeeklyReportData.TuteeEvaluation("튜티1", "반복문이 어려웠음"));
        byte[] groupPhoto;
        byte[] contentPhoto;

        Weekly(ReportProgram program) {
            this.program = program;
        }

        WeeklyReportData build() {
            return new WeeklyReportData(program, team, TUTOR, attendees, 1, start, end, 90, online, place, onlineTool,
                    learningMethod, textbook, topic, content, achievements, suggestions, "설명을 천천히", evaluations,
                    nextPlan, groupPhoto, contentPhoto);
        }
    }
}
