package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.datasyslab.proj4sedona.transform.Converter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the ellipsoidal Orthographic projection and its {@code +alpha} and {@code +k_0}
 * parameters (EPSG methods 9840 Orthographic and 1130 Local Orthographic).
 *
 * <p>Expected values are the proj4js test points of 4fc965e and 1db928c, plus a south
 * polar, an equatorial and a rotated spherical case, all from PROJ 9.8.1. The spherical
 * form without rotation is covered by {@link SimpleProjectionsTest}.</p>
 */
class OrthographicTest {

    private static final double XY_TOLERANCE = 1e-6;
    private static final double LL_TOLERANCE = 1e-9;
    private static final String WGS84 = "+proj=longlat +datum=WGS84 +no_defs";

    private static final String OBLIQUE = "+proj=ortho +lat_0=45 +lon_0=10 +ellps=WGS84";
    private static final String LOCAL =
        "+proj=ortho +lat_0=10 +lon_0=20 +alpha=15 +k_0=1.0005 +x_0=500000 +y_0=200000 "
            + "+ellps=WGS84 +units=m +no_defs";

    // EPSG method 9840 on WGS 84
    private static final String ORTHOGRAPHIC_WKT2 =
        "PROJCRS[\"unknown\",BASEGEOGCRS[\"unknown\",DATUM[\"Unknown based on WGS 84 ellipsoid\",EL"
            + "LIPSOID[\"WGS 84\",6378137,298.257223563,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",7030]]],PRIME"
            + "M[\"Greenwich\",0,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8901]]],CONVERSION["
            + "\"unknown\",METHOD[\"Orthographic\",ID[\"EPSG\",9840]],PARAMETER[\"Latitude of natural orig"
            + "in\",45,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8801]],PARAMETER[\"Longitude "
            + "of natural origin\",10,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8802]],PARAME"
            + "TER[\"False easting\",0,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8806]],PARAMETER[\"False northi"
            + "ng\",0,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8807]]],CS[Cartesian,2],AXIS[\"(E)\",east,ORDER["
            + "1],LENGTHUNIT[\"metre\",1,ID[\"EPSG\",9001]]],AXIS[\"(N)\",north,ORDER[2],LENGTHUNIT[\"metr"
            + "e\",1,ID[\"EPSG\",9001]]]]";

    // EPSG:10622, EPSG method 1130
    private static final String SFO_LOCAL_ORTHOGRAPHIC_WKT2 =
        "PROJCRS[\"NAD83(2011) / San Francisco SFO-B18 (ftUS)\",BASEGEOGCRS[\"NAD83(2011)\",DATUM"
            + "[\"NAD83 (National Spatial Reference System 2011)\",ELLIPSOID[\"GRS 1980\",6378137,298.2"
            + "57222101,LENGTHUNIT[\"metre\",1]],ANCHOREPOCH[2010]],PRIMEM[\"Greenwich\",0,ANGLEUNIT[\"d"
            + "egree\",0.0174532925199433]],ID[\"EPSG\",6318]],CONVERSION[\"San Francisco International"
            + " Airport B18 grid (ftUS)\",METHOD[\"Local Orthographic\",ID[\"EPSG\",1130]],PARAMETER[\"La"
            + "titude of projection centre\",37.6289686531,ANGLEUNIT[\"degree\",0.0174532925199433],ID"
            + "[\"EPSG\",8811]],PARAMETER[\"Longitude of projection centre\",-122.3939412704,ANGLEUNIT["
            + "\"degree\",0.0174532925199433],ID[\"EPSG\",8812]],PARAMETER[\"Azimuth at projection centr"
            + "e\",27.7928209333,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8813]],PARAMETER[\""
            + "Scale factor at projection centre\",0.9999968,SCALEUNIT[\"unity\",1],ID[\"EPSG\",8815]],P"
            + "ARAMETER[\"Easting at projection centre\",0,LENGTHUNIT[\"US survey foot\",0.304800609601"
            + "219],ID[\"EPSG\",8816]],PARAMETER[\"Northing at projection centre\",0,LENGTHUNIT[\"US sur"
            + "vey foot\",0.304800609601219],ID[\"EPSG\",8817]]],CS[Cartesian,2],AXIS[\"easting (X)\",ea"
            + "st,ORDER[1],LENGTHUNIT[\"US survey foot\",0.304800609601219]],AXIS[\"northing (Y)\",nort"
            + "h,ORDER[2],LENGTHUNIT[\"US survey foot\",0.304800609601219]],USAGE[SCOPE[\"Engineering "
            + "survey.\"],AREA[\"USA - California - San Francisco international airport.\"],BBOX[37.58"
            + ",-122.43,37.66,-122.33]],ID[\"EPSG\",10622]]";

    @BeforeEach
    void setUp() {
        ProjectionRegistry.reset();
        ProjectionRegistry.start();
    }

    private static void assertPoint(String def, double lon, double lat, double x, double y) {
        assertPoint(def, lon, lat, x, y, XY_TOLERANCE, LL_TOLERANCE);
    }

    private static void assertPoint(String def, double lon, double lat, double x, double y,
                                    double xyTolerance, double llTolerance) {
        Converter conv = Proj4.proj4(WGS84, def);
        Point xy = conv.forward(new Point(lon, lat));
        assertEquals(x, xy.x, xyTolerance, "x of " + def);
        assertEquals(y, xy.y, xyTolerance, "y of " + def);
        Point ll = conv.inverse(new Point(x, y));
        assertEquals(lon, ll.x, llTolerance, "longitude of " + def);
        assertEquals(lat, ll.y, llTolerance, "latitude of " + def);
    }

    @Test
    void testEquatorialOnTheDefaultEllipsoid() {
        // +proj=ortho alone is on WGS 84, so it is ellipsoidal
        assertPoint("+proj=ortho", 20, 10, 2148527.0455346, 1100248.54773536);
    }

    @Test
    void testObliqueOnAnEllipsoid() {
        assertPoint(OBLIQUE, 20, 50, 713323.113541, 599326.102436);
    }

    @Test
    void testObliqueFromWkt2() {
        assertPoint(ORTHOGRAPHIC_WKT2, 20, 50, 713323.113541, 599326.102436, 1e-2, 1e-6);
    }

    @Test
    void testNorthPolarWithAzimuth() {
        assertPoint("+proj=ortho +lat_0=90 +lon_0=10 +alpha=30 +ellps=WGS84",
            40, 80, 962297.005914, -555582.435405);
    }

    @Test
    void testSouthPolar() {
        assertPoint("+proj=ortho +lat_0=-90 +lon_0=10 +ellps=WGS84",
            40, -80, 555582.435405, 962297.005914);
    }

    @Test
    void testEquatorialWithScaleAndFalseOrigin() {
        assertPoint("+proj=ortho +lat_0=0 +lon_0=10 +k_0=0.9996 +x_0=1000 +y_0=2000 +ellps=WGS84",
            25, -35, 1354192.586627, -3634411.762614);
    }

    @Test
    void testSphereWithAzimuthAndScale() {
        Converter conv = Proj4.proj4("+proj=longlat +R=6378137 +no_defs",
            "+proj=ortho +lat_0=10 +lon_0=20 +alpha=15 +k_0=1.0005 +x_0=500000 +y_0=200000 "
                + "+R=6378137");
        Point xy = conv.forward(new Point(25, 30));
        assertEquals(399416.021333, xy.x, XY_TOLERANCE);
        assertEquals(2436362.976780, xy.y, XY_TOLERANCE);
        Point ll = conv.inverse(xy);
        assertEquals(25, ll.x, LL_TOLERANCE);
        assertEquals(30, ll.y, LL_TOLERANCE);
    }

    @Test
    void testNearTheHorizonInverts() {
        // The equator seen from 0.001 degrees off the pole. PROJ 9.8.1's own inverse fails
        // here; proj4js's stops once the estimate reproduces the input (1db928c).
        assertPoint("+proj=ortho +lat_0=89.999 +lon_0=170 +ellps=WGS84",
            -134, 0, 5287715.2159034945, -3566608.199499034, XY_TOLERANCE, 1e-6);
    }

    @Test
    void testLocalOrthographicFromWkt2() {
        // San Francisco airport grid, in US survey feet
        assertPoint(SFO_LOCAL_ORTHOGRAPHIC_WKT2, -122.30, 37.70, 11978.040149, 35566.977582,
            1e-2, 1e-6);
    }

    @Test
    void testFarSideIsNotProjected() {
        assertNull(new Proj(OBLIQUE).forward(
            new Point(Math.toRadians(150), Math.toRadians(0))));
    }

    @Test
    void testInverseOutsideTheDiscIsNull() {
        for (String def : new String[] {
                OBLIQUE,
                "+proj=ortho +lat_0=0 +lon_0=10 +ellps=WGS84",
                "+proj=ortho +lat_0=90 +lon_0=10 +ellps=WGS84"}) {
            assertNull(new Proj(def).inverse(new Point(7000000, 0)), def);
        }
    }

    @Test
    void testNamesAreRegistered() {
        for (String name : new String[] {
                "ortho", "Orthographic", "Local_Orthographic", "Local Orthographic"}) {
            assertTrue(ProjectionRegistry.get(name) instanceof Orthographic, name);
        }
    }

    @Test
    void testEllipsoidalOrthographicSurvivesEveryExport() {
        Proj original = new Proj(OBLIQUE + " +x_0=1000 +y_0=2000");
        Point want = Proj4.proj4(WGS84, OBLIQUE + " +x_0=1000 +y_0=2000")
            .forward(new Point(20, 50));
        String wkt1 = CRSSerializer.toWkt1(original);
        String wkt2 = CRSSerializer.toWkt2(original);
        String projJson = CRSSerializer.toProjJson(original);
        assertTrue(wkt1.contains("PROJECTION[\"Orthographic\"]"), wkt1);
        assertTrue(wkt2.contains("METHOD[\"Orthographic\"]"), wkt2);
        assertTrue(projJson.contains("\"name\": \"Orthographic\""), projJson);
        for (String serialized : new String[] {
                CRSSerializer.toProjString(original), wkt1, wkt2, projJson}) {
            assertFalse(serialized.contains("Local"), serialized);
            Point got = Proj4.proj4(WGS84, serialized).forward(new Point(20, 50));
            assertEquals(want.x, got.x, XY_TOLERANCE, serialized);
            assertEquals(want.y, got.y, XY_TOLERANCE, serialized);
        }
    }

    @Test
    void testAzimuthAndScaleSurviveEveryExport() {
        Proj original = new Proj(LOCAL);
        // PROJ 9.8.1
        Point want = Proj4.proj4(WGS84, LOCAL).forward(new Point(25, 30));
        assertEquals(402889.607156, want.x, XY_TOLERANCE);
        assertEquals(2424958.597521, want.y, XY_TOLERANCE);

        String projString = CRSSerializer.toProjString(original);
        String wkt1 = CRSSerializer.toWkt1(original);
        String wkt2 = CRSSerializer.toWkt2(original);
        String projJson = CRSSerializer.toProjJson(original);
        // The azimuth is written from radians, so its digits are checked on re-import below
        assertTrue(projString.contains("+alpha="), projString);
        assertTrue(projString.contains("+k_0=1.0005"), projString);
        assertTrue(wkt1.contains("PROJECTION[\"Local Orthographic\"]"), wkt1);
        assertTrue(wkt1.contains("PARAMETER[\"azimuth\","), wkt1);
        assertTrue(wkt1.contains("PARAMETER[\"scale_factor\",1.0005]"), wkt1);
        assertTrue(wkt2.contains("METHOD[\"Local Orthographic\"]"), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"Azimuth at projection centre\","), wkt2);
        assertTrue(wkt2.contains("PARAMETER[\"Scale factor at projection centre\",1.0005"), wkt2);
        assertTrue(projJson.contains("\"name\": \"Local Orthographic\""), projJson);
        assertTrue(projJson.contains("\"name\": \"Azimuth at projection centre\""), projJson);

        for (String serialized : new String[] {projString, wkt1, wkt2, projJson}) {
            Proj reimported = new Proj(serialized);
            assertEquals(Math.toRadians(15), reimported.getParams().alpha, 1e-12, serialized);
            assertEquals(1.0005, reimported.getParams().k0, 0.0, serialized);
            Point got = Proj4.proj4(WGS84, serialized).forward(new Point(25, 30));
            assertEquals(want.x, got.x, XY_TOLERANCE, serialized);
            assertEquals(want.y, got.y, XY_TOLERANCE, serialized);
        }
    }

    @Test
    void testScaleAloneIsLocalOrthographic() {
        // PROJ names the method Local Orthographic as soon as either parameter is set
        Proj scaled = new Proj("+proj=ortho +lat_0=10 +lon_0=20 +k_0=0.9 +ellps=WGS84");
        assertTrue(CRSSerializer.toWkt2(scaled).contains("METHOD[\"Local Orthographic\"]"));
    }
}
