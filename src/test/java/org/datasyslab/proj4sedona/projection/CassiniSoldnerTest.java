package org.datasyslab.proj4sedona.projection;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.datasyslab.proj4sedona.transform.Converter;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the Cassini-Soldner projection (cass).
 *
 * <p>Reference eastings/northings are from proj4js 2.20.9 (WGS84 &rarr; CRS). Both the
 * ellipsoidal and spherical branches are covered; the definitions keep the same datum
 * on both sides so the numbers exercise the projection math alone. Tolerance is 0.01 m
 * (xy) / 1e-7&deg; (ll).</p>
 *
 * <p>The points far from the central meridian, the hyperbolic variant and the inverse
 * that does not converge are the proj4js test points of c0fe44f, each confirmed with
 * PROJ 9.8.1.</p>
 */
class CassiniSoldnerTest {

    private static final double XY_EPSLN = 0.01;
    private static final double LL_EPSLN = 1e-7;

    // Tobago-grid location on the Clarke 1866 ellipsoid (metric), and an authalic sphere.
    private static final String ELLIPSOID =
        "+proj=cass +lat_0=11.25217861111111 +lon_0=-60.68600888888889 "
            + "+x_0=187500 +y_0=180000 +ellps=clrk66 +units=m +no_defs";
    private static final String SPHERE =
        "+proj=cass +lat_0=0 +lon_0=0 +x_0=0 +y_0=0 +a=6370997 +b=6370997 +units=m +no_defs";
    private static final String WGS84 = "+proj=longlat +datum=WGS84 +no_defs";
    // EPSG:28191, Palestine Grid
    private static final String PALESTINE_GRID =
        "+proj=cass +lat_0=31.7340969444444 +lon_0=35.2120805555556 +x_0=170251.555 "
            + "+y_0=126867.909 +a=6378300.789 +b=6356566.435 +units=m +no_defs";
    // EPSG:3139, Vanua Levu Grid, without its +hyperbolic flag
    private static final String VANUA_LEVU_GRID =
        "+proj=cass +lat_0=-16.25 +lon_0=179.333333333333 +x_0=251727.9155424 "
            + "+y_0=334519.953768 +a=6378306.3696 +b=6356571.996 +units=link +no_defs";
    private static final String VANUA_LEVU_HYPERBOLIC =
        VANUA_LEVU_GRID.replace("+proj=cass ", "+proj=cass +hyperbolic ");
    // EPSG:3139 as WKT2. EPSG gives the ellipsoid as 20926202 international feet. It is
    // written in metres here (6378306.3696, the same figure) because the WKT2 reader does
    // not apply the length unit of an ELLIPSOID yet.
    private static final String VANUA_LEVU_WKT2 =
        "PROJCRS[\"Vanua Levu 1915 / Vanua Levu Grid\",BASEGEOGCRS[\"Vanua Levu 1915\",DATUM[\"Van"
            + "ua Levu 1915\",ELLIPSOID[\"Clarke 1880 (international foot)\",6378306.3696,293.466307655635"
            + ",LENGTHUNIT[\"metre\",1]]],PRIMEM[\"Greenwich\",0,ANGLEUNIT[\"degree\",0.0174532925199"
            + "433]],ID[\"EPSG\",4748]],CONVERSION[\"Vanua Levu Grid\",METHOD[\"Hyperbolic Cassini-Soldn"
            + "er\",ID[\"EPSG\",9833]],PARAMETER[\"Latitude of natural origin\",-16.25,ANGLEUNIT[\"degree"
            + "\",0.0174532925199433],ID[\"EPSG\",8801]],PARAMETER[\"Longitude of natural origin\",179.3"
            + "33333333333,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8802]],PARAMETER[\"False"
            + " easting\",1251331.8,LENGTHUNIT[\"link\",0.201168],ID[\"EPSG\",8806]],PARAMETER[\"False no"
            + "rthing\",1662888.5,LENGTHUNIT[\"link\",0.201168],ID[\"EPSG\",8807]]],CS[Cartesian,2],AXIS"
            + "[\"northing (X)\",north,ORDER[1],LENGTHUNIT[\"link\",0.201168]],AXIS[\"easting (Y)\",east,"
            + "ORDER[2],LENGTHUNIT[\"link\",0.201168]],USAGE[SCOPE[\"Cadastre, engineering survey, top"
            + "ographic mapping (large scale).\"],AREA[\"Fiji - Vanua Levu and Taveuni.\"],BBOX[-17.07"
            + ",178.42,-16.1,-179.77]],ID[\"EPSG\",3139]]";

    @BeforeEach
    void setUp() {
        ProjectionRegistry.reset();
        ProjectionRegistry.start();
    }

    @Test
    void testRegistry() {
        assertNotNull(ProjectionRegistry.get("cass"));
        assertNotNull(ProjectionRegistry.get("Cassini"));
        assertNotNull(ProjectionRegistry.get("Cassini_Soldner"));
    }

    @Test
    void testEllipsoidKnownValues() {
        assertForward(ELLIPSOID, new double[][] {
            {-60.7, 11.25, 185972.229819, 179759.060307},
            {-60.5, 11.4, 207800.805377, 196357.114598},
            {-60.9, 11.1, 164121.067912, 163176.020714},
        });
    }

    @Test
    void testSphereKnownValues() {
        assertForward(SPHERE, new double[][] {
            {10, 5, 1107674.200397, 564506.689554},
            {-3, 52, -205316.910011, 5786371.601283},
            {1, -20, 104488.382218, -2224209.386881},
        });
    }

    @Test
    void testEllipsoidRoundTrip() {
        assertRoundTrip(ELLIPSOID, new double[][] {{-60.7, 11.25}, {-60.5, 11.4}, {-60.9, 11.1}});
    }

    @Test
    void testSphereRoundTrip() {
        assertRoundTrip(SPHERE, new double[][] {{10, 5}, {-3, 52}, {1, -20}});
    }

    @Test
    void testFarFromTheCentralMeridianMatchesProj() {
        // 3.7 degrees east of the central meridian, where the old series was 0.15 m off
        assertPoint(PALESTINE_GRID, 38.9, 29.6, 527457.211011, -104030.118271, 1e-6, 1e-9);
    }

    @Test
    void testHyperbolicMatchesProj() {
        assertPoint(VANUA_LEVU_HYPERBOLIC, 178.6, -16.95, 863036.735058, 1277121.960902,
            1e-6, 1e-9);
    }

    @Test
    void testHyperbolicAtTheSouthPole() {
        // Outside the grid's area; PROJ gives a northing of -27951239.624013 links
        assertPoint(VANUA_LEVU_HYPERBOLIC, 179.333333333333, -90, 1251331.8, -27951239.624015,
            1e-4, 1e-6);
    }

    @Test
    void testHyperbolicFlagWithAnEmptyValue() {
        // PROJ enables the variant on presence, even with an empty value
        assertPoint(VANUA_LEVU_GRID + " +hyperbolic=", 178.6, -16.95,
            863036.735058, 1277121.960902, 1e-6, 1e-9);
    }

    @Test
    void testPlainCassiniIsNotHyperbolic() {
        Point plain = Proj4.proj4(WGS84, VANUA_LEVU_GRID).forward(new Point(178.6, -16.95));
        assertEquals(863036.735058, plain.x, 1e-3);
        // The hyperbolic term takes 9.57 links off this northing
        assertEquals(1277121.960902 - 9.57, plain.y, 0.01);
    }

    @Test
    void testHyperbolicWkt2WithItsDatumShift() {
        // EPSG:3139 from WGS 84, through the Vanua Levu 1915 shift (51, 391, -36)
        assertPoint(VANUA_LEVU_WKT2, 179.3, -16.5, 1235587.291175, 1524665.150084, 1e-2, 1e-6);
    }

    @Test
    void testHyperbolicNamesAreRegistered() {
        assertTrue(ProjectionRegistry.get("Hyperbolic_Cassini_Soldner") instanceof CassiniSoldner);
        assertTrue(ProjectionRegistry.get("Hyperbolic Cassini-Soldner") instanceof CassiniSoldner);
    }

    @Test
    void testInverseIsNullWhenItDoesNotConverge() {
        Proj cassini = new Proj("+proj=cass +ellps=WGS84 +lat_0=0 +lon_0=0 +x_0=0 +y_0=0 +units=m");
        assertNull(cassini.inverse(new Point(20000000, 20000000)));
        assertNull(Proj4.proj4(WGS84, cassini.getParams().srsCode)
            .inverse(new Point(20000000, 20000000)));
    }

    @Test
    void testObliqueTransformationPassesOnAFailedCassiniInverse() {
        for (String pole : new String[] {"+o_lat_p=45", "+o_lat_p=0"}) {
            Proj oblique = new Proj("+proj=ob_tran +o_proj=cass " + pole
                + " +o_lon_p=0 +lat_0=0 +x_0=0 +y_0=0 +ellps=WGS84");
            assertNull(oblique.inverse(new Point(20000000, 20000000)), pole);
        }
    }

    @Test
    void testHyperbolicSurvivesProjStringWkt2AndProjJson() {
        Proj original = new Proj(VANUA_LEVU_HYPERBOLIC);
        String projString = CRSSerializer.toProjString(original);
        String wkt2 = CRSSerializer.toWkt2(original);
        String projJson = CRSSerializer.toProjJson(original);
        assertTrue(projString.contains("+proj=cass"), projString);
        assertTrue(projString.contains("+hyperbolic"), projString);
        assertTrue(wkt2.contains("METHOD[\"Hyperbolic Cassini-Soldner\"]"), wkt2);
        assertTrue(projJson.contains("\"name\": \"Hyperbolic Cassini-Soldner\""), projJson);

        for (String serialized : new String[] {projString, wkt2, projJson}) {
            assertPoint(serialized, 178.6, -16.95, 863036.735058, 1277121.960902, 1e-6, 1e-9);
            assertTrue(CRSSerializer.toProjString(new Proj(serialized)).contains("+hyperbolic"),
                serialized);
        }
    }

    @Test
    void testHyperbolicFromWkt2ExportsAsHyperbolic() {
        Proj fromWkt2 = new Proj(VANUA_LEVU_WKT2);
        assertTrue(CRSSerializer.toProjString(fromWkt2).contains("+hyperbolic"));
        assertTrue(CRSSerializer.toWkt2(fromWkt2)
            .contains("METHOD[\"Hyperbolic Cassini-Soldner\"]"));
    }

    @Test
    void testWkt1RejectsHyperbolic() {
        // WKT1 has no hyperbolic Cassini-Soldner method; PROJ refuses this export too
        Proj original = new Proj(VANUA_LEVU_HYPERBOLIC);
        assertThrows(UnsupportedOperationException.class, () -> CRSSerializer.toWkt1(original));
    }

    @Test
    void testPlainCassiniExportsStayPlain() {
        Proj original = new Proj(VANUA_LEVU_GRID);
        assertFalse(CRSSerializer.toProjString(original).contains("hyperbolic"));
        assertTrue(CRSSerializer.toWkt2(original).contains("METHOD[\"Cassini-Soldner\"]"));
    }

    @Test
    void testSerializationRoundTrip() {
        // cass uses only standard parameters; verify it round-trips through every format.
        Proj original = new Proj(ELLIPSOID);
        double[][] coords = {{-60.7, 11.25}, {-60.5, 11.4}};
        for (String serialized : new String[] {
                CRSSerializer.toProjString(original),
                CRSSerializer.toWkt1(original),
                CRSSerializer.toWkt2(original),
                CRSSerializer.toProjJson(original)}) {
            Proj reimported = new Proj(serialized);
            for (double[] c : coords) {
                Point want = original.forward(new Point(c[0] * Math.PI / 180, c[1] * Math.PI / 180));
                Point got = reimported.forward(new Point(c[0] * Math.PI / 180, c[1] * Math.PI / 180));
                assertEquals(want.x, got.x, XY_EPSLN, "easting after re-import of " + serialized);
                assertEquals(want.y, got.y, XY_EPSLN, "northing after re-import of " + serialized);
            }
        }
    }

    private static void assertPoint(String def, double lon, double lat, double x, double y,
                                    double xyTolerance, double llTolerance) {
        Converter conv = Proj4.proj4(WGS84, def);
        Point xy = conv.forward(new Point(lon, lat));
        assertEquals(x, xy.x, xyTolerance, "easting of " + def);
        assertEquals(y, xy.y, xyTolerance, "northing of " + def);
        Point ll = conv.inverse(new Point(x, y));
        assertEquals(lon, ll.x, llTolerance, "longitude of " + def);
        assertEquals(lat, ll.y, llTolerance, "latitude of " + def);
    }

    private void assertForward(String def, double[][] cases) {
        Converter conv = Proj4.proj4("+proj=longlat +datum=WGS84 +no_defs", def);
        for (double[] c : cases) {
            Point xy = conv.forward(new Point(c[0], c[1]));
            assertEquals(c[2], xy.x, XY_EPSLN, "easting for " + c[0] + "," + c[1]);
            assertEquals(c[3], xy.y, XY_EPSLN, "northing for " + c[0] + "," + c[1]);
        }
    }

    private void assertRoundTrip(String def, double[][] coords) {
        Converter conv = Proj4.proj4("+proj=longlat +datum=WGS84 +no_defs", def);
        for (double[] c : coords) {
            Point xy = conv.forward(new Point(c[0], c[1]));
            Point ll = conv.inverse(new Point(xy.x, xy.y));
            assertEquals(c[0], ll.x, LL_EPSLN, "lng for " + c[0]);
            assertEquals(c[1], ll.y, LL_EPSLN, "lat for " + c[1]);
        }
    }
}
