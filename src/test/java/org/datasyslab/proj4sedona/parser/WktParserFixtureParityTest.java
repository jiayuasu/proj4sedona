package org.datasyslab.proj4sedona.parser;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Parity gate against wkt-parser's own test fixtures.
 *
 * <p>The checked-in JSON is a verbatim copy of {@code test/test-fixtures.json} at the
 * pinned wkt-parser tag. Every fixture is a WKT1 string, a WKT2 string or a PROJJSON
 * object together with the definition wkt-parser derives from it. As upstream's
 * {@code test/test.js} does, this test compares the derived properties only; the
 * identity properties ({@code name}, {@code title}, {@code srsCode}) and the two this
 * port resolves through its own registries ({@code datumCode}, {@code ellps}) are left to
 * the tests that cover them.
 *
 * <p>A property upstream leaves undefined must be unset here too, except for the
 * defaults this port fills in while parsing (see {@link #isParseTimeDefault}).
 *
 * <p>wkt-parser is MIT licensed, and the copy carries its copyright and permission
 * notice: {@code wkt-parser-fixtures.LICENSE.md}, next to the JSON, is the tag's
 * {@code LICENSE.md}. {@link #fixturesCarryTheUpstreamLicense} keeps the two together.
 *
 * <p>To advance the pin, replace the JSON and the license with the new tag's files, update
 * {@link #UPSTREAM_TAG} and {@link #FIXTURES}, and port whatever then fails.
 */
class WktParserFixtureParityTest {

    private static final String RESOURCE =
            "/org/datasyslab/proj4sedona/parser/wkt-parser-fixtures.json";
    private static final String UPSTREAM_TAG = "v1.9.0";
    private static final String UPSTREAM_SOURCE =
            "https://github.com/proj4js/wkt-parser/blob/" + UPSTREAM_TAG
                    + "/test/test-fixtures.json";
    private static final int FIXTURES = 64;
    private static final String LICENSE_RESOURCE =
            "/org/datasyslab/proj4sedona/parser/wkt-parser-fixtures.LICENSE.md";

    private static final String[] NUMERIC = {
        "to_meter", "from_greenwich", "a", "rf", "k0", "x0", "y0", "h", "long0", "longc",
        "lat0", "lat1", "lat2", "lat_ts", "alpha", "rectified_grid_angle"
    };

    /**
     * Fixtures this port does not match yet, by zero-based position in the file, with
     * the upstream change that is still to be ported. Empty while the port is level
     * with {@link #UPSTREAM_TAG}; after the pin advances, list what is ported later
     * here. {@link #pendingFixturesStillDiffer} keeps the list honest.
     */
    private static final Map<Integer, String> PENDING = Collections.emptyMap();

    /**
     * Properties on which this port deliberately differs from wkt-parser, as
     * {@code "<position>:<property>"}, with the reason.
     */
    private static final Map<String, String> DIVERGENCES = divergences();

    private static Map<String, String> divergences() {
        Map<String, String> divergences = new LinkedHashMap<>();
        // wkt-parser maps both polar axes (north along 90°E, north along 0°E) to "enu".
        // This port keeps the declared directions, which its polar axis handling needs.
        divergences.put("18:axis", "polar axes keep their declared north/north directions");
        // ELLIPSOID["Clarke 1858",20926348,...,LENGTHUNIT["Clarke's foot",0.3047972654]]:
        // wkt-parser converts the semi-major axis to metres; this port does not yet.
        divergences.put("24:a", "a WKT2 ellipsoid's length unit is not applied");
        return Collections.unmodifiableMap(divergences);
    }

    static Stream<Arguments> fixtures() throws IOException {
        JsonArray fixtures = load();
        List<Arguments> arguments = new ArrayList<>();
        for (int i = 0; i < fixtures.size(); i++) {
            arguments.add(Arguments.of(i, label(fixtures.get(i).getAsJsonObject())));
        }
        return arguments.stream();
    }

    @Test
    void theSnapshotIsComplete() throws IOException {
        assertEquals(FIXTURES, load().size(), "fixtures in " + UPSTREAM_SOURCE);
    }

    @ParameterizedTest(name = "fixture {0}: {1}")
    @MethodSource("fixtures")
    void matchesWktParser(int position, String label) throws IOException {
        Assumptions.assumeFalse(PENDING.containsKey(position),
                () -> "not ported yet: " + PENDING.get(position));
        List<String> differences = differences(position);
        assertTrue(differences.isEmpty(),
                () -> "fixture " + position + " (" + label + ") differs from wkt-parser "
                        + UPSTREAM_TAG + ":\n  " + String.join("\n  ", differences));
    }

    @Test
    void pendingFixturesStillDiffer() throws IOException {
        for (Map.Entry<Integer, String> entry : PENDING.entrySet()) {
            assertTrue(!differences(entry.getKey()).isEmpty(),
                    "fixture " + entry.getKey() + " matches wkt-parser now; remove it from "
                            + "PENDING (" + entry.getValue() + ")");
        }
    }

    @Test
    void divergencesNameRealDifferences() throws IOException {
        JsonArray fixtures = load();
        for (String key : DIVERGENCES.keySet()) {
            int separator = key.indexOf(':');
            int position = Integer.parseInt(key.substring(0, separator));
            List<String> unfiltered = compare(
                    fixtures.get(position).getAsJsonObject(), position, Collections.emptySet());
            String property = key.substring(separator + 1);
            assertTrue(unfiltered.stream().anyMatch(line -> line.startsWith(property + ":")),
                    "fixture " + position + " no longer differs on " + property
                            + "; remove it from DIVERGENCES");
        }
    }

    private static List<String> differences(int position) throws IOException {
        return compare(load().get(position).getAsJsonObject(), position, DIVERGENCES.keySet());
    }

    @SuppressWarnings("unchecked")
    private static List<String> compare(JsonObject fixture, int position, Set<String> skipped) {
        JsonElement code = fixture.get("code");
        JsonObject want = fixture.getAsJsonObject("value");
        List<String> differences = new ArrayList<>();

        ProjectionDef def;
        try {
            def = code.isJsonPrimitive()
                    ? WktParser.parse(code.getAsString())
                    : WktParser.parse(new Gson().fromJson(code, Map.class));
        } catch (RuntimeException e) {
            differences.add("parse: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            return differences;
        }
        assertNotNull(def);

        Double[] got = {
            def.getToMeter(), def.getFromGreenwich(), def.getA(), def.getRf(), def.getK0(),
            def.getX0(), def.getY0(), def.getH(), def.getLong0(), def.getLongc(),
            def.getLat0(), def.getLat1(), def.getLat2(), def.getLatTs(), def.getAlpha(),
            def.getRectifiedGridAngle()
        };
        for (int i = 0; i < NUMERIC.length; i++) {
            String property = NUMERIC[i];
            if (skipped.contains(position + ":" + property)) {
                continue;
            }
            Double expected = number(want.get(property));
            Double actual = got[i];
            if (expected == null) {
                if (actual != null && !isParseTimeDefault(property, actual, def)) {
                    differences.add(property + ": got " + actual + ", want it unset");
                }
            } else if (actual == null
                    || Math.abs(expected - actual) > 1e-9 * Math.max(1, Math.abs(expected))) {
                differences.add(property + ": got " + actual + ", want " + expected);
            }
        }

        compareText(differences, skipped, position, "projName", text(want.get("projName")),
                def.getProjName(), false);
        compareText(differences, skipped, position, "units", text(want.get("units")),
                def.getUnits(), false);
        compareText(differences, skipped, position, "nadgrids", text(want.get("nadgrids")),
                def.getNadgrids(), false);
        // This port records the default axis order while parsing
        compareText(differences, skipped, position, "axis", text(want.get("axis")),
                def.getAxis(), true);

        if (!skipped.contains(position + ":datum_params")) {
            double[] expected = numbers(want.get("datum_params"));
            double[] actual = def.getDatumParams();
            if (!sameNumbers(expected, actual)) {
                differences.add("datum_params: got " + java.util.Arrays.toString(actual)
                        + ", want " + java.util.Arrays.toString(expected));
            }
        }

        JsonElement sphere = want.get("sphere");
        if (sphere != null && !sphere.isJsonNull() && !skipped.contains(position + ":sphere")
                && !Objects.equals(sphere.getAsBoolean(), def.getSphere())) {
            differences.add("sphere: got " + def.getSphere() + ", want " + sphere);
        }
        return differences;
    }

    /**
     * The values this port fills in while parsing where wkt-parser leaves the property
     * undefined: the identity scale, zero false origin and Greenwich; proj4js's own
     * {@code lat1 = lat0} default (lib/Proj.js); and Krovak's pseudo standard parallel
     * and cone-axis co-latitude, which wkt-parser does not read.
     */
    private static boolean isParseTimeDefault(String property, double value, ProjectionDef def) {
        switch (property) {
            case "k0":
                return value == 1.0;
            case "x0":
            case "y0":
            case "from_greenwich":
                return value == 0.0;
            case "lat1":
                return (def.getLat0() != null && value == def.getLat0()) || isKrovak(def);
            case "alpha":
                return isKrovak(def);
            default:
                return false;
        }
    }

    private static boolean isKrovak(ProjectionDef def) {
        return def.getProjName() != null && def.getProjName().toLowerCase().contains("krovak");
    }

    private static void compareText(List<String> differences, Set<String> skipped, int position,
                                    String property, String expected, String actual,
                                    boolean defaultedHere) {
        if (skipped.contains(position + ":" + property)) {
            return;
        }
        if (expected == null && (actual == null || defaultedHere)) {
            return;
        }
        if (!Objects.equals(expected, actual)) {
            differences.add(property + ": got " + actual + ", want " + expected);
        }
    }

    private static boolean sameNumbers(double[] expected, double[] actual) {
        if (expected == null || actual == null) {
            return expected == null && actual == null;
        }
        if (expected.length != actual.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (Math.abs(expected[i] - actual[i]) > 1e-9 * Math.max(1, Math.abs(expected[i]))) {
                return false;
            }
        }
        return true;
    }

    private static Double number(JsonElement element) {
        return element == null || element.isJsonNull() ? null : element.getAsDouble();
    }

    private static double[] numbers(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return null;
        }
        JsonArray array = element.getAsJsonArray();
        double[] values = new double[array.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = array.get(i).getAsDouble();
        }
        return values;
    }

    private static String text(JsonElement element) {
        return element == null || element.isJsonNull() ? null : element.getAsString();
    }

    private static String label(JsonObject fixture) {
        JsonElement code = fixture.get("code");
        String text = (code.isJsonPrimitive() ? code.getAsString() : code.toString())
                .replaceAll("\\s+", " ");
        return text.length() > 70 ? text.substring(0, 70) + "..." : text;
    }

    /**
     * The MIT license asks that its copyright and permission notice go with every copy.
     * The fixture file is a copy, so the notice has to ship next to it.
     */
    @Test
    void fixturesCarryTheUpstreamLicense() throws IOException {
        InputStream input = WktParserFixtureParityTest.class.getResourceAsStream(LICENSE_RESOURCE);
        assertNotNull(input, "missing " + LICENSE_RESOURCE + " next to " + RESOURCE);
        StringBuilder text = new StringBuilder();
        try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            char[] buffer = new char[4096];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                text.append(buffer, 0, read);
            }
        }
        String license = text.toString().replaceAll("\\s+", " ");
        assertTrue(license.contains("Copyright (c) 2014, Mike Adair, Richard Greenwood, "
            + "Didier Richard, Stephen Irons, Olivier Terral and Calvin Metcalf"), "copyright notice");
        assertTrue(license.contains("Permission is hereby granted, free of charge"),
            "permission notice");
        assertTrue(license.contains("The above copyright notice and this permission notice "
            + "shall be included in all copies or substantial portions of the Software."),
            "condition of the permission");
    }

    private static JsonArray load() throws IOException {
        try (InputStream stream = WktParserFixtureParityTest.class.getResourceAsStream(RESOURCE)) {
            assertNotNull(stream, RESOURCE);
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonArray();
            }
        }
    }
}
