package doubletuck.meet.domain;

/** Divisions for tests, titled and dated as their event, with every title decided in its own final. */
public final class TestDivisions {

    private TestDivisions() {
    }

    /** An unsaved division of the event. */
    public static EventDivision of(Event event, Discipline discipline, AgeCategory ageCategory) {
        EventDivision division = new EventDivision();
        division.setEvent(event);
        division.setDiscipline(discipline);
        division.setAgeCategory(ageCategory);
        division.setTitle(event.getTitle() != null ? event.getTitle() : "Test");
        division.setStartDate(event.getStartDate());
        division.setEndDate(event.getEndDate());
        division.setTeamFormat(TitleFormat.FINAL);
        division.setAllAroundFormat(TitleFormat.FINAL);
        division.setApparatusFormat(TitleFormat.FINAL);
        return division;
    }
}
