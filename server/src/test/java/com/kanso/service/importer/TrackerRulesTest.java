package com.kanso.service.importer;

import com.kanso.domain.Phase;
import com.kanso.domain.TestStatus;
import com.kanso.domain.ValidationStatus;
import com.kanso.service.importer.TrackerRules.Derived;
import com.kanso.service.importer.TrackerRules.Log;
import com.kanso.service.importer.TrackerRules.People;
import com.kanso.service.importer.TrackerRules.Stage;
import com.kanso.service.importer.TrackerRules.State;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rules that read Excel release trackers: stage cells, keys, people, dated comment logs and dates without a year. */
class TrackerRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);

    private static Derived derive(String design, String dev, String sit, String uat, String nrt, LocalDate live) {
        return TrackerRules.derive(TrackerRules.stage(design), Stage.UNKNOWN, TrackerRules.stage(dev), TrackerRules.stage(sit),
                TrackerRules.stage(uat), TrackerRules.stage(nrt), live, TODAY);
    }

    @Test
    void stageCellsAreReadAsPercentagesWordsOrPlaceholders() {
        assertEquals(State.DONE, TrackerRules.stage("100%").state());
        assertEquals(State.NOT_STARTED, TrackerRules.stage("0%").state());
        Stage half = TrackerRules.stage("45 %");
        assertEquals(State.IN_PROGRESS, half.state());
        assertEquals(45, half.percentage());
        assertEquals(85, TrackerRules.stage("0.85").percentage(), "a fraction without a percent sign");
        assertEquals(State.NOT_APPLICABLE, TrackerRules.stage("NA").state());
        assertEquals(State.NOT_APPLICABLE, TrackerRules.stage("nr").state());
        assertEquals(State.DONE, TrackerRules.stage("Done").state());
        assertEquals(State.DONE, TrackerRules.stage("22-April Done").state());
        assertEquals(State.NOT_STARTED, TrackerRules.stage("Not started").state());
        assertEquals(State.DONE, TrackerRules.stage("Overall SIT : 100%\n100%-API1").state(), "a percentage inside a longer note");
        assertEquals(State.UNREADABLE, TrackerRules.stage("9/9: waiting for the provider").state());
        assertEquals(State.UNKNOWN, TrackerRules.stage("  ").state());
    }

    @Test
    void phaseAndProgressFollowTheFurthestStartedStage() {
        LocalDate past = LocalDate.of(2026, 5, 20);
        LocalDate future = LocalDate.of(2027, 1, 1);

        Derived deployed = derive("100%", "100%", "100%", "100%", "100%", past);
        assertEquals(Phase.DEPLOYED, deployed.phase());
        assertEquals(100, deployed.progress());
        assertEquals(ValidationStatus.VALIDATED, deployed.validation());
        assertEquals(TestStatus.PASSED, deployed.testStatus());

        Derived ready = derive("100%", "100%", "100%", "100%", "100%", future);
        assertEquals(Phase.READY_FOR_DEPLOYMENT, ready.phase());
        assertEquals(95, ready.progress());
        assertEquals(Phase.DEPLOYED, derive("100%", "100%", "100%", "100%", "", past).phase(), "UAT done and the release date passed");

        Derived uat = derive("100%", "100%", "100%", "50%", "", null);
        assertEquals(Phase.UAT, uat.phase());
        assertEquals(80, uat.progress());
        assertEquals(ValidationStatus.IN_PROGRESS, uat.validation());
        assertEquals(Phase.UAT, derive("100%", "100%", "100%", "100%", "30%", null).phase(), "regression testing still running");

        Derived testing = derive("100%", "100%", "60%", "", "", null);
        assertEquals(Phase.TESTING, testing.phase());
        assertEquals(62, testing.progress());
        assertEquals(TestStatus.IN_PROGRESS, testing.testStatus());
        assertEquals(50, derive("100%", "100%", "", "", "", null).progress(), "development finished, testing not started");

        Derived development = derive("100%", "40%", "", "", "", null);
        assertEquals(Phase.DEVELOPMENT, development.phase());
        assertEquals(32, development.progress());
        assertEquals(20, derive("100%", "", "", "", "", null).progress(), "specification done, development not started");

        Derived design = derive("40%", "", "", "", "", null);
        assertEquals(Phase.DESIGN, design.phase());
        assertEquals(8, design.progress());
    }

    @Test
    void keyIsFoundInsideAnnotatedCellsAndNotInHeaders() {
        assertEquals("ABC-1489", TrackerRules.key("ABC-1489 (Legal UK)"));
        assertEquals("NRM-4137", TrackerRules.key("https://jira.example.test/browse/NRM-4137"));
        assertEquals("DLVY-2857", TrackerRules.key("INC13919164/DLVY-2857"));
        assertEquals("SC-1545", TrackerRules.key("sc-1545"));
        assertNull(TrackerRules.key("JIRA"), "a repeated header cell");
        assertNull(TrackerRules.key("Defect ID"));
        assertNull(TrackerRules.key("VCO JIRA"));
        assertNull(TrackerRules.key("../../etc"));
        assertNull(TrackerRules.key(""));
        assertNull(TrackerRules.key(null));
    }

    @Test
    void assigneeCellsAreReadWithOrWithoutRoleLabels() {
        People labelled = TrackerRules.people("BA: Ana / Dev: Bo / Tester: Cy");
        assertEquals(List.of("Ana"), labelled.analysts());
        assertEquals(List.of("Bo"), labelled.developers());
        assertEquals(List.of("Cy"), labelled.testers());

        People semicolon = TrackerRules.people("Dev ; Bo\nTest : Cy");
        assertEquals(List.of("Bo"), semicolon.developers(), "a semicolon after the label");
        assertEquals(List.of("Cy"), semicolon.testers());
        assertTrue(semicolon.unlabelled().isEmpty(), "the label itself is not a name");

        People primary = TrackerRules.people("BA Primary- Ana\nSecondary: Dee\nDev Primary - Bo\nTest:Cy");
        assertEquals(List.of("Ana", "Dee"), primary.analysts(), "Secondary continues the previous role");
        assertEquals(List.of("Bo"), primary.developers());
        assertEquals(List.of("Cy"), primary.testers());

        assertEquals(List.of("Ana", "Bo", "Cy"), TrackerRules.people("Ana/Bo, Cy").unlabelled());
        People mixed = TrackerRules.people("Gagan\nTester:Satyam");
        assertEquals(List.of("Gagan"), mixed.unlabelled());
        assertEquals(List.of("Satyam"), mixed.testers());
        assertEquals(List.of("Cy"), TrackerRules.people("Dev-Bo\nTester:-Cy").testers(), "a dash after the label");

        assertTrue(TrackerRules.people("BA: \nDev: \nTest:").isEmpty());
        assertTrue(TrackerRules.people("Dev").isEmpty(), "a role word is not a name");
        assertTrue(TrackerRules.people("NA").isEmpty());
    }

    @Test
    void commentCellBecomesDatedEntriesOldestFirst() {
        String cell = "Waiting for the provider\n18/05: NRT completed\n13-05: Final build pending\n- retest needed\n"
                + "3/5 scenarios passed\n05/05\nUAT started\nloose note";
        Log log = TrackerRules.log(cell, YearMonth.of(2020, 5), TODAY);

        assertEquals(3, log.entries().size());
        assertEquals(LocalDate.of(2020, 5, 5), log.entries().get(0).date());
        assertEquals("UAT started\nloose note", log.entries().get(0).text());
        assertEquals(LocalDate.of(2020, 5, 13), log.entries().get(1).date());
        assertEquals("Final build pending\n- retest needed\n3/5 scenarios passed", log.entries().get(1).text(),
                "a fraction at the start of a line is text, not a date");
        assertEquals(LocalDate.of(2020, 5, 18), log.entries().get(2).date());
        assertEquals("NRT completed", log.entries().get(2).text());
        assertEquals("Waiting for the provider", log.undated());
    }

    @Test
    void logDatesWithoutAYearTakeTheTrackingMonthsYearButNeverLieInTheFuture() {
        assertEquals(LocalDate.of(2025, 12, 28), TrackerRules.log("28/12: hotfix", YearMonth.of(2026, 1), TODAY).entries().get(0).date(),
                "December in a January tracker is the year before");
        assertEquals(LocalDate.of(2025, 12, 15), TrackerRules.log("15/12: planned", YearMonth.of(2026, 11), TODAY).entries().get(0).date());
        assertEquals(LocalDate.of(2024, 3, 5), TrackerRules.log("05/03/2024: dated explicitly", YearMonth.of(2026, 11), TODAY).entries().get(0).date());
        assertEquals(1, TrackerRules.log("10/05: same\n10/05: same", YearMonth.of(2020, 5), TODAY).entries().size(), "repeated lines are kept once");
        assertTrue(TrackerRules.log("no dates here", YearMonth.of(2020, 5), TODAY).entries().isEmpty());
    }

    @Test
    void datesAreReadWithAndWithoutAYear() {
        YearMonth sep = YearMonth.of(2026, 9);
        assertEquals(LocalDate.of(2026, 9, 16), TrackerRules.looseDate("16-Sep", sep, false));
        assertEquals(LocalDate.of(2026, 1, 30), TrackerRules.looseDate("1/30/2026 [API 1]", sep, false), "a part above 12 decides the order");
        assertEquals(LocalDate.of(2026, 4, 9), TrackerRules.looseDate("9/4/2026", sep, false));
        assertEquals(LocalDate.of(2026, 9, 4), TrackerRules.looseDate("9/4/2026", sep, true));
        assertEquals(LocalDate.of(2026, 4, 3), TrackerRules.looseDate("27-03-2026\n03-04-2026", sep, false), "the revised date is the last one");
        assertEquals(LocalDate.of(2026, 7, 20), TrackerRules.looseDate("7/20/2026", sep, false));
        assertEquals(LocalDate.of(2026, 4, 22), TrackerRules.looseDate("22-April Done", YearMonth.of(2026, 4), false));
        assertEquals(LocalDate.of(2026, 5, 27), TrackerRules.looseDate("27-05", YearMonth.of(2026, 5), false));
        assertEquals(LocalDate.of(2025, 12, 16), TrackerRules.looseDate("16-Dec", YearMonth.of(2026, 1), false));
        assertEquals(LocalDate.of(2026, 12, 31), TrackerRules.looseDate("2026-12-31", sep, false));
        assertNull(TrackerRules.looseDate("NA", sep, false));
        assertNull(TrackerRules.looseDate("Not started", sep, false));
        assertNull(TrackerRules.looseDate("31/02/2026", sep, false));
        assertTrue(TrackerRules.monthFirst(List.of("7/20/2026", "8/15/2026", "21/07/2026")));
        assertFalse(TrackerRules.monthFirst(List.of("20/07/2026", "9/4/2026")));
    }

    @Test
    void monthIsReadFromSheetFileAndReleaseNames() {
        assertEquals(YearMonth.of(2026, 3), TrackerRules.monthFromName("Release tracker 2026 (March Release 2026)", 2020));
        assertEquals(YearMonth.of(2026, 10), TrackerRules.monthFromName("OCT Release 2- 2026", 2020));
        assertEquals(YearMonth.of(2026, 9), TrackerRules.monthFromName("SEPT Release 2026", 2020));
        assertEquals(YearMonth.of(2026, 3), TrackerRules.monthFromName("Mar-26", 2020));
        assertEquals(YearMonth.of(2020, 6), TrackerRules.monthFromName("June", 2020));
        assertNull(TrackerRules.monthFromName("Retested & Closed", 2020));
        assertNull(TrackerRules.monthFromName("tracker", 2020));
        assertNull(TrackerRules.monthFromName("2.25.9.10", 2020));
    }

    @Test
    void phaseIsReadFromFreeTextWithoutBeingFooledByNegations() {
        assertEquals(Phase.CLOSED, TrackerRules.phaseFromText("Retested and closed"));
        assertEquals(Phase.CLOSED, TrackerRules.phaseFromText("Closed as its not a bug"));
        assertEquals(Phase.CLOSED, TrackerRules.phaseFromText("Issue has been resolved, JIRA to be closed"));
        assertEquals(Phase.TESTING, TrackerRules.phaseFromText("Tested, UAT to start, test proof to be attached"));
        assertEquals(Phase.UAT, TrackerRules.phaseFromText("UAT in progress"));
        assertEquals(Phase.DEPLOYED, TrackerRules.phaseFromText("Deployment is done."));
        assertEquals(Phase.DEVELOPMENT, TrackerRules.phaseFromText("Fix in progress"));
        assertNull(TrackerRules.phaseFromText("Waiting for client"));
        assertNull(TrackerRules.phaseFromText("JIRA to be closed"));
        assertNull(TrackerRules.phaseFromText("Parameters to be added by today"));
        assertNull(TrackerRules.phaseFromText(""));
    }
}
