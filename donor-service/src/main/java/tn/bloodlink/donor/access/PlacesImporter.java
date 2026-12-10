package tn.bloodlink.donor.access;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Loads the REAL hospitals and blood banks (and their first password) from a CSV file you provide.
 * Runs only if bloodlink.access.places-file (env BLOODLINK_PLACES_FILE) points to a file. Without it, nothing happens.
 * Format, one place per line, separator ";" (see places-template.csv): kind;code;name;city;email;initialPassword
 *   kind = HOSPITAL or BANK. city = one of the cities known to TunisianCities. initialPassword = 8 characters at least
 *   (the person changes it after the first login). Lines that start with # are ignored.
 * Safe to run again: a place whose kind+code already exists is skipped. It never edits or deletes anything.
 * Do NOT commit the filled-in file: it holds first passwords.
 */
@Component
public class PlacesImporter implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(PlacesImporter.class);
    private final String file;
    private final PlaceRepository places;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final WorkCodePolicy workCodes;

    public PlacesImporter(@Value("${bloodlink.access.places-file:}") String file, PlaceRepository places,
            CredentialRepository credentials, PasswordHasher hasher, WorkCodePolicy workCodes) {
        this.workCodes = workCodes;
        this.file = file; this.places = places; this.credentials = credentials; this.hasher = hasher;
    }

    @Override
    public void run(String... args) throws Exception {
        if (file == null || file.isBlank()) return;
        List<String> lines = Files.readAllLines(Path.of(file), StandardCharsets.UTF_8);
        int added = 0, skipped = 0;
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#") || line.toLowerCase().startsWith("kind;")) continue;
            String[] c = line.split(";", -1);
            if (c.length < 6) { log.warn("Places file: line ignored (6 columns needed)"); skipped++; continue; }
            Place.Kind kind;
            try { kind = Place.Kind.valueOf(c[0].strip().toUpperCase()); } catch (IllegalArgumentException e) { log.warn("Places file: unknown kind {}", c[0]); skipped++; continue; }
            String code = c[1].strip(), name = c[2].strip(), city = c[3].strip(), email = c[4].strip(), pw = c[5].strip();
            double[] xy = TunisianCities.find(city).orElse(null);
            if (code.isEmpty() || name.isEmpty() || xy == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") || pw.length() < 8) {
                log.warn("Places file: line for {} ignored (code, name, known city, valid e-mail and 8+ character password are required)", code); skipped++; continue;
            }
            if (places.findByKindAndCodeIgnoreCase(kind, code).isPresent()) { skipped++; continue; }
            Place np = new Place(kind, code, name, city, xy[0], xy[1], email);
            np.assignWorkCode(workCodes.newInstitutionCode());
            places.save(np);
            credentials.save(new Credential(kind.name(), code, hasher.hash(pw)));
            added++;
        }
        log.info("Places file loaded: {} added, {} skipped", added, skipped);
    }
}
