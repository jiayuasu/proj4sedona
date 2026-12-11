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
 * Lambert Conic Conformal (West Orientated), EPSG method 9826: the Lambert grids of the
 * Faroe Islands, Iceland and Greenland, such as EPSG:3145 (ETRS89 / Faroe Lambert),
 * EPSG:3052 (Reykjavik 1900 / Lambert 1900) and EPSG:2218 (Scoresbysund 1952 / Greenland
 * zone 5 east). The method counts its first coordinate and its false easting westwards.
 *
 * <p>The points marked proj4js are the tests of proj4js 91140f3 and d7fd394. PROJ 9.8.1
 * does not implement the method: {@code cs2cs} gives no result for these CRSs and
 * {@code projinfo -o PROJ} reports "Unsupported conversion method". The other expected
 * values therefore follow the formulas of EPSG guidance note 7-2, westing = FE - easting
 * and northing = FN + northing, from the plain one-parallel Lambert of PROJ
 * ({@code proj +proj=lcc +lat_1=<lat_0> +lat_0=... +k_0=...}), which is also what
 * {@code cs2cs} gives for that plain projection with {@code +x_0=-FE +axis=wnu}.</p>
 */
class WestOrientatedLambertConformalConicTest {

    private static final String WGS84 = "+proj=longlat +datum=WGS84 +no_defs";

    /** proj4js's WKT1 of EPSG:3145, which is {@code projinfo EPSG:3145 -o WKT1:GDAL}. */
    private static final String FAROE_WKT1 =
        ProjCrsExports.get("EPSG:3145", ProjCrsExports.WKT1_GDAL);
    /** proj4js's WKT2 of EPSG:3145, which is {@code projinfo EPSG:3145 -o WKT2:2019}. */
    private static final String FAROE_WKT2 =
        ProjCrsExports.get("EPSG:3145", ProjCrsExports.WKT2);

    /** A grid of this method south of the equator, with a scale and a false origin. */
    private static final String SOUTHERN =
        "PROJCS[\"West orientated\",GEOGCS[\"WGS 84\",DATUM[\"unknown\","
            + "SPHEROID[\"WGS 84\",6378137,298.257223563]],PRIMEM[\"Greenwich\",0],"
            + "UNIT[\"degree\",0.0174532925199433]],"
            + "PROJECTION[\"Lambert_Conic_Conformal_(West_Orientated)\"],"
            + "PARAMETER[\"latitude_of_origin\",-35],PARAMETER[\"central_meridian\",150],"
            + "PARAMETER[\"scale_factor\",0.9998],PARAMETER[\"false_easting\",200000],"
            + "PARAMETER[\"false_northing\",100000],UNIT[\"metre\",1]]";
    private static final String WGS84_ELLIPSOID = "+proj=longlat +ellps=WGS84 +no_defs";

    @BeforeEach
    void setUp() {
        ProjectionRegistry.reset();
        ProjectionRegistry.start();
    }

    @Test
    void projectsTheProj4jsPointWithoutEnforcingTheAxes() {
        // Without the axes enforced the first coordinate is the easting: the negated
        // westing
        Converter faroe = Proj4.proj4(WGS84, FAROE_WKT2);

        Point xy = faroe.forward(new Point(-6.8, 62));
        assertEquals(-384745.9423668215, xy.x, 1e-2);
        assertEquals(501953.9021221676, xy.y, 1e-2);
        Point ll = faroe.inverse(new Point(-384745.9423668215, 501953.9021221676));
        assertEquals(-6.8, ll.x, 1e-6);
        assertEquals(62, ll.y, 1e-6);
    }

    @Test
    void givesAWestingForWkt1WithoutAxis() {
        // proj4js: "should give westings for south and west orientated WKT1 without AXIS"
        Point westNorth = Proj4.proj4("WGS84", FAROE_WKT1).forward(new Point(-6.8, 62), true);

        assertEquals(384745.9423668215, westNorth.x, 0.01, "westing");
        assertEquals(501953.9021221676, westNorth.y, 0.01, "northing");
    }

    @Test
    void keepsTheWkt2AxisOrder() {
        // proj4js: "should keep the WKT2 axis order of west orientated Lambert"
        Converter faroe = Proj4.proj4("WGS84", FAROE_WKT2);

        Point northWest = faroe.forward(new Point(-6.8, 62), true);
        assertEquals(501953.9021221676, northWest.x, 0.01, "northing");
        assertEquals(384745.9423668215, northWest.y, 0.01, "westing");
        Point ll = faroe.inverse(northWest, true);
        assertEquals(-6.8, ll.x, 1e-8, "longitude");
        assertEquals(62, ll.y, 1e-8, "latitude");
    }

    @Test
    void theMethodMakesAnUndeclaredAxisOrderWestNorth() {
        assertEquals("wnu", new Proj(FAROE_WKT1).getParams().axis);
        assertEquals("wnu", new Proj(
            ProjCrsExports.get("EPSG:3145", ProjCrsExports.WKT1_ESRI)).getParams().axis);
        // EPSG:3145 declares the northing first, EPSG:3052 the westing
        assertEquals("nwu", new Proj(FAROE_WKT2).getParams().axis);
        assertEquals("wnu", new Proj(
            ProjCrsExports.get("EPSG:3052", ProjCrsExports.WKT2)).getParams().axis);
    }

    @Test
    void countsItsFalseEastingWestwardsSouthOfTheEquator() {
        // proj for the plain projection gives (138565.179760, 109874.481086) and
        // (-179195.911126, -168211.274324); westing = 200000 - easting and
        // northing = 100000 + northing
        Converter southern = Proj4.proj4(WGS84_ELLIPSOID, SOUTHERN);

        Point east = southern.forward(new Point(151.5, -34), true);
        assertEquals(61434.820240, east.x, 1e-6, "westing east of the central meridian");
        assertEquals(209874.481086, east.y, 1e-6, "northing north of the origin");
        Point west = southern.forward(new Point(148, -36.5), true);
        assertEquals(379195.911126, west.x, 1e-6, "westing west of the central meridian");
        assertEquals(-68211.274324, west.y, 1e-6, "northing south of the origin");

        Point back = southern.inverse(new Point(379195.911126, -68211.274324), true);
        assertEquals(148, back.x, 1e-9);
        assertEquals(-36.5, back.y, 1e-9);

        // and as an easting without the axes enforced
        Point eastNorth = southern.forward(new Point(151.5, -34));
        assertEquals(-61434.820240, eastNorth.x, 1e-6);
        assertEquals(209874.481086, eastNorth.y, 1e-6);
    }

    @Test
    void theNamesAreRegistered() {
        for (String name : new String[] {
                "Lambert Conic Conformal (West Orientated)",
                "Lambert_Conic_Conformal_(West_Orientated)"}) {
            assertTrue(ProjectionRegistry.get(name) instanceof LambertConformalConic, name);
            assertEquals("lcc", ProjectionRegistry.resolveProjCode(name), name);
            ProjectionParams params = new ProjectionParams();
            params.projName = name;
            assertTrue(LambertConformalConic.isWestOrientated(params), name);
        }
        ProjectionParams plain = new ProjectionParams();
        plain.projName = "Lambert_Conformal_Conic_1SP";
        assertFalse(LambertConformalConic.isWestOrientated(plain));
    }

    @Test
    void readsEveryFormProjWritesForTheWestOrientatedGrids() {
        // Westing and northing by the formulas of the method, from proj for the plain
        // projection. EPSG:3145 and EPSG:2218 declare the northing first in WKT2 and
        // PROJJSON; EPSG:3052 declares the westing first; PROJ's WKT1 forms declare no
        // axes and the method gives westing, northing.
        double[][] faroe = {
            {-6.8, 62, 384745.942367, 501953.902122},
            {-7.3, 61.5, 409473.571740, 445464.406862},
            {-10.5, 62.3, 577817.580370, 534333.992628},
        };
        double[][] iceland = {
            {-21.9, 64.1, 140257.793694, -97129.849884},
            {-14.5, 65.3, -210720.857179, 40982.219981},
        };
        double[][] greenland = {
            {-22, 70.5, -74530.874922, 1226.307333},
            {-27, 71.2, 107917.585462, 80770.345031},
        };
        assertForms("EPSG:3145", faroe, true);
        assertForms("EPSG:3052", iceland, false);
        assertForms("EPSG:2218", greenland, true);
    }

    private static void assertForms(String code, double[][] points, boolean northingFirstInWkt2) {
        // PROJ writes no PROJ string for the method
        assertEquals(6, ProjCrsExports.formats(code).size(), code);
        assertFalse(ProjCrsExports.has(code, ProjCrsExports.PROJ), code);
        for (String format : ProjCrsExports.formats(code)) {
            boolean northingFirst = northingFirstInWkt2
                && (format.startsWith("WKT2") || ProjCrsExports.PROJJSON.equals(format));
            for (double[] p : points) {
                ProjCrsExports.assertPoint(code, format, p[0], p[1],
                    northingFirst ? p[3] : p[2], northingFirst ? p[2] : p[3], 1e-6, 1e-9);
            }
        }
    }

    @Test
    void theSimplifiedWkt2ReadsTheSameDefinitionAsTheFullOne() {
        for (String code : new String[] {"EPSG:3145", "EPSG:3052", "EPSG:2218"}) {
            ProjectionDef full = WktParser.parse(ProjCrsExports.get(code, ProjCrsExports.WKT2));
            ProjectionDef simplified = WktParser.parse(
                ProjCrsExports.get(code, ProjCrsExports.WKT2_SIMPLIFIED));

            assertEquals("Lambert Conic Conformal (West Orientated)",
                simplified.getProjName(), code);
            assertEquals(1.0, simplified.getK0(), 0.0, code);
            assertEquals(full.getLat0(), simplified.getLat0(), 0.0, code);
            assertEquals(full.getLat1(), simplified.getLat1(), 0.0, code);
            assertEquals(full.getLong0(), simplified.getLong0(), 0.0, code);
            assertEquals(full.getX0(), simplified.getX0(), 0.0, code);
            assertEquals(full.getY0(), simplified.getY0(), 0.0, code);
            assertEquals(full.getAxis(), simplified.getAxis(), code);
        }
        assertEquals(500000.0, WktParser.parse(
            ProjCrsExports.get("EPSG:3145", ProjCrsExports.WKT2_SIMPLIFIED)).getX0(), 0.0);
        assertEquals(Math.toRadians(62), WktParser.parse(
            ProjCrsExports.get("EPSG:3145", ProjCrsExports.WKT2_SIMPLIFIED)).getLat0(), 1e-12);
    }

    @Test
    void exportsEveryFormatAndRoundTrips() {
        Proj original = new Proj(SOUTHERN);
        String projString = CRSSerializer.toProjString(original);
        String wkt1 = CRSSerializer.toWkt1(original);
        String wkt2 = CRSSerializer.toWkt2(original);
        String projJson = CRSSerializer.toProjJson(original, false);

        // A PROJ string has no such method: it is the plain projection with a west
        // axis, whose false easting is added to the easting
        assertTrue(projString.startsWith("+proj=lcc "), projString);
        assertTrue(projString.contains(" +x_0=-200000.0 "), projString);
        assertTrue(projString.contains(" +y_0=100000.0 "), projString);
        assertTrue(projString.contains(" +axis=wnu "), projString);
        assertTrue(wkt1.contains("PROJECTION[\"Lambert_Conic_Conformal_(West_Orientated)\"]"),
            wkt1);
        assertTrue(wkt1.contains("PARAMETER[\"false_easting\",200000.0]"), wkt1);
        assertTrue(wkt1.contains("AXIS[\"Westing\",WEST],AXIS[\"Northing\",NORTH]"), wkt1);
        assertTrue(wkt2.contains("METHOD[\"Lambert Conic Conformal (West Orientated)\"]"), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"False easting\",200000.0,"), wkt2);
        assertTrue(wkt2.contains("AXIS[\"westing\",west,ORDER[1]],AXIS[\"northing\",north,ORDER[2]]"),
            wkt2);
        assertTrue(projJson.contains(
            "\"method\":{\"name\":\"Lambert Conic Conformal (West Orientated)\"}"), projJson);

        for (String exported : new String[] {projString, wkt1, wkt2, projJson}) {
            Converter converter = Proj4.proj4(WGS84_ELLIPSOID, exported);
            Point westNorth = converter.forward(new Point(151.5, -34), true);
            assertEquals(61434.820240, westNorth.x, 1e-6, exported);
            assertEquals(209874.481086, westNorth.y, 1e-6, exported);
            Point eastNorth = converter.forward(new Point(148, -36.5));
            assertEquals(-379195.911126, eastNorth.x, 1e-6, exported);
            assertEquals(-68211.274324, eastNorth.y, 1e-6, exported);
            Point back = converter.inverse(westNorth, true);
            assertEquals(151.5, back.x, 1e-9, exported);
            assertEquals(-34, back.y, 1e-9, exported);
        }
        for (String exported : new String[] {wkt1, wkt2, projJson}) {
            assertTrue(LambertConformalConic.isWestOrientated(new Proj(exported).getParams()),
                exported);
        }
    }

    @Test
    void theDeclaredAxisOrderOfEpsg3145SurvivesTheExports() {
        Proj faroe = new Proj(FAROE_WKT2);

        for (String exported : new String[] {
                CRSSerializer.toProjString(faroe), CRSSerializer.toWkt1(faroe),
                CRSSerializer.toWkt2(faroe), CRSSerializer.toProjJson(faroe, false)}) {
            Point northWest = Proj4.proj4("+proj=longlat +ellps=GRS80 +no_defs", exported)
                .forward(new Point(-7.3, 61.5), true);
            assertEquals(445464.406862, northWest.x, 1e-6, exported);
            assertEquals(409473.571740, northWest.y, 1e-6, exported);
        }
    }

    @Test
    void aPlainProjectionWithAWestAxisStaysPlain() {
        // cs2cs: +x_0 of a PROJ string is added to the easting, whatever the axes
        Proj plain = new Proj("+proj=lcc +lat_1=62 +lat_0=62 +lon_0=-9 +k_0=1 +x_0=-500000 "
            + "+y_0=500000 +ellps=GRS80 +axis=wnu +units=m +no_defs");

        assertFalse(LambertConformalConic.isWestOrientated(plain.getParams()));
        assertTrue(CRSSerializer.toProjString(plain).contains(" +x_0=-500000.0 "));
        assertFalse(CRSSerializer.toWkt2(plain).contains("West Orientated"));
        Point westNorth = Proj4.proj4("+proj=longlat +ellps=GRS80 +no_defs",
            CRSSerializer.toWkt2(plain)).forward(new Point(-6.8, 62), true);
        assertEquals(384745.942367, westNorth.x, 1e-6);
        assertEquals(501953.902122, westNorth.y, 1e-6);
    }
}
