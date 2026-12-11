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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Transverse Mercator (South Orientated), EPSG method 9808: the Lo grids of southern
 * Africa, such as EPSG:2046 (Hartebeesthoek94 / Lo15), EPSG:22275 (Cape / Lo15) and
 * EPSG:29375 (Schwarzeck / Lo22/15, in German legal metres). The method counts its
 * coordinates and its false origin westwards and southwards.
 *
 * <p>The points marked proj4js are the tests of proj4js 91140f3 and d7fd394. The other
 * expected values are from PROJ 9.8.1 ({@code cs2cs}), except with a false origin: PROJ
 * refuses a south orientated CRS with one ("Unsupported value for False easting"), so
 * those values follow the formulas of EPSG guidance note 7-2, westing = FE - easting and
 * southing = FN - northing, from the plain Transverse Mercator of PROJ.</p>
 */
class SouthOrientatedTransverseMercatorTest {

    private static final String WGS84 = "+proj=longlat +datum=WGS84 +no_defs";

    /** proj4js's WKT1 of EPSG:2046, which is {@code projinfo EPSG:2046 -o WKT1:GDAL}. */
    private static final String LO15_WKT1 =
        ProjCrsExports.get("EPSG:2046", ProjCrsExports.WKT1_GDAL);
    /** proj4js's WKT2 of EPSG:2046, which is {@code projinfo EPSG:2046 -o WKT2:2019}. */
    private static final String LO15_WKT2 =
        ProjCrsExports.get("EPSG:2046", ProjCrsExports.WKT2);
    /** proj4js: "no EPSG Lo grid has a false origin, so add one". */
    private static final String LO15_WITH_FALSE_ORIGIN = LO15_WKT1
        .replace("\"false_easting\",0", "\"false_easting\",1000")
        .replace("\"false_northing\",0", "\"false_northing\",2000");

    /** A grid of this method north of the equator, with a scale and a false origin. */
    private static final String NORTHERN =
        "PROJCS[\"South orientated\",GEOGCS[\"GRS 1980\",DATUM[\"unknown\","
            + "SPHEROID[\"GRS 1980\",6378137,298.257222101]],PRIMEM[\"Greenwich\",0],"
            + "UNIT[\"degree\",0.0174532925199433]],"
            + "PROJECTION[\"Transverse_Mercator_South_Orientated\"],"
            + "PARAMETER[\"latitude_of_origin\",10],PARAMETER[\"central_meridian\",-60],"
            + "PARAMETER[\"scale_factor\",0.9996],PARAMETER[\"false_easting\",300000],"
            + "PARAMETER[\"false_northing\",5000000],UNIT[\"metre\",1]]";

    @BeforeEach
    void setUp() {
        ProjectionRegistry.reset();
        ProjectionRegistry.start();
    }

    @Test
    void projectsTheProj4jsPointWithoutEnforcingTheAxes() {
        // Without the axes enforced the coordinates are the easting and northing: the
        // negated westing and southing
        Converter lo15 = Proj4.proj4(WGS84, LO15_WKT2);

        Point xy = lo15.forward(new Point(14.5, -22.95));
        assertEquals(-51280.5851456271, xy.x, 1e-2);
        assertEquals(-2539087.6449357755, xy.y, 1e-2);
        Point ll = lo15.inverse(new Point(-51280.5851456271, -2539087.6449357755));
        assertEquals(14.5, ll.x, 1e-6);
        assertEquals(-22.95, ll.y, 1e-6);
    }

    @Test
    void givesWestingsAndSouthingsForWkt1WithoutAxis() {
        // proj4js: "should give westings for south and west orientated WKT1 without AXIS"
        Point shifted = Proj4.proj4("WGS84", LO15_WITH_FALSE_ORIGIN)
            .forward(new Point(14.5, -22.95), true);
        assertEquals(52280.5851456271, shifted.x, 0.01, "westing with a false westing");
        assertEquals(2541087.6449357755, shifted.y, 0.01, "southing with a false southing");

        // cs2cs for EPSG:2046
        Converter lo15 = Proj4.proj4("WGS84", LO15_WKT1);
        Point westSouth = lo15.forward(new Point(14.5, -22.95), true);
        assertEquals(51280.585146, westSouth.x, 1e-6, "westing");
        assertEquals(2539087.644936, westSouth.y, 1e-6, "southing");
        Point back = lo15.inverse(westSouth, true);
        assertEquals(14.5, back.x, 1e-9);
        assertEquals(-22.95, back.y, 1e-9);
    }

    @Test
    void theMethodMakesAnUndeclaredAxisOrderWestSouth() {
        assertEquals("wsu", new Proj(LO15_WKT1).getParams().axis);
        assertEquals("wsu", new Proj(LO15_WKT2).getParams().axis);
        assertEquals("wsu", new Proj(
            ProjCrsExports.get("EPSG:2046", ProjCrsExports.WKT1_ESRI)).getParams().axis);
        // A plain Transverse Mercator keeps the default
        assertEquals("enu", new Proj(LO15_WKT1.replace(
            "Transverse_Mercator_South_Orientated", "Transverse_Mercator")).getParams().axis);
    }

    @Test
    void aDeclaredAxisOrderIsKept() {
        // Southing before westing, which no EPSG grid of the method has
        String southingFirst = LO15_WKT1.replace(",AUTHORITY[\"EPSG\",\"2046\"]]",
            ",AXIS[\"Southing\",SOUTH],AXIS[\"Westing\",WEST]]");
        assertEquals("swu", new Proj(southingFirst).getParams().axis);

        Point southWest = Proj4.proj4("WGS84", southingFirst)
            .forward(new Point(14.5, -22.95), true);
        assertEquals(2539087.644936, southWest.x, 1e-6, "southing");
        assertEquals(51280.585146, southWest.y, 1e-6, "westing");
    }

    @Test
    void countsItsFalseOriginWestwardsAndSouthwards() {
        // The plain projection gives (86926.049708, 276562.518039) and
        // (-121136.018949, -187781.056523); westing = 300000 - easting and
        // southing = 5000000 - northing
        Converter northern = Proj4.proj4("+proj=longlat +ellps=GRS80 +no_defs", NORTHERN);

        Point east = northern.forward(new Point(-59.2, 12.5), true);
        assertEquals(213073.950292, east.x, 1e-6, "westing east of the central meridian");
        assertEquals(4723437.481961, east.y, 1e-6, "southing north of the origin");
        Point west = northern.forward(new Point(-61.1, 8.3), true);
        assertEquals(421136.018949, west.x, 1e-6, "westing west of the central meridian");
        assertEquals(5187781.056523, west.y, 1e-6, "southing south of the origin");

        Point back = northern.inverse(new Point(421136.018949, 5187781.056523), true);
        assertEquals(-61.1, back.x, 1e-9);
        assertEquals(8.3, back.y, 1e-9);

        // and as easting and northing without the axes enforced
        Point eastNorth = northern.forward(new Point(-59.2, 12.5));
        assertEquals(-213073.950292, eastNorth.x, 1e-6);
        assertEquals(-4723437.481961, eastNorth.y, 1e-6);
    }

    @Test
    void readsTheScaleFactorUnderItsEpsgNameInWkt1() {
        // PROJ writes the WKT1:ESRI form of this method with the EPSG parameter names.
        // cs2cs for projinfo's form of EPSG:2046 with the scale factor set to 0.9996.
        String scaled = ProjCrsExports.get("EPSG:2046", ProjCrsExports.WKT1_ESRI)
            .replace("\"Scale factor at natural origin\",1.0",
                "\"Scale factor at natural origin\",0.9996");
        assertEquals(0.9996, WktParser.parse(scaled).getK0(), 0.0);

        Point westSouth = Proj4.proj4("WGS84", scaled).forward(new Point(14.5, -22.95), true);
        assertEquals(51260.072912, westSouth.x, 1e-6);
        assertEquals(2538072.009878, westSouth.y, 1e-6);
    }

    @Test
    void projectsOnASphere() {
        // proj +proj=tmerc +lat_0=0 +lon_0=15 +k=1 +R=6371000, negated
        String sphere = LO15_WKT1.replace(
            "SPHEROID[\"WGS 84\",6378137,298.257223563,AUTHORITY[\"EPSG\",\"7030\"]]",
            "SPHEROID[\"Sphere\",6371000,0]");

        Point westSouth = Proj4.proj4("+proj=longlat +R=6371000 +no_defs", sphere)
            .forward(new Point(14.5, -22.95), true);
        assertEquals(51197.125021, westSouth.x, 1e-6);
        assertEquals(2552010.673773, westSouth.y, 1e-6);
    }

    @Test
    void theNamesAreRegistered() {
        for (String name : new String[] {
                "Transverse_Mercator_South_Orientated", "Transverse Mercator (South Orientated)"}) {
            assertTrue(ProjectionRegistry.get(name) instanceof ExtendedTransverseMercator, name);
            assertEquals("tmerc", ProjectionRegistry.resolveProjCode(name), name);
            ProjectionParams params = new ProjectionParams();
            params.projName = name;
            assertTrue(ExtendedTransverseMercator.isSouthOrientated(params), name);
        }
        ProjectionParams plain = new ProjectionParams();
        plain.projName = "Transverse_Mercator";
        assertFalse(ExtendedTransverseMercator.isSouthOrientated(plain));
    }

    @Test
    void readsEveryFormProjWritesForTheLoGrids() {
        // cs2cs "+proj=longlat <ellipsoid> +type=crs" +to EPSG:<code>: westing, southing.
        // PROJ's WKT1 forms declare no axes; the method gives them.
        double[][] hartebeesthoek = {
            {14.5, -22.95, 51280.585146, 2539087.644936},
            {15.4, -22.7, -41099.316168, 2511370.366801},
            {14.4, -23.1, 61468.897676, 2555738.326495},
        };
        double[][] cape = {
            {14.5, -22.95, 51281.912620, 2538874.950320},
            {15.9, -33.2, -83921.863327, 3675014.241545},
            {14.2, -29.5, 77576.728322, 3264699.631872},
        };
        // German legal metres, on an ellipsoid given in German legal metres
        double[][] schwarzeck = {
            {14.5, -22.95, 51274.558669, 105276.610919},
            {15.6, -25, -60563.636412, 332354.273944},
            {14.2, -18, 84716.319560, -442591.765054},
        };
        assertForms("EPSG:2046", hartebeesthoek, 1e-6);
        assertForms("EPSG:22275", cape, 1e-6);
        // PROJ computes this CRS on its bess_nam ellipsoid, whose semi-major axis of
        // 6377483.865 m is rounded to the millimetre. The WKT and PROJJSON forms give
        // 6377397.155 German legal metres, which is 6377483.86528 m: 4e-11 of the
        // distance from the origin more.
        assertForms("EPSG:29375", schwarzeck, 1e-4);
    }

    private static void assertForms(String code, double[][] points, double tolerance) {
        assertEquals(7, ProjCrsExports.formats(code).size(), code);
        for (String format : ProjCrsExports.formats(code)) {
            for (double[] p : points) {
                ProjCrsExports.assertPoint(code, format, p[0], p[1], p[2], p[3],
                    tolerance, 1e-9);
            }
        }
    }

    @Test
    void theSimplifiedWkt2ReadsTheSameDefinitionAsTheFullOne() {
        for (String code : new String[] {"EPSG:2046", "EPSG:22275", "EPSG:29375"}) {
            ProjectionDef full = WktParser.parse(ProjCrsExports.get(code, ProjCrsExports.WKT2));
            ProjectionDef simplified = WktParser.parse(
                ProjCrsExports.get(code, ProjCrsExports.WKT2_SIMPLIFIED));

            assertEquals("Transverse Mercator (South Orientated)", simplified.getProjName(), code);
            assertEquals(Math.toRadians(15), simplified.getLong0(), 1e-12, code);
            assertEquals(1.0, simplified.getK0(), 0.0, code);
            assertEquals("wsu", simplified.getAxis(), code);
            assertEquals(full.getLat0(), simplified.getLat0(), 0.0, code);
            assertEquals(full.getLong0(), simplified.getLong0(), 0.0, code);
            assertEquals(full.getX0(), simplified.getX0(), 0.0, code);
            assertEquals(full.getY0(), simplified.getY0(), 0.0, code);
            assertEquals(full.getA(), simplified.getA(), 0.0, code);
            assertEquals(full.getRf(), simplified.getRf(), 0.0, code);
            assertEquals(full.getToMeter(), simplified.getToMeter(), 0.0, code);
            assertEquals(full.getAxis(), simplified.getAxis(), code);
        }
    }

    @Test
    void exportsEveryFormatAndRoundTrips() {
        Proj original = new Proj(NORTHERN);
        String projString = CRSSerializer.toProjString(original);
        String wkt1 = CRSSerializer.toWkt1(original);
        String wkt2 = CRSSerializer.toWkt2(original);
        String projJson = CRSSerializer.toProjJson(original, false);

        // A PROJ string has no such method: it is the plain projection with west and
        // south axes, whose false origin is added to the easting and northing
        assertTrue(projString.startsWith("+proj=tmerc "), projString);
        assertTrue(projString.contains(" +x_0=-300000.0 "), projString);
        assertTrue(projString.contains(" +y_0=-5000000.0 "), projString);
        assertTrue(projString.contains(" +axis=wsu "), projString);
        assertTrue(wkt1.contains("PROJECTION[\"Transverse_Mercator_South_Orientated\"]"), wkt1);
        assertTrue(wkt1.contains("PARAMETER[\"false_easting\",300000.0]"), wkt1);
        assertTrue(wkt1.contains("PARAMETER[\"false_northing\",5000000.0]"), wkt1);
        assertTrue(wkt1.contains("AXIS[\"Westing\",WEST],AXIS[\"Southing\",SOUTH]"), wkt1);
        assertTrue(wkt2.contains("METHOD[\"Transverse Mercator (South Orientated)\"]"), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"False easting\",300000.0,"), wkt2);
        assertTrue(wkt2.contains("AXIS[\"westing\",west,ORDER[1]],AXIS[\"southing\",south,ORDER[2]]"),
            wkt2);
        assertTrue(projJson.contains(
            "\"method\":{\"name\":\"Transverse Mercator (South Orientated)\"}"), projJson);
        assertTrue(projJson.contains("{\"name\":\"False easting\",\"value\":300000.0"), projJson);

        for (String exported : new String[] {projString, wkt1, wkt2, projJson}) {
            Converter converter = Proj4.proj4("+proj=longlat +ellps=GRS80 +no_defs", exported);
            Point westSouth = converter.forward(new Point(-59.2, 12.5), true);
            assertEquals(213073.950292, westSouth.x, 1e-6, exported);
            assertEquals(4723437.481961, westSouth.y, 1e-6, exported);
            Point eastNorth = converter.forward(new Point(-61.1, 8.3));
            assertEquals(-421136.018949, eastNorth.x, 1e-6, exported);
            assertEquals(-5187781.056523, eastNorth.y, 1e-6, exported);
            Point back = converter.inverse(westSouth, true);
            assertEquals(-59.2, back.x, 1e-9, exported);
            assertEquals(12.5, back.y, 1e-9, exported);
        }
        for (String exported : new String[] {wkt1, wkt2, projJson}) {
            assertTrue(ExtendedTransverseMercator.isSouthOrientated(
                new Proj(exported).getParams()), exported);
        }
    }

    @Test
    void aPlainProjectionWithWestAndSouthAxesStaysPlain() {
        // +x_0 of a PROJ string is added to the easting, whatever the axes
        Proj plain = new Proj("+proj=tmerc +axis=wsu +lat_0=0 +lon_0=15 +k=1 +x_0=1000 "
            + "+y_0=2000 +ellps=WGS84 +units=m +no_defs");

        assertFalse(ExtendedTransverseMercator.isSouthOrientated(plain.getParams()));
        assertTrue(CRSSerializer.toProjString(plain).contains(" +x_0=1000.0 "));
        assertTrue(CRSSerializer.toWkt2(plain).contains("METHOD[\"Transverse Mercator\"]"));
        Point westSouth = Proj4.proj4("WGS84", CRSSerializer.toWkt2(plain))
            .forward(new Point(14.5, -22.95), true);
        assertEquals(51280.585146 - 1000, westSouth.x, 1e-6);
        assertEquals(2539087.644936 - 2000, westSouth.y, 1e-6);
    }
}
