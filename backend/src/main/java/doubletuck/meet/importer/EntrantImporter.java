package doubletuck.meet.importer;

import doubletuck.meet.domain.Club;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.EntryStatus;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.repository.ClubRepository;
import doubletuck.meet.repository.DivisionEntrantRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** Imports {@code PARTICIPANTS.csv}: the athletes, their clubs, and their entries into the division. */
@Component
class EntrantImporter {

    private final AthleteMatcher athleteMatcher;
    private final ClubRepository clubRepository;
    private final DivisionEntrantRepository entrantRepository;

    EntrantImporter(AthleteMatcher athleteMatcher, ClubRepository clubRepository,
            DivisionEntrantRepository entrantRepository) {
        this.athleteMatcher = athleteMatcher;
        this.clubRepository = clubRepository;
        this.entrantRepository = entrantRepository;
    }

    void importFile(ImportContext context, String fileName) {
        // Some entry lists print a country's NOC only on its first row
        String noc = null;
        for (CsvRow row : CsvRow.read(context.file(fileName))) {
            noc = row.text("NOC Code") != null ? row.text("NOC Code") : noc;
            if (noc == null) {
                throw row.error("no NOC Code on this or any earlier row");
            }
            importRow(context, row, noc);
        }
    }

    private void importRow(ImportContext context, CsvRow row, String noc) {
        String bib = row.requiredText("Bib Number");
        if (context.getEntrantsByBib().containsKey(bib)) {
            throw row.error("bib " + bib + " appears more than once");
        }

        LocalDate birthDate = row.date("Birth Date");
        Integer birthYear = birthDate != null ? Integer.valueOf(birthDate.getYear()) : row.integer("Birth Year");
        AthleteMatcher.Candidate candidate = new AthleteMatcher.Candidate(discipline(context, row),
                row.requiredText("Surname"), row.requiredText("Given Name"), row.text("FIG License"), birthDate,
                birthYear != null ? birthYear.shortValue() : null);
        AthleteMatcher.Match match = athleteMatcher.match(candidate, row.location());
        if (match.created()) {
            context.getReport().newAthlete(candidate.surname() + " " + candidate.givenName() + " (" + noc + ")");
            context.getReport().count("athletes created");
        } else {
            context.getReport().count("athletes matched");
        }

        if (entrantRepository.findByDivisionAndAthlete(context.getDivision(), match.athlete()).isPresent()) {
            throw row.error(candidate.surname() + " " + candidate.givenName() + " is already entered in this division");
        }
        DivisionEntrant entrant = new DivisionEntrant();
        entrant.setDivision(context.getDivision());
        entrant.setAthlete(match.athlete());
        entrant.setBibNumber(bib);
        entrant.setNoc(noc);
        entrant.setClub(club(row, noc));
        // An optional column; most entry lists show only competitors
        EntryStatus entryStatus = row.code("Entry Status", EntryStatus::find);
        entrant.setEntryStatus(entryStatus != null ? entryStatus : EntryStatus.COMPETITOR);
        // Optional: the team the gymnast is designated for, whether or not they go on to compete
        String team = row.text("Team");
        if (team != null) {
            entrant.setTeam(context.team(team, noc));
            context.getReport().count("team members");
        }
        entrant = entrantRepository.save(entrant);
        context.getEntrantsByBib().put(bib, entrant);
        context.getReport().count("entrants");
    }

    // A mixed team's entry list names each gymnast's own discipline
    private static Discipline discipline(ImportContext context, CsvRow row) {
        if (!context.isMixed()) {
            return context.getDiscipline();
        }
        Discipline discipline = row.requiredCode("Discipline", Discipline::find);
        if (discipline == Discipline.MIX) {
            throw row.error("a mixed team's gymnast is entered with their own discipline, MAG or WAG");
        }
        return discipline;
    }

    private Club club(CsvRow row, String noc) {
        String name = row.text("Club");
        if (name == null) {
            return null;
        }
        return clubRepository.findByNameIgnoreCaseAndCountry(name, noc)
                .orElseGet(() -> clubRepository.save(new Club(name, noc)));
    }
}
