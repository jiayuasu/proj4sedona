package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.constants.Values;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.datasyslab.proj4sedona.transform.Converter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for Equidistant Cylindrical (eqc).
 *
 * <p>On an ellipsoid the projection uses the ellipsoidal formulas of EPSG method 1028, as
 * proj4js (b43772f) and PROJ 9.8 do; on a sphere it is EPSG method 1029. Expected values
 * are the proj4js test points, each confirmed with PROJ 9.8.1 (cs2cs).</p>
 */
class EquidistantCylindricalTest {

    private static final double XY_TOLERANCE = 1e-6;
    private static final double LL_TOLERANCE = 1e-9;
    // proj4js's own tolerances, for the WKT definitions: their WGS 84 datum goes through the
    // iterative geocentric conversion, which is only good to a few micrometres
    private static final double WKT_XY_TOLERANCE = 1e-2;
    private static final double WKT_LL_TOLERANCE = 1e-6;
    private static final double ANGULAR_TOLERANCE = 1e-12;
    private static final String WGS84 = "+proj=longlat +datum=WGS84 +no_defs";
    private static final String EQC =
        "+proj=eqc +lat_0=20 +lat_ts=30 +lon_0=10 "
            + "+x_0=1234 +y_0=-5678 +datum=WGS84 +units=m +no_defs";

    // EPSG:4087
    private static final String WORLD_EQUIDISTANT_CYLINDRICAL_WKT1 =
        "PROJCS[\"WGS 84 / World Equidistant Cylindrical\",GEOGCS[\"WGS 84\",DATUM[\"WGS_1984\",SPH"
            + "EROID[\"WGS 84\",6378137,298.257223563,AUTHORITY[\"EPSG\",\"7030\"]],AUTHORITY[\"EPSG\",\"632"
            + "6\"]],PRIMEM[\"Greenwich\",0,AUTHORITY[\"EPSG\",\"8901\"]],UNIT[\"degree\",0.0174532925199433"
            + ",AUTHORITY[\"EPSG\",\"9122\"]],AUTHORITY[\"EPSG\",\"4326\"]],PROJECTION[\"Equirectangular\"],P"
            + "ARAMETER[\"standard_parallel_1\",0],PARAMETER[\"central_meridian\",0],PARAMETER[\"false_e"
            + "asting\",0],PARAMETER[\"false_northing\",0],UNIT[\"metre\",1,AUTHORITY[\"EPSG\",\"9001\"]],AX"
            + "IS[\"Easting\",EAST],AXIS[\"Northing\",NORTH],AUTHORITY[\"EPSG\",\"4087\"]]";

    // ESRI:54001
    private static final String WORLD_PLATE_CARREE_ESRI =
        "PROJCS[\"World_Plate_Carree\",GEOGCS[\"GCS_WGS_1984\",DATUM[\"D_WGS_1984\",SPHEROID[\"WGS_1"
            + "984\",6378137.0,298.257223563]],PRIMEM[\"Greenwich\",0.0],UNIT[\"Degree\",0.0174532925199"
            + "433]],PROJECTION[\"Plate_Carree\"],PARAMETER[\"False_Easting\",0.0],PARAMETER[\"False_Nor"
            + "thing\",0.0],PARAMETER[\"Central_Meridian\",0.0],UNIT[\"Meter\",1.0]]";

    // ESRI:103881
    private static final String MOON_EQUIDISTANT_CYLINDRICAL_ESRI =
        "PROJCS[\"Moon_2000_Equidistant_Cylindrical\",GEOGCS[\"GCS_Moon_2000\",DATUM[\"D_Moon_2000"
            + "\",SPHEROID[\"Moon_2000_IAU_IAG\",1737400.0,0.0]],PRIMEM[\"Reference_Meridian\",0.0],UNIT"
            + "[\"Degree\",0.0174532925199433]],PROJECTION[\"Equidistant_Cylindrical_Ellipsoidal\"],PAR"
            + "AMETER[\"False_Easting\",0.0],PARAMETER[\"False_Northing\",0.0],PARAMETER[\"Central_Merid"
            + "ian\",0.0],PARAMETER[\"Standard_Parallel_1\",0.0],UNIT[\"Meter\",1.0]]";

    @BeforeEach
    void setUp() {
        ProjectionRegistry.reset();
        ProjectionRegistry.start();
    }

    private static void assertForwardAndInverse(
            String from, String to, double lon, double lat, double x, double y) {
        assertForwardAndInverse(from, to, lon, lat, x, y, XY_TOLERANCE, LL_TOLERANCE);
    }

    private static void assertForwardAndInverse(
            String from, String to, double lon, double lat, double x, double y,
            double xyTolerance, double llTolerance) {
        Converter converter = Proj4.proj4(from, to);
        Point projected = converter.forward(new Point(lon, lat));
        assertEquals(x, projected.x, xyTolerance, "x of " + to);
        assertEquals(y, projected.y, xyTolerance, "y of " + to);
        Point geographic = converter.inverse(new Point(x, y));
        assertEquals(lon, geographic.x, llTolerance, "lon of " + to);
        assertEquals(lat, geographic.y, llTolerance, "lat of " + to);
    }

    @Test
    void ellipsoidalPlateCarreeMatchesProj() {
        assertForwardAndInverse(WGS84,
            "+proj=eqc +lat_ts=0 +lat_0=0 +lon_0=0 +x_0=0 +y_0=0 +ellps=WGS84 +units=m +no_defs",
            30, 45, 3339584.723798, 4984944.377978);
    }

    @Test
    void ellipsoidalStandardParallelAndOriginMatchProj() {
        assertForwardAndInverse(WGS84,
            "+proj=eqc +lat_ts=30 +lat_0=20 +lon_0=10 +x_0=500000 +y_0=200000 "
                + "+ellps=WGS84 +units=m +no_defs",
            25, 0, 1947294.203763, -2012366.254172);
    }

    @Test
    void nonzeroLatitudeOfOriginMatchesProjForwardAndInverse() {
        Converter converter = Proj4.proj4(WGS84, EQC);

        Point projected = converter.forward(new Point(25, 35));
        assertEquals(1448528.203763448, projected.x, XY_TOLERANCE);
        assertEquals(1656548.647523306, projected.y, XY_TOLERANCE);

        Point geographic = converter.inverse(projected);
        assertEquals(25.0, geographic.x, ANGULAR_TOLERANCE);
        assertEquals(35.0, geographic.y, ANGULAR_TOLERANCE);
    }

    @Test
    void sphericalLatitudeDifferenceIsNotWrapped() {
        // The pole is 120 degrees from a -30 degree origin; wrapping that difference into
        // [-90, 90] used to put the north pole south of the origin (proj4js 2422c93).
        assertForwardAndInverse("+proj=longlat +R=6371000 +no_defs",
            "+proj=eqc +lat_ts=30 +lat_0=-30 +R=6371000 +units=m +no_defs",
            10, 90, 962976.312461, 13343391.197347);
    }

    @Test
    void omittedZeroAndNanLatitudeOfTrueScaleAllSelectPlateCarree() {
        String base = "+proj=eqc +lat_0=20 +lon_0=10 +x_0=1234 +y_0=-5678 "
            + "+datum=WGS84 +units=m +no_defs";

        for (String latTs : new String[] {"", " +lat_ts=0", " +lat_ts=NaN"}) {
            Proj projection = new Proj(base + latTs);
            Point projected = projection.forward(new Point(25 * Values.D2R, 35 * Values.D2R));
            assertEquals(1671026.361899104, projected.x, XY_TOLERANCE, latTs);
            assertEquals(1656548.647523306, projected.y, XY_TOLERANCE, latTs);
        }
    }

    @Test
    void wkt1EquirectangularOnAnEllipsoidUsesTheEllipsoidalFormulas() {
        assertForwardAndInverse(WGS84, WORLD_EQUIDISTANT_CYLINDRICAL_WKT1,
            0, 60, 0, 6654072.819491, WKT_XY_TOLERANCE, WKT_LL_TOLERANCE);
    }

    @Test
    void esriPlateCarreeIsEquidistantCylindrical() {
        assertForwardAndInverse(WGS84, WORLD_PLATE_CARREE_ESRI,
            50, 30, 5565974.539664, 3320113.39794, WKT_XY_TOLERANCE, WKT_LL_TOLERANCE);
    }

    @Test
    void esriEquidistantCylindricalEllipsoidalIsEquidistantCylindrical() {
        // The Moon is a sphere here, so the ellipsoidal method reduces to the spherical one
        assertForwardAndInverse(WGS84, MOON_EQUIDISTANT_CYLINDRICAL_ESRI,
            50, 30, 1516167.521207, 909700.512724, WKT_XY_TOLERANCE, WKT_LL_TOLERANCE);
    }

    @Test
    void everyProj4jsNameIsRegistered() {
        for (String name : new String[] {
                "Equirectangular", "Equidistant_Cylindrical", "Equidistant_Cylindrical_Spherical",
                "Equidistant_Cylindrical_Ellipsoidal", "Plate_Carree", "eqc",
                // the EPSG method names, as WKT2 and PROJJSON spell them
                "Equidistant Cylindrical", "Equidistant Cylindrical (Spherical)"}) {
            assertTrue(ProjectionRegistry.get(name) instanceof EquidistantCylindrical, name);
        }
    }

    @Test
    void esriNamesExportAsEquidistantCylindrical() {
        for (String wkt : new String[] {
                WORLD_PLATE_CARREE_ESRI, MOON_EQUIDISTANT_CYLINDRICAL_ESRI}) {
            Proj projection = new Proj(wkt);
            assertTrue(CRSSerializer.toProjString(projection).contains("+proj=eqc"), wkt);
            assertTrue(CRSSerializer.toWkt2(projection)
                .contains("METHOD[\"Equidistant Cylindrical\"]"), wkt);
        }
    }
}
