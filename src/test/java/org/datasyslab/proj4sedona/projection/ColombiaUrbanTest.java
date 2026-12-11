package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.datasyslab.proj4sedona.parser.ProjString;
import org.datasyslab.proj4sedona.parser.WktParser;
import org.datasyslab.proj4sedona.transform.Converter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Colombia Urban projection: {@code +proj=col_urban}, EPSG method 1052, Esri's
 * IGAC_Plano_Cartesiano, used by the urban grids of Colombia such as EPSG:6247 (Bogota)
 * and EPSG:6255 (Leticia, south of the equator).
 *
 * <p>The points marked proj4js are the test points of proj4js 663a156 and f3bc92d. Every
 * expected value was computed with PROJ 9.8.1 ({@code proj}, {@code proj -I} and
 * {@code cs2cs}). The inverse of the projection is not the exact inverse of the forward,
 * in PROJ and here: where a test names PROJ's inverse, the expected value is what
 * {@code proj -I} returns.</p>
 */
class ColombiaUrbanTest {

    private static final String GRS80 = "+proj=longlat +ellps=GRS80 +no_defs";

    /** The projection of EPSG:6247, as {@code projinfo EPSG:6247 -o PROJ} writes it. */
    private static final String BOGOTA =
        "+proj=col_urban +lat_0=4.68048611111111 +lon_0=-74.1465916666667 +x_0=92334.879 "
            + "+y_0=109320.965 +h_0=2550 +ellps=GRS80 +units=m +no_defs";
    /** The projection of EPSG:6257. */
    private static final String MEDELLIN =
        "+proj=col_urban +lat_0=6.22920888888889 +lon_0=-75.5648869444444 +x_0=835378.647 "
            + "+y_0=1180816.875 +h_0=1510 +ellps=GRS80 +units=m +no_defs";
    /** The projection of EPSG:6255, south of the equator. */
    private static final String LETICIA =
        "+proj=col_urban +lat_0=-4.19768404722222 +lon_0=-69.9428110583333 +x_0=25978.217 "
            + "+y_0=27501.365 +h_0=89.7 +ellps=GRS80 +units=m +no_defs";

    /** proj4js's WKT2 of EPSG:6247, which is {@code projinfo EPSG:6247 -o WKT2:2019}. */
    private static final String BOGOTA_WKT2 =
        ProjCrsExports.get("EPSG:6247", ProjCrsExports.WKT2);

    /** proj4js's Esri WKT of the Bogota grid in international feet. */
    private static final String BOGOTA_ESRI_FEET =
        "PROJCS[\"MAGNA_Bogota_DC_2005\",GEOGCS[\"GCS_MAGNA\",DATUM[\"D_MAGNA\","
            + "SPHEROID[\"GRS_1980\",6378137.0,298.257222101]],PRIMEM[\"Greenwich\",0.0],"
            + "UNIT[\"Degree\",0.0174532925199433]],PROJECTION[\"IGAC_Plano_Cartesiano\"],"
            + "PARAMETER[\"False_Easting\",302935.95472440944],"
            + "PARAMETER[\"False_Northing\",358664.5833333333],"
            + "PARAMETER[\"Longitude_Of_Center\",-74.1465916666667],"
            + "PARAMETER[\"Latitude_Of_Center\",4.68048611111111],"
            + "PARAMETER[\"Height\",8366.141732283464],UNIT[\"Foot\",0.3048]]";

    @BeforeEach
    void setUp() {
        ProjectionRegistry.reset();
        ProjectionRegistry.start();
    }

    @Test
    void projectsTheProj4jsPoints() {
        String wgs84 = "+proj=longlat +datum=WGS84 +no_defs";
        assertPoint(wgs84, LETICIA, -69.92, -4.21, 28510.761812, 26139.407986, 1e-2, 1e-6);
        assertPoint(wgs84, BOGOTA_WKT2, -74.25, 4.8, 80859.03296, 122543.174293, 1e-2, 1e-6);
        assertPoint(wgs84, BOGOTA_ESRI_FEET, -74.25, 4.8, 265285.541208, 402044.53508,
            1e-2, 1e-6);
        // the points proj4js dropped as redundant
        assertPoint(wgs84, BOGOTA, -74.25, 4.8, 80859.032960, 122543.174293, 1e-2, 1e-6);
        assertPoint(wgs84, MEDELLIN, -75.6, 6.25, 831492.037889, 1183116.786034, 1e-2, 1e-6);
    }

    @Test
    void agreesWithProjAcrossTheCities() {
        assertPoint(GRS80, BOGOTA, -74.25, 4.8, 80859.032960, 122543.174293, 1e-6, 1e-7);
        assertPoint(GRS80, BOGOTA, -74, 4.5, 108609.923452, 89356.176144, 1e-6, 1e-7);
        assertPoint(GRS80, BOGOTA, -73.98, 4.85, 110821.207616, 128075.830614, 1e-6, 1e-7);
        assertPoint(GRS80, BOGOTA, -74.27, 4.45, 78632.787870, 83824.372545, 1e-6, 1e-7);
        assertPoint(GRS80, MEDELLIN, -75.6, 6.25, 831492.037889, 1183116.786034, 1e-6, 1e-7);
        assertPoint(GRS80, MEDELLIN, -75.5, 6.15, 842562.234121, 1172055.727821, 1e-6, 1e-7);
        assertPoint(GRS80, LETICIA, -69.92, -4.21, 28510.761812, 26139.407986, 1e-6, 1e-7);
        assertPoint(GRS80, LETICIA, -69.97, -4.15, 22959.398356, 32774.299900, 1e-6, 1e-7);
        assertPoint(GRS80, LETICIA, -69.9, -4.25, 30730.971615, 21716.043294, 1e-6, 1e-7);
        // The origin maps to the false origin
        assertPoint(GRS80, BOGOTA, -74.1465916666667, 4.68048611111111,
            92334.879, 109320.965, 1e-6, 1e-9);
    }

    @Test
    void theInverseIsProjsApproximation() {
        // proj -I on each easting and northing: not the longitude and latitude that
        // went in, but 1e-9 to 5e-9 degrees from them
        Converter bogota = Proj4.proj4(GRS80, BOGOTA);
        double[][] cases = {
            {80859.032960, 122543.174293, -74.2499999991, 4.7999999967},
            {108609.923452, 89356.176144, -74.0000000013, 4.5000000047},
            {110821.207616, 128075.830614, -73.9800000015, 4.8499999953},
            {78632.787870, 83824.372545, -74.2699999989, 4.4500000059},
        };

        for (double[] c : cases) {
            Point ll = bogota.inverse(new Point(c[0], c[1]));
            assertEquals(c[2], ll.x, 2e-10, "longitude of " + c[0] + ", " + c[1]);
            assertEquals(c[3], ll.y, 2e-10, "latitude of " + c[0] + ", " + c[1]);
        }
    }

    @Test
    void projectsElsewhereOnAnotherEllipsoidWithANegativeFalseEasting() {
        String other = "+proj=col_urban +lat_0=45 +lon_0=10 +x_0=-1000 +y_0=5000 +h_0=300 "
            + "+ellps=intl +units=m +no_defs";
        String international = "+proj=longlat +ellps=intl +no_defs";

        assertPoint(international, other, 10.2, 45.1, 14743.383341, 16133.454368, 1e-6, 1e-7);
        assertPoint(international, other, 9.7, 44.8, -24738.412145, -17184.020322, 1e-6, 1e-7);
        // an origin below the ellipsoid
        assertPoint(international, other.replace("+h_0=300", "+h_0=-50"), 10.2, 45.1,
            14742.520951, 16132.842442, 1e-6, 1e-7);
    }

    @Test
    void writesItsCoordinatesInTheUnitOfTheCrs() {
        // The false origin and the height stay in metres, the coordinates are in US
        // survey feet
        assertPoint(GRS80, BOGOTA.replace("+units=m", "+units=us-ft"), -74.25, 4.8,
            265285.010637, 402043.730991, 1e-5, 1e-7);
    }

    @Test
    void projectsOnASphere() {
        String sphere = BOGOTA.replace("+ellps=GRS80", "+R=6371000");
        String sphereGeographic = "+proj=longlat +R=6371000 +no_defs";

        assertPoint(sphereGeographic, sphere, -74.25, 4.8, 80872.137616, 122616.466101,
            1e-6, 1e-9);
        assertPoint(sphereGeographic, sphere, -74, 4.5, 108591.384474, 89245.489798,
            1e-6, 1e-9);
    }

    @Test
    void theOriginHeightIsHZeroAndDefaultsToZero() {
        // PROJ's col_urban reads +h_0 and nothing else: cs2cs gives the first point for
        // +h=2550 as for no height. proj4js takes +h for the origin height too.
        String withoutHeight = BOGOTA.replace("+h_0=2550 ", "");

        assertPoint(GRS80, withoutHeight, -74.25, 4.8, 80863.619105, 122537.854889, 1e-6, 1e-9);
        assertPoint(GRS80, withoutHeight + " +h_0=0", -74.25, 4.8,
            80863.619105, 122537.854889, 1e-6, 1e-9);
        assertPoint(GRS80, withoutHeight + " +h=2550", -74.25, 4.8,
            80863.619105, 122537.854889, 1e-6, 1e-9);
        assertPoint(GRS80, withoutHeight + " +h=2550 +h_0=100", -74.25, 4.8,
            80863.439256, 122538.063493, 1e-6, 1e-9);

        assertEquals(2550.0, ProjString.parse(BOGOTA).getH0(), 0.0);
        assertNull(ProjString.parse(BOGOTA).getH());
        assertNull(ProjString.parse(withoutHeight).getH0());
    }

    @Test
    void aSatelliteHeightIsNotAnOriginHeightEither() {
        // +h_0 does not stand in for the +h of another projection; PROJ rejects this too
        assertThrows(IllegalArgumentException.class,
            () -> new Proj("+proj=geos +h_0=35785831 +lon_0=0 +ellps=WGS84"));
        String geostationary = CRSSerializer.toProjString(
            new Proj("+proj=geos +h=35785831 +lon_0=0 +ellps=WGS84"));
        assertTrue(geostationary.contains(" +h=3.5785831E7"), geostationary);
        assertFalse(geostationary.contains("+h_0"), geostationary);
    }

    @Test
    void theNamesAreRegistered() {
        for (String name : new String[] {
                "col_urban", "Colombia Urban", "Colombia_Urban", "IGAC_Plano_Cartesiano"}) {
            assertTrue(ProjectionRegistry.get(name) instanceof ColombiaUrban, name);
            assertEquals("col_urban", ProjectionRegistry.resolveProjCode(name), name);
        }
        assertTrue(ProjectionRegistry.isValidProjCode("col_urban"));
    }

    @Test
    void readsEveryFormProjWritesForTheUrbanGrids() {
        // cs2cs "+proj=longlat +ellps=GRS80 +type=crs" +to EPSG:<code>: northing, easting.
        // The WKT2 and PROJJSON forms declare the northing first; PROJ's Esri WKT1 and
        // PROJ string forms declare no axes. PROJ has no GDAL WKT1 form of the method.
        double[][] bogota = {
            {-74.25, 4.8, 80859.032960, 122543.174293},
            {-74, 4.5, 108609.923452, 89356.176144},
            {-73.98, 4.85, 110821.207616, 128075.830614},
        };
        double[][] leticia = {
            {-69.92, -4.21, 28510.761812, 26139.407986},
            {-69.97, -4.15, 22959.398356, 32774.299900},
        };
        assertForms("EPSG:6247", bogota);
        assertForms("EPSG:6255", leticia);
    }

    private static void assertForms(String code, double[][] points) {
        assertEquals(6, ProjCrsExports.formats(code).size(), code);
        assertFalse(ProjCrsExports.has(code, ProjCrsExports.WKT1_GDAL), code);
        for (String format : ProjCrsExports.formats(code)) {
            boolean northingFirst =
                format.startsWith("WKT2") || ProjCrsExports.PROJJSON.equals(format);
            for (double[] p : points) {
                ProjCrsExports.assertPoint(code, format, p[0], p[1],
                    northingFirst ? p[3] : p[2], northingFirst ? p[2] : p[3], 1e-6, 1e-7);
            }
        }
    }

    @Test
    void theSimplifiedWkt2ReadsTheSameDefinitionAsTheFullOne() {
        for (String code : new String[] {"EPSG:6247", "EPSG:6255"}) {
            ProjectionDef full = WktParser.parse(ProjCrsExports.get(code, ProjCrsExports.WKT2));
            ProjectionDef simplified = WktParser.parse(
                ProjCrsExports.get(code, ProjCrsExports.WKT2_SIMPLIFIED));

            assertEquals("Colombia Urban", simplified.getProjName(), code);
            assertEquals(full.getLat0(), simplified.getLat0(), 0.0, code);
            assertEquals(full.getLong0(), simplified.getLong0(), 0.0, code);
            assertEquals(full.getX0(), simplified.getX0(), 0.0, code);
            assertEquals(full.getY0(), simplified.getY0(), 0.0, code);
            assertEquals(full.getH(), simplified.getH(), 0.0, code);
            assertEquals(full.getAxis(), simplified.getAxis(), code);
        }
        ProjectionDef bogota = WktParser.parse(
            ProjCrsExports.get("EPSG:6247", ProjCrsExports.WKT2_SIMPLIFIED));
        assertEquals(2550.0, bogota.getH(), 0.0);
        assertEquals(92334.879, bogota.getX0(), 0.0);
        assertEquals(Math.toRadians(4.68048611111111), bogota.getLat0(), 1e-12);
    }

    @Test
    void exportsEveryFormatAndRoundTrips() {
        Proj original = new Proj(BOGOTA);
        String projString = CRSSerializer.toProjString(original);
        String wkt1 = CRSSerializer.toWkt1(original);
        String wkt2 = CRSSerializer.toWkt2(original);
        String projJson = CRSSerializer.toProjJson(original, false);

        assertTrue(projString.startsWith("+proj=col_urban "), projString);
        assertTrue(projString.contains(" +h_0=2550.0 "), projString);
        assertFalse(projString.contains("+h="), projString);
        // The WKT1 of Esri, the only one there is for the method
        assertTrue(wkt1.contains("PROJECTION[\"IGAC_Plano_Cartesiano\"],"
            + "PARAMETER[\"False_Easting\",92334.879],PARAMETER[\"False_Northing\",109320.965],"
            + "PARAMETER[\"Longitude_Of_Center\",-74.1465916666667],"
            + "PARAMETER[\"Latitude_Of_Center\",4.68048611111111],"
            + "PARAMETER[\"Height\",2550.0],UNIT[\"metre\",1.0]"), wkt1);
        // The parameters of EPSG method 1052
        assertTrue(wkt2.contains("METHOD[\"Colombia Urban\"],"
            + "PARAMETER[\"Latitude of natural origin\",4.68048611111111,"), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"Longitude of natural origin\",-74.1465916666667,"),
            wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"False easting\",92334.879,"), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"False northing\",109320.965,"), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"Projection plane origin height\",2550.0,"
            + "LENGTHUNIT[\"metre\",1.0]]"), wkt2);
        assertTrue(projJson.contains("\"method\":{\"name\":\"Colombia Urban\"}"), projJson);
        assertTrue(projJson.contains(
            "{\"name\":\"Projection plane origin height\",\"value\":2550.0"), projJson);

        for (String exported : new String[] {projString, wkt1, wkt2, projJson}) {
            Proj reparsed = new Proj(exported);
            assertTrue(reparsed.getProjection() instanceof ColombiaUrban, exported);
            assertEquals(2550.0, ColombiaUrban.resolveOriginHeight(reparsed.getParams()),
                1e-9, exported);
            assertPoint(GRS80, exported, -74.25, 4.8, 80859.032960, 122543.174293, 1e-6, 1e-7);
            assertPoint(GRS80, exported, -74, 4.5, 108609.923452, 89356.176144, 1e-6, 1e-7);
            assertTrue(CRSSerializer.toProjString(reparsed).contains(" +h_0=2550.0 "), exported);
        }
    }

    @Test
    void theHeightOfAGridInFeetIsExportedInFeetWhereTheFormatSaysSo() {
        // WKT1 gives its linear parameters in the unit of the CRS; a PROJ string and
        // PROJJSON give the height in metres
        Proj feet = new Proj(BOGOTA_ESRI_FEET);
        assertEquals(2550.0, ColombiaUrban.resolveOriginHeight(feet.getParams()), 1e-9);

        String projString = CRSSerializer.toProjString(feet);
        String wkt1 = CRSSerializer.toWkt1(feet);
        String wkt2 = CRSSerializer.toWkt2(feet);
        String projJson = CRSSerializer.toProjJson(feet, false);
        assertTrue(projString.contains(" +h_0=2550.0"), projString);
        assertFalse(projString.contains("+h="), projString);
        assertTrue(wkt1.contains("PARAMETER[\"Height\",8366.14173228346"), wkt1);
        assertTrue(wkt2.contains("PARAMETER[\"Projection plane origin height\",8366.14173228346"),
            wkt2);

        for (String exported : new String[] {projString, wkt1, wkt2, projJson}) {
            assertEquals(2550.0, ColombiaUrban.resolveOriginHeight(
                new Proj(exported).getParams()), 1e-9, exported);
            assertPoint(GRS80, exported, -74.25, 4.8, 265285.541208, 402044.535080, 1e-6, 1e-7);
        }
    }

    @Test
    void theHeightOfAnInnerProjectionSurvivesTheExport() {
        // ob_tran hands +h_0 to its inner projection. proj gives this point, and
        // (80847.853899, -4853627.742584) without the height.
        String oblique = BOGOTA.replace("+proj=col_urban",
            "+proj=ob_tran +o_proj=col_urban +o_lat_p=45 +o_lon_p=0");
        Point expected = Proj4.proj4(GRS80, oblique).forward(new Point(-74.25, 4.8));
        assertEquals(80843.261451, expected.x, 1e-6);
        assertEquals(-4855623.452220, expected.y, 1e-6);

        String exported = CRSSerializer.toProjString(new Proj(oblique));

        assertTrue(exported.contains(" +o_proj=col_urban "), exported);
        assertTrue(exported.contains(" +h_0=2550.0 "), exported);
        assertFalse(exported.contains("+h="), exported);
        Point actual = Proj4.proj4(GRS80, exported).forward(new Point(-74.25, 4.8));
        assertEquals(80843.261451, actual.x, 1e-6, exported);
        assertEquals(-4855623.452220, actual.y, 1e-6, exported);

        String plain = CRSSerializer.toProjString(new Proj(oblique.replace(" +h_0=2550", "")));
        Point unraised = Proj4.proj4(GRS80, plain).forward(new Point(-74.25, 4.8));
        assertEquals(80847.853899, unraised.x, 1e-6, plain);
        assertEquals(-4853627.742584, unraised.y, 1e-6, plain);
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
