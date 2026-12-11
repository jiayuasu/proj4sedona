package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.datasyslab.proj4sedona.parser.WktParser;
import org.datasyslab.proj4sedona.transform.Converter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The modified Krovak projection of S-JTSK/05: {@code +proj=mod_krovak}, EPSG methods 1042
 * (Krovak Modified) and 1043 (Krovak Modified (North Orientated)), used by EPSG:5515,
 * EPSG:5516 and their Ferro counterparts EPSG:5224 and EPSG:5225.
 *
 * <p>The points marked proj4js are the test points of proj4js 5ef2521 and ba9071a. Every
 * expected value was computed with PROJ 9.8.1 ({@code proj} and {@code cs2cs}).</p>
 */
class ModifiedKrovakTest {

    private static final String WGS84 = "+proj=longlat +datum=WGS84 +no_defs";
    private static final String BESSEL = "+proj=longlat +ellps=bessel +no_defs";

    /** The projection of EPSG:5516, as {@code projinfo EPSG:5516 -o PROJ} writes it. */
    private static final String MODIFIED =
        "+proj=mod_krovak +lat_0=49.5 +lon_0=24.8333333333333 +alpha=30.2881397222222 "
            + "+k=0.9999 +x_0=5000000 +y_0=5000000 +ellps=bessel +units=m +no_defs";
    private static final String PLAIN = MODIFIED.replace("+proj=mod_krovak", "+proj=krovak");
    private static final String UNEQUAL_FALSE_ORIGIN =
        MODIFIED.replace("+x_0=5000000 +y_0=5000000", "+x_0=100 +y_0=200");

    /** proj4js's EPSG:5516, which is {@code projinfo EPSG:5516 -o WKT2:2019}. */
    private static final String EPSG_5516 =
        ProjCrsExports.get("EPSG:5516", ProjCrsExports.WKT2);
    /** proj4js's EPSG:5224, which is {@code projinfo EPSG:5224 -o WKT2:2019}. */
    private static final String EPSG_5224 =
        ProjCrsExports.get("EPSG:5224", ProjCrsExports.WKT2);

    @BeforeEach
    void setUp() {
        ProjectionRegistry.reset();
        ProjectionRegistry.start();
    }

    @Test
    void projectsTheProj4jsPoints() {
        assertPoint(WGS84, MODIFIED, 12.5, 50.2, -5876802.118032, -6010253.129351, 1e-6, 1e-9);
        // through the datum shift of S-JTSK/05, EPSG_5228
        assertPoint(WGS84, EPSG_5516, 15.5, 49.8, -5670165.120345, -6084718.397045, 1e-2, 1e-6);
    }

    @Test
    void usesTheSouthAndWestAxesOfTheFerroCrsWhenTheAxesAreEnforced() {
        // proj4js: "should use south/west axes of S-JTSK/05 (Ferro) with enforceAxis"
        Converter converter = Proj4.proj4("EPSG:4326", EPSG_5224);

        Point result = converter.forward(new Point(15.5, 49.8), true);
        assertEquals(6084718.397045, result.x, 0.001, "first axis is southing");
        assertEquals(5670165.120345, result.y, 0.001, "second axis is westing");
        Point inverse = converter.inverse(result, true);
        assertEquals(15.5, inverse.x, 1e-6);
        assertEquals(49.8, inverse.y, 1e-6);
    }

    @Test
    void agreesWithProjAcrossCzechia() {
        assertPoint(BESSEL, MODIFIED, 12.5, 50.2, -5876802.118032, -6010253.129351, 1e-6, 1e-9);
        assertPoint(BESSEL, MODIFIED, 15.5, 49.8, -5670262.122548, -6084786.402143, 1e-6, 1e-9);
        assertPoint(BESSEL, MODIFIED, 18.5, 49, -5462815.984193, -6195531.539738, 1e-6, 1e-9);
        assertPoint(BESSEL, MODIFIED, 18.5, 49.6, -5457303.690719, -6129042.497511, 1e-6, 1e-9);
        assertPoint(BESSEL, MODIFIED, 14.42, 50.08, -5743101.035604, -6043898.635252,
            1e-6, 1e-9);
        assertPoint(BESSEL, MODIFIED, 13, 48.7, -5867428.051023, -6180703.880595, 1e-6, 1e-9);
        assertPoint(BESSEL, MODIFIED, 18.8, 50.9, -5424322.911611, -5986617.468324, 1e-6, 1e-9);
    }

    @Test
    void differsFromThePlainKrovakByTheCorrection() {
        // proj +proj=krovak with the same parameters: 2.7 cm and 3.4 cm from the
        // modified (-5670262.122548, -6084786.402143)
        assertPoint(BESSEL, PLAIN, 15.5, 49.8, -5670262.149983, -6084786.436647, 1e-6, 1e-9);
        // proj4js: a +modified flag does not make +proj=krovak the modified projection
        assertPoint(BESSEL, PLAIN + " +modified", 15.5, 49.8,
            -5670262.149983, -6084786.436647, 1e-6, 1e-9);
    }

    @Test
    void appliesTheCorrectionBeforeTheFalseOrigin() {
        // The polynomial is in the southing and westing without their false origin, so
        // every false origin moves the same corrected point. proj gives these forwards;
        // PROJ 9.8.1's inverse swaps x_0 and y_0 and only works when the two are equal.
        Converter unequal = Proj4.proj4(BESSEL, UNEQUAL_FALSE_ORIGIN);
        Converter zero = Proj4.proj4(BESSEL,
            MODIFIED.replace("+x_0=5000000 +y_0=5000000", "+x_0=0 +y_0=0"));

        Point shifted = unequal.forward(new Point(15.5, 49.8));
        assertEquals(-670362.122548, shifted.x, 1e-6);
        assertEquals(-1084986.402143, shifted.y, 1e-6);
        Point west = unequal.forward(new Point(13, 48.7));
        assertEquals(-867528.051023, west.x, 1e-6);
        assertEquals(-1180903.880595, west.y, 1e-6);
        Point unshifted = zero.forward(new Point(15.5, 49.8));
        assertEquals(-670262.122548, unshifted.x, 1e-6);
        assertEquals(-1084786.402143, unshifted.y, 1e-6);

        Point back = unequal.inverse(new Point(-670362.122548, -1084986.402143));
        assertEquals(15.5, back.x, 1e-9);
        assertEquals(49.8, back.y, 1e-9);
    }

    @Test
    void givesSouthingAndWestingWithSouthWestAxes() {
        // cs2cs with +axis=swu: southing + y_0, westing + x_0
        Converter converter = Proj4.proj4(BESSEL, UNEQUAL_FALSE_ORIGIN + " +axis=swu");

        Point southWest = converter.forward(new Point(15.5, 49.8), true);
        assertEquals(1084986.402143, southWest.x, 1e-6, "southing");
        assertEquals(670362.122548, southWest.y, 1e-6, "westing");
        Point back = converter.inverse(southWest, true);
        assertEquals(15.5, back.x, 1e-9);
        assertEquals(49.8, back.y, 1e-9);
    }

    @Test
    void honoursAnotherCentreOriginAndScale() {
        String other = "+proj=mod_krovak +lat_0=49 +lon_0=25 +k=0.99995 +x_0=5000000 "
            + "+y_0=5000000 +ellps=bessel +units=m +no_defs";

        assertPoint(BESSEL, other, 15.5, 49.8, -5682200.649681, -6083476.153280, 1e-6, 1e-9);
        assertPoint(BESSEL, other, 13, 48.7, -5879591.450948, -6178960.236230, 1e-6, 1e-9);
    }

    @Test
    void defaultsToTheParametersOfSJtsk() {
        assertPoint(BESSEL, "+proj=mod_krovak +ellps=bessel", 15.5, 49.8,
            -670262.122548, -1084786.402143, 1e-6, 1e-9);
    }

    @Test
    void countsLongitudesFromFerro() {
        // cs2cs "+proj=longlat +ellps=bessel" to EPSG:5225's PROJ string
        assertPoint(BESSEL, MODIFIED.replace("+lon_0=24.8333333333333", "+lon_0=42.5")
            + " +pm=ferro", 15.5, 49.8, -5670262.122548, -6084786.402143, 1e-4, 1e-9);
    }

    @Test
    void writesItsCoordinatesInTheUnitOfTheCrs() {
        assertPoint(BESSEL, MODIFIED.replace("+units=m", "+units=us-ft"), 15.5, 49.8,
            -18603184.980392, -19963170.054363, 1e-5, 1e-9);
    }

    @Test
    void theNamesSelectTheModifiedProjection() {
        assertTrue(ProjectionRegistry.get("mod_krovak") instanceof Krovak);
        assertTrue(ProjectionRegistry.get("Krovak Modified") instanceof Krovak);
        assertTrue(ProjectionRegistry.get("Krovak Modified (North Orientated)") instanceof Krovak);
        assertTrue(ProjectionRegistry.isValidProjCode("mod_krovak"));
        assertEquals("mod_krovak", ProjectionRegistry.resolveProjCode("mod_krovak"));

        for (String name : new String[] {
                "mod_krovak", "Krovak Modified", "Krovak Modified (North Orientated)",
                "Krovak_Modified", "krovak_modified_north_orientated"}) {
            ProjectionParams params = new ProjectionParams();
            params.projName = name;
            assertTrue(Krovak.isModified(params), name);
        }
        for (String name : new String[] {"krovak", "Krovak", "Krovak (North Orientated)"}) {
            ProjectionParams params = new ProjectionParams();
            params.projName = name;
            assertFalse(Krovak.isModified(params), name);
        }
    }

    @Test
    void readsEveryFormProjWritesForTheModifiedKrovakCrss() {
        // cs2cs "+proj=longlat +ellps=bessel +type=crs" +to EPSG:<code>. EPSG:5516 and
        // EPSG:5225 are easting, northing; EPSG:5515 and EPSG:5224 are southing, westing.
        // PROJ has no WKT1 form of either method.
        double[][] points = {
            {15.5, 49.8, -5670262.122548, -6084786.402143},
            {12.5, 50.2, -5876802.118032, -6010253.129351},
            {18.5, 49, -5462815.984193, -6195531.539738},
        };
        for (String code : new String[] {"EPSG:5516", "EPSG:5225", "EPSG:5515", "EPSG:5224"}) {
            boolean southWest = "EPSG:5515".equals(code) || "EPSG:5224".equals(code);
            // PROJ computes with 17d40' for the Ferro meridian; EPSG's -17.6666666666667
            // degrees is read to 1e-9 degrees here, which is 0.02 mm away
            double tolerance = code.startsWith("EPSG:522") ? 1e-4 : 1e-6;
            assertEquals(5, ProjCrsExports.formats(code).size(), code);
            for (String format : ProjCrsExports.formats(code)) {
                for (double[] p : points) {
                    ProjCrsExports.assertPoint(code, format, p[0], p[1],
                        southWest ? -p[3] : p[2], southWest ? -p[2] : p[3], tolerance, 1e-9);
                }
            }
            assertFalse(ProjCrsExports.has(code, ProjCrsExports.WKT1_GDAL), code);
            assertFalse(ProjCrsExports.has(code, ProjCrsExports.WKT1_ESRI), code);
        }
    }

    @Test
    void theSimplifiedWkt2ReadsTheSameDefinitionAsTheFullOne() {
        for (String code : new String[] {"EPSG:5516", "EPSG:5225", "EPSG:5515", "EPSG:5224"}) {
            ProjectionDef full = WktParser.parse(ProjCrsExports.get(code, ProjCrsExports.WKT2));
            ProjectionDef simplified = WktParser.parse(
                ProjCrsExports.get(code, ProjCrsExports.WKT2_SIMPLIFIED));

            assertTrue(simplified.getProjName().startsWith("Krovak Modified"), code);
            assertEquals(full.getProjName(), simplified.getProjName(), code);
            assertEquals(Math.toRadians(49.5), simplified.getLat0(), 1e-12, code);
            assertEquals(0.9999, simplified.getK0(), 0.0, code);
            assertEquals(5000000.0, simplified.getX0(), 0.0, code);
            assertEquals(5000000.0, simplified.getY0(), 0.0, code);
            assertEquals(full.getLat0(), simplified.getLat0(), 0.0, code);
            assertEquals(full.getLong0(), simplified.getLong0(), 0.0, code);
            assertEquals(full.getLat1(), simplified.getLat1(), 0.0, code);
            assertEquals(full.getAlpha(), simplified.getAlpha(), 0.0, code);
            assertEquals(full.getFromGreenwich(), simplified.getFromGreenwich(), code);
            assertEquals(full.getAxis(), simplified.getAxis(), code);
        }
    }

    @Test
    void exportsAsModifiedKrovakAndRoundTrips() {
        Proj north = new Proj(MODIFIED);
        Proj southWest = new Proj(MODIFIED + " +axis=swu");

        String projString = CRSSerializer.toProjString(north);
        String wkt2 = CRSSerializer.toWkt2(north);
        String projJson = CRSSerializer.toProjJson(north, false);
        assertTrue(projString.startsWith("+proj=mod_krovak "), projString);
        assertTrue(wkt2.contains("METHOD[\"Krovak Modified (North Orientated)\"]"), wkt2);
        assertTrue(projJson.contains(
            "\"method\":{\"name\":\"Krovak Modified (North Orientated)\"}"), projJson);

        String southProjString = CRSSerializer.toProjString(southWest);
        String southWkt2 = CRSSerializer.toWkt2(southWest);
        String southProjJson = CRSSerializer.toProjJson(southWest, false);
        assertTrue(southProjString.startsWith("+proj=mod_krovak "), southProjString);
        assertTrue(southProjString.contains(" +axis=swu"), southProjString);
        assertTrue(southWkt2.contains("METHOD[\"Krovak Modified\"]"), southWkt2);
        assertTrue(southWkt2.contains("AXIS[\"southing\",south"), southWkt2);
        assertTrue(southProjJson.contains("\"method\":{\"name\":\"Krovak Modified\"}"),
            southProjJson);

        for (String exported : new String[] {projString, wkt2, projJson}) {
            assertTrue(Krovak.isModified(new Proj(exported).getParams()), exported);
            Point xy = Proj4.proj4(BESSEL, exported).forward(new Point(15.5, 49.8), true);
            assertEquals(-5670262.122548, xy.x, 1e-6, exported);
            assertEquals(-6084786.402143, xy.y, 1e-6, exported);
        }
        for (String exported : new String[] {southProjString, southWkt2, southProjJson}) {
            assertTrue(Krovak.isModified(new Proj(exported).getParams()), exported);
            Point xy = Proj4.proj4(BESSEL, exported).forward(new Point(15.5, 49.8), true);
            assertEquals(6084786.402143, xy.x, 1e-6, exported);
            assertEquals(5670262.122548, xy.y, 1e-6, exported);
        }
    }

    @Test
    void aDefinitionReadFromWkt2ExportsAsModifiedKrovak() {
        // It used to export as +proj=krovak, which is another projection
        Proj north = new Proj(EPSG_5516);
        Proj southWest = new Proj(EPSG_5224);

        assertTrue(CRSSerializer.toProjString(north).startsWith("+proj=mod_krovak "));
        assertTrue(CRSSerializer.toWkt2(north)
            .contains("METHOD[\"Krovak Modified (North Orientated)\"]"));
        assertTrue(CRSSerializer.toProjString(southWest).startsWith("+proj=mod_krovak "));
        assertTrue(CRSSerializer.toProjString(southWest).contains(" +axis=swu"));
        assertTrue(CRSSerializer.toWkt2(southWest).contains("METHOD[\"Krovak Modified\"]"));
    }

    @Test
    void wkt1RejectsTheModifiedProjection() {
        // WKT1 has only Krovak, and PROJ refuses this export too. Writing Krovak would
        // drop the correction.
        for (String definition : new String[] {MODIFIED, MODIFIED + " +axis=swu"}) {
            Proj modified = new Proj(definition);
            UnsupportedOperationException rejected = assertThrows(
                UnsupportedOperationException.class, () -> CRSSerializer.toWkt1(modified));
            assertTrue(rejected.getMessage().contains("Krovak"), rejected.getMessage());
        }
    }

    @Test
    void thePlainProjectionStillExportsAsItself() {
        Proj plain = new Proj(PLAIN);

        assertTrue(CRSSerializer.toProjString(plain).startsWith("+proj=krovak "));
        assertTrue(CRSSerializer.toWkt1(plain).contains("PROJECTION[\"Krovak\"]"));
        assertTrue(CRSSerializer.toWkt2(plain).contains("METHOD[\"Krovak (North Orientated)\"]"));
        assertFalse(CRSSerializer.toProjJson(plain, false).contains("Modified"));
    }

    @Test
    void theInnerProjectionOfAnObliqueTransformationStaysModified() {
        // ob_tran builds its inner projection by name. proj gives this point, and
        // (-5810598.380985, -11387031.808882) for +o_proj=krovak.
        String oblique = MODIFIED.replace("+proj=mod_krovak",
            "+proj=ob_tran +o_proj=mod_krovak +o_lat_p=45 +o_lon_p=0");
        Point expected = Proj4.proj4(BESSEL, oblique).forward(new Point(15.5, 49.8));
        assertEquals(-5816052.622934, expected.x, 1e-6);
        assertEquals(-11390248.074092, expected.y, 1e-6);

        String exported = CRSSerializer.toProjString(new Proj(oblique));

        assertTrue(exported.contains(" +o_proj=mod_krovak "), exported);
        Point actual = Proj4.proj4(BESSEL, exported).forward(new Point(15.5, 49.8));
        assertEquals(-5816052.622934, actual.x, 1e-6, exported);
        assertEquals(-11390248.074092, actual.y, 1e-6, exported);
    }

    private static void assertPoint(String from, String def, double lon, double lat,
                                    double x, double y, double xyTolerance,
                                    double llTolerance) {
        Converter converter = Proj4.proj4(from, def);
        Point xy = converter.forward(new Point(lon, lat));
        assertEquals(x, xy.x, xyTolerance, "easting of " + def);
        assertEquals(y, xy.y, xyTolerance, "northing of " + def);
        Point ll = converter.inverse(new Point(x, y));
        assertEquals(lon, ll.x, llTolerance, "longitude of " + def);
        assertEquals(lat, ll.y, llTolerance, "latitude of " + def);
    }
}
