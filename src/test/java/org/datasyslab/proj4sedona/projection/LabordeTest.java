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
 * The Laborde projection: {@code +proj=labrd}, EPSG method 9813 (Laborde Oblique
 * Mercator), used by EPSG:8441 (Tananarive / Laborde Grid) and EPSG:29701 (the same grid
 * from the Paris meridian).
 *
 * <p>The points marked proj4js are the test points of proj4js 35ddac2 and 1fd16ee. Every
 * expected value was computed with PROJ 9.8.1 ({@code proj}, {@code proj -I} and
 * {@code cs2cs}). The inverse of the projection is a truncated series in PROJ and here,
 * so it returns the forward's input to about 1e-7 degrees and not exactly; where a test
 * names PROJ's inverse, the expected value is what {@code proj -I} returns.</p>
 */
class LabordeTest {

    private static final String WGS84 = "+proj=longlat +datum=WGS84 +no_defs";

    /** The projection of EPSG:8441, as {@code projinfo EPSG:8441 -o PROJ} writes it. */
    private static final String LABORDE_GRID =
        "+proj=labrd +lat_0=-18.9 +lon_0=46.4372291666667 +azi=18.9 +k=0.9995 +x_0=400000 "
            + "+y_0=800000 +ellps=intl +units=m +no_defs";

    /** The projection of EPSG:29701, as {@code projinfo EPSG:29701 -o PROJ} writes it. */
    private static final String LABORDE_GRID_PARIS =
        "+proj=labrd +lat_0=-18.9 +lon_0=44.1 +azi=18.9 +k=0.9995 +x_0=400000 +y_0=800000 "
            + "+ellps=intl +pm=paris +units=m +no_defs";

    /** proj4js's Esri WKT: ArcGIS's WGS_1984_Laborde_Grid. */
    private static final String ESRI_WGS84_LABORDE_GRID =
        "PROJCS[\"WGS_1984_Laborde_Grid\",GEOGCS[\"GCS_WGS_1984\",DATUM[\"D_WGS_1984\","
            + "SPHEROID[\"WGS_1984\",6378137.0,298.257223563]],PRIMEM[\"Greenwich\",0.0],"
            + "UNIT[\"Degree\",0.0174532925199433]],PROJECTION[\"Laborde_Oblique_Mercator\"],"
            + "PARAMETER[\"False_Easting\",400000.0],PARAMETER[\"False_Northing\",800000.0],"
            + "PARAMETER[\"Scale_Factor\",0.9995],PARAMETER[\"Azimuth\",18.9],"
            + "PARAMETER[\"Longitude_Of_Center\",46.4372291666667],"
            + "PARAMETER[\"Latitude_Of_Center\",-18.9],UNIT[\"Meter\",1.0]]";

    @BeforeEach
    void setUp() {
        ProjectionRegistry.reset();
        ProjectionRegistry.start();
    }

    @Test
    void projectsTheProj4jsPoints() {
        assertPoint(LABORDE_GRID, 49.3, -12.3, 711811.892707, 1527801.825885, 1e-2, 1e-6);
        assertPoint(LABORDE_GRID_PARIS, 47.5, -18.9, 511921.054153, 799665.520468, 1e-2, 1e-6);
        assertPoint(ESRI_WGS84_LABORDE_GRID, 45.5, -25, 305009.297736, 124592.893246,
            1e-2, 1e-6);
    }

    @Test
    void agreesWithProjAcrossMadagascar() {
        assertPoint(LABORDE_GRID, 49.3, -12.3, 711811.892707, 1527801.825885, 1e-6, 1e-6);
        assertPoint(LABORDE_GRID, 47.5, -18.9, 511921.054153, 799665.520468, 1e-6, 1e-6);
        assertPoint(LABORDE_GRID, 45.5, -25, 305005.339702, 124581.518921, 1e-6, 1e-6);
        assertPoint(LABORDE_GRID, 43.3, -22, 76123.861099, 453773.649939, 1e-6, 1e-6);
        assertPoint(LABORDE_GRID, 50.4, -15.6, 824933.701056, 1160905.973206, 1e-6, 1e-6);
        // The projection centre maps to the false origin
        assertPoint(LABORDE_GRID, 46.4372291666667, -18.9, 400000, 800000, 1e-6, 1e-9);
    }

    @Test
    void theInverseIsProjsTruncatedSeries() {
        // proj -I on each easting and northing of the test above
        Converter grid = Proj4.proj4(WGS84, LABORDE_GRID);
        double[][] cases = {
            {711811.892707, 1527801.825885, 49.3000000134, -12.2999999327},
            {511921.054153, 799665.520468, 47.5000000000, -18.9000000005},
            {305005.339702, 124581.518921, 45.5000000194, -25.0000000057},
            {76123.861099, 453773.649939, 43.2999999977, -22.0000000751},
            {824933.701056, 1160905.973206, 50.4000000031, -15.6000000778},
        };

        for (double[] c : cases) {
            Point ll = grid.inverse(new Point(c[0], c[1]));
            assertEquals(c[2], ll.x, 1e-9, "longitude of " + c[0] + ", " + c[1]);
            assertEquals(c[3], ll.y, 1e-9, "latitude of " + c[0] + ", " + c[1]);
        }
    }

    @Test
    void countsLongitudesFromTheParisMeridian() {
        // cs2cs "+proj=longlat +ellps=intl" to EPSG:29701's PROJ string: the longitude
        // of the centre is 44.1 degrees east of Paris, 46.43722917 east of Greenwich
        assertPoint(LABORDE_GRID_PARIS, 47.5, -18.9, 511921.054153, 799665.520468, 1e-4, 1e-6);
        assertPoint(LABORDE_GRID_PARIS, 49.3, -12.3, 711811.892707, 1527801.825885, 1e-4, 1e-6);
    }

    @Test
    void projectsAroundANorthernCentreWithAWesterlyAzimuth() {
        String northern = "+proj=labrd +lat_0=35 +lon_0=-100 +azi=-25 +k=1.0002 +x_0=-50000 "
            + "+y_0=120000 +ellps=GRS80 +units=m +no_defs";

        assertPoint(northern, -98.5, 36.2, 84946.168760, 254215.891648, 1e-6, 1e-6);
        assertPoint(northern, -101.7, 33.1, -208755.053012, -89531.962099, 1e-6, 1e-6);
        assertPoint(northern, -97, 38.5, 211885.091611, 512899.438045, 1e-6, 1e-6);
        assertPoint(northern, -100, 35, -50000, 120000, 1e-6, 1e-9);
    }

    @Test
    void theAzimuthDefaultsToZero() {
        String withoutAzimuth =
            "+proj=labrd +lat_0=-45 +lon_0=170 +k=1 +ellps=WGS84 +units=m +no_defs";

        assertPoint(withoutAzimuth, 171.5, -44, 120309.792423, 110027.895034, 1e-6, 1e-6);
        assertPoint(withoutAzimuth, 168, -46.5, -153523.594814, -168663.676611, 1e-6, 1e-6);
        assertPoint(withoutAzimuth.replace("+k=1", "+azi=0 +k=1"),
            171.5, -44, 120309.792423, 110027.895034, 1e-6, 1e-6);
    }

    @Test
    void anAlphaInAProjStringIsNotTheAzimuth() {
        // PROJ's labrd reads +azi and nothing else: cs2cs gives the first point for
        // +alpha=30 as for no azimuth, and projinfo writes that string back with +azi=0.
        // proj4js takes +alpha for the azimuth.
        String withoutAzimuth = LABORDE_GRID.replace("+azi=18.9 ", "");

        assertPoint(withoutAzimuth, 49.3, -12.3, 711390.186370, 1528314.257443, 1e-6, 1e-6);
        assertPoint(withoutAzimuth + " +alpha=30", 49.3, -12.3,
            711390.186370, 1528314.257443, 1e-6, 1e-6);
        assertPoint(LABORDE_GRID + " +alpha=30", 49.3, -12.3,
            711811.892707, 1527801.825885, 1e-6, 1e-6);
        assertTrue(CRSSerializer.toProjString(new Proj(withoutAzimuth + " +alpha=30"))
            .contains(" +azi=0 "));
    }

    @Test
    void projectsWithAnAzimuthOfNinetyDegrees() {
        String eastward = "+proj=labrd +lat_0=40 +lon_0=20 +azi=90 +k=0.9999 +x_0=5000 "
            + "+y_0=5000 +ellps=bessel +units=m +no_defs";

        assertPoint(eastward, 21, 41, 89127.685237, 116498.694670, 1e-6, 1e-6);
        assertPoint(eastward, 19, 39.2, -81369.542248, -83321.436613, 1e-6, 1e-6);
    }

    @Test
    void writesItsCoordinatesInTheUnitOfTheCrs() {
        String feet = LABORDE_GRID.replace("+units=m", "+units=us-ft");

        assertPoint(feet, 49.3, -12.3, 2335336.184657, 5012463.157090, 1e-5, 1e-6);
        assertPoint(feet, 45.5, -25, 1000671.685338, 408731.199994, 1e-5, 1e-6);
    }

    @Test
    void projectsOnASphere() {
        String sphere = LABORDE_GRID.replace("+ellps=intl", "+R=6370997");

        assertPoint(sphere, 49.3, -12.3, 711409.465837, 1531349.121162, 1e-6, 1e-6);
        assertPoint(sphere, 45.5, -25, 305167.542022, 121760.384035, 1e-6, 1e-6);
    }

    @Test
    void theScaleFactorDefaultsToOne() {
        String unscaled = "+proj=labrd +lat_0=-18.9 +lon_0=46.4372291666667 +azi=18.9 "
            + "+ellps=intl +units=m +no_defs";

        assertPoint(unscaled, 47, -18, 59604.021727, 99526.085645, 1e-6, 1e-6);
        // A zero scale factor counts as none, as for every projection of proj4js
        assertPoint(unscaled + " +k=0", 47, -18, 59604.021727, 99526.085645, 1e-6, 1e-6);
    }

    @Test
    void aCentreOnTheEquatorIsRejected() {
        // PROJ: "Invalid value for lat_0: lat_0 should be different from 0"
        IllegalArgumentException rejected = assertThrows(IllegalArgumentException.class,
            () -> new Proj("+proj=labrd +lat_0=0 +lon_0=10 +azi=10 +ellps=WGS84"));
        assertTrue(rejected.getMessage().contains("lat_0"), rejected.getMessage());
        assertThrows(IllegalArgumentException.class,
            () -> new Proj("+proj=labrd +lon_0=10 +azi=10 +ellps=WGS84"));
    }

    @Test
    void theNamesAreRegistered() {
        assertTrue(ProjectionRegistry.get("labrd") instanceof Laborde);
        assertTrue(ProjectionRegistry.get("Laborde_Oblique_Mercator") instanceof Laborde);
        assertTrue(ProjectionRegistry.get("Laborde Oblique Mercator") instanceof Laborde);
        assertEquals("labrd", ProjectionRegistry.resolveProjCode("Laborde Oblique Mercator"));
        assertTrue(ProjectionRegistry.isValidProjCode("labrd"));
    }

    @Test
    void readsEveryFormProjWritesForTheLabordeGrids() {
        // cs2cs EPSG:4297 EPSG:8441 and EPSG:4297 EPSG:29701 give the same northing and
        // easting. The WKT2 and PROJJSON forms declare the northing first; PROJ's WKT1
        // and PROJ string forms declare no axes.
        for (String code : new String[] {"EPSG:8441", "EPSG:29701"}) {
            assertEquals(7, ProjCrsExports.formats(code).size(), code);
            for (String format : ProjCrsExports.formats(code)) {
                assertGridPoint(code, format, 49.3, -12.3, 711811.892707, 1527801.825885);
                assertGridPoint(code, format, 45.5, -25, 305005.339702, 124581.518921);
                assertGridPoint(code, format, 43.3, -22, 76123.861099, 453773.649939);
            }
        }
    }

    private static void assertGridPoint(String code, String format, double lon, double lat,
                                        double easting, double northing) {
        boolean northingFirst = format.startsWith("WKT2") || ProjCrsExports.PROJJSON.equals(format);
        // EPSG:29701 gives the Paris meridian as 2.5969213 grads. PROJ computes with the
        // 2d20'14.025" of its +pm=paris instead, which is 3e-9 degrees or 0.4 mm away.
        double tolerance = "EPSG:29701".equals(code) ? 1e-3 : 1e-6;
        ProjCrsExports.assertPoint(code, format, lon, lat,
            northingFirst ? northing : easting, northingFirst ? easting : northing,
            tolerance, 1e-6);
    }

    @Test
    void theSimplifiedWkt2ReadsTheSameDefinitionAsTheFullOne() {
        for (String code : new String[] {"EPSG:8441", "EPSG:29701"}) {
            ProjectionDef full = WktParser.parse(ProjCrsExports.get(code, ProjCrsExports.WKT2));
            ProjectionDef simplified = WktParser.parse(
                ProjCrsExports.get(code, ProjCrsExports.WKT2_SIMPLIFIED));

            assertEquals("Laborde Oblique Mercator", simplified.getProjName(), code);
            assertEquals(Math.toRadians(-18.9), simplified.getLat0(), 1e-12, code);
            assertEquals(Math.toRadians(18.9), simplified.getAlpha(), 1e-12, code);
            assertEquals(0.9995, simplified.getK0(), 0.0, code);
            assertEquals(400000.0, simplified.getX0(), 0.0, code);
            assertEquals(800000.0, simplified.getY0(), 0.0, code);
            assertEquals(full.getLat0(), simplified.getLat0(), 0.0, code);
            assertEquals(full.getLongc(), simplified.getLongc(), 0.0, code);
            assertEquals(full.getLong0(), simplified.getLong0(), 0.0, code);
            assertEquals(full.getAlpha(), simplified.getAlpha(), 0.0, code);
            assertEquals(full.getFromGreenwich(), simplified.getFromGreenwich(), code);
            assertEquals(full.getAxis(), simplified.getAxis(), code);
        }
        assertEquals(Math.toRadians(46.4372291666667), WktParser.parse(
            ProjCrsExports.get("EPSG:8441", ProjCrsExports.WKT2_SIMPLIFIED)).getLong0(), 1e-12);
        assertEquals(Math.toRadians(44.1), WktParser.parse(
            ProjCrsExports.get("EPSG:29701", ProjCrsExports.WKT2_SIMPLIFIED)).getLong0(), 1e-12);
    }

    @Test
    void exportsEveryFormatAndRoundTrips() {
        Proj original = new Proj(LABORDE_GRID);
        String projString = CRSSerializer.toProjString(original);
        String wkt1 = CRSSerializer.toWkt1(original);
        String wkt2 = CRSSerializer.toWkt2(original);
        String projJson = CRSSerializer.toProjJson(original, false);

        assertTrue(projString.startsWith("+proj=labrd "), projString);
        assertTrue(projString.contains(" +azi=18.9 "), projString);
        assertTrue(projString.contains(" +k_0=0.9995 "), projString);
        assertFalse(projString.contains("+alpha"), projString);
        // The WKT1 vocabulary of GDAL, which PROJ writes for EPSG:8441
        assertTrue(wkt1.contains("PROJECTION[\"Laborde_Oblique_Mercator\"],"
            + "PARAMETER[\"latitude_of_center\",-18.9],"
            + "PARAMETER[\"longitude_of_center\",46.4372291666667],"
            + "PARAMETER[\"azimuth\",18.9],PARAMETER[\"scale_factor\",0.9995],"
            + "PARAMETER[\"false_easting\",400000.0],PARAMETER[\"false_northing\",800000.0]"),
            wkt1);
        // The parameters of EPSG method 9813
        assertTrue(wkt2.contains("METHOD[\"Laborde Oblique Mercator\"],"
            + "PARAMETER[\"Latitude of projection centre\",-18.9,"), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"Longitude of projection centre\",46.4372291666667,"),
            wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"Azimuth at projection centre\",18.9,"), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"Scale factor at projection centre\",0.9995,"), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"False easting\",400000.0,"), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"False northing\",800000.0,"), wkt2);
        assertTrue(projJson.contains("\"method\":{\"name\":\"Laborde Oblique Mercator\"}"),
            projJson);
        assertTrue(projJson.contains("{\"name\":\"Azimuth at projection centre\",\"value\":18.9"),
            projJson);
        assertTrue(projJson.contains(
            "{\"name\":\"Scale factor at projection centre\",\"value\":0.9995"), projJson);

        for (String exported : new String[] {projString, wkt1, wkt2, projJson}) {
            Proj reparsed = new Proj(exported);
            assertTrue(reparsed.getProjection() instanceof Laborde, exported);
            assertEquals(Math.toRadians(18.9), Laborde.resolveAzimuth(reparsed.getParams()),
                1e-15, exported);
            assertEquals(0.9995, reparsed.getParams().k0, 0.0, exported);
            assertPoint(exported, 49.3, -12.3, 711811.892707, 1527801.825885, 1e-6, 1e-6);
            assertPoint(exported, 45.5, -25, 305005.339702, 124581.518921, 1e-6, 1e-6);
            assertTrue(CRSSerializer.toProjString(reparsed).startsWith("+proj=labrd "), exported);
        }
    }

    @Test
    void aDefinitionReadFromWktExportsItsAzimuthAsAzi() {
        // WKT and PROJJSON give the azimuth as the azimuth at the projection centre, a
        // PROJ string as +azi
        Proj fromWkt = new Proj(ESRI_WGS84_LABORDE_GRID);
        String projString = CRSSerializer.toProjString(fromWkt);

        assertTrue(projString.startsWith("+proj=labrd "), projString);
        assertTrue(projString.contains(" +lat_0=-18.9 "), projString);
        assertTrue(projString.contains(" +lon_0=46.4372291666667 "), projString);
        assertTrue(projString.contains(" +azi=18.9 "), projString);
        assertFalse(projString.contains("+alpha"), projString);
        assertFalse(projString.contains("+lonc"), projString);
        assertPoint(projString, 45.5, -25, 305009.297736, 124592.893246, 1e-6, 1e-6);
    }

    @Test
    void theAzimuthOfAnInnerProjectionSurvivesTheExport() {
        // ob_tran hands +azi to its inner projection. proj and cs2cs give this point,
        // and (711893.789400, -3461805.178602) without the azimuth.
        String oblique = LABORDE_GRID.replace("+proj=labrd",
            "+proj=ob_tran +o_proj=labrd +o_lat_p=45 +o_lon_p=0");
        Converter before = Proj4.proj4(WGS84, oblique);
        Point expected = before.forward(new Point(49.3, -12.3));
        assertEquals(623006.772732, expected.x, 1e-6);
        assertEquals(-3516183.345985, expected.y, 1e-6);

        String exported = CRSSerializer.toProjString(new Proj(oblique));

        assertTrue(exported.contains(" +o_proj=labrd "), exported);
        assertTrue(exported.contains(" +azi=18.9 "), exported);
        Point actual = Proj4.proj4(WGS84, exported).forward(new Point(49.3, -12.3));
        assertEquals(623006.772732, actual.x, 1e-6, exported);
        assertEquals(-3516183.345985, actual.y, 1e-6, exported);
        // and without an azimuth the export states the default
        String plain = CRSSerializer.toProjString(new Proj(oblique.replace(" +azi=18.9", "")));
        assertTrue(plain.contains(" +azi=0 "), plain);
        Point unrotated = Proj4.proj4(WGS84, plain).forward(new Point(49.3, -12.3));
        assertEquals(711893.789400, unrotated.x, 1e-6, plain);
        assertEquals(-3461805.178602, unrotated.y, 1e-6, plain);
    }

    @Test
    void theParisMeridianSurvivesEveryExport() {
        Proj paris = new Proj(LABORDE_GRID_PARIS);

        for (String exported : new String[] {
                CRSSerializer.toProjString(paris), CRSSerializer.toWkt1(paris),
                CRSSerializer.toWkt2(paris), CRSSerializer.toProjJson(paris, false)}) {
            assertPoint(exported, 47.5, -18.9, 511921.054153, 799665.520468, 1e-4, 1e-6);
        }
    }

    @Test
    void anAzimuthOfZeroIsWrittenToo() {
        Proj withoutAzimuth =
            new Proj("+proj=labrd +lat_0=-45 +lon_0=170 +ellps=WGS84 +units=m +no_defs");

        assertTrue(CRSSerializer.toProjString(withoutAzimuth).contains(" +azi=0 "));
        assertTrue(CRSSerializer.toWkt1(withoutAzimuth).contains("PARAMETER[\"azimuth\",0]"));
        assertTrue(CRSSerializer.toWkt1(withoutAzimuth)
            .contains("PARAMETER[\"scale_factor\",1.0]"));
        assertTrue(CRSSerializer.toWkt2(withoutAzimuth)
            .contains("PARAMETER[\"Azimuth at projection centre\",0,"));
    }

    private static void assertPoint(String def, double lon, double lat, double x, double y,
                                    double xyTolerance, double llTolerance) {
        Converter converter = Proj4.proj4(WGS84, def);
        Point xy = converter.forward(new Point(lon, lat));
        assertEquals(x, xy.x, xyTolerance, "easting of " + def);
        assertEquals(y, xy.y, xyTolerance, "northing of " + def);
        Point ll = converter.inverse(new Point(x, y));
        assertEquals(lon, ll.x, llTolerance, "longitude of " + def);
        assertEquals(lat, ll.y, llTolerance, "latitude of " + def);
    }
}
