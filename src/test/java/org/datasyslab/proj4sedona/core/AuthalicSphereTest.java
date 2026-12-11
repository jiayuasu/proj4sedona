package org.datasyslab.proj4sedona.core;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.grid.GridData;
import org.datasyslab.proj4sedona.grid.NadgridRegistry;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.datasyslab.proj4sedona.projection.ProjectionParams;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for {@code +R_A}: the projection works on the authalic sphere of the ellipsoid,
 * while the datum keeps the ellipsoid (proj4js da4974a, as PROJ does).
 *
 * <p>Expected values are the proj4js test points, confirmed with PROJ 9.8.1: cs2cs
 * EPSG:4326 to ESRI:54003 for Miller, EPSG:4267 to EPSG:9311 for Lambert Azimuthal Equal
 * Area, and {@code proj} for the bare projections.</p>
 */
class AuthalicSphereTest {

    private static final double XY_TOLERANCE = 1e-6;
    private static final double LL_TOLERANCE = 1e-9;
    // A Helmert shift and its reverse do not cancel exactly: PROJ's own round trip of these
    // points is off by 2e-9 degrees
    private static final double HELMERT_LL_TOLERANCE = 1e-8;
    private static final String WGS84 = "+proj=longlat +datum=WGS84 +no_defs";
    private static final String NAD27 = "+proj=longlat +datum=NAD27 +no_defs";
    // ESRI:54003
    private static final String MILLER =
        "+proj=mill +R_A +lon_0=0 +x_0=0 +y_0=0 +datum=WGS84 +units=m +no_defs";
    // EPSG:9311
    private static final String NAD27_LAEA =
        "+proj=laea +R_A +lat_0=45 +lon_0=-100 +x_0=0 +y_0=0 +datum=NAD27 +units=m +no_defs "
            + "+type=crs";
    private static final String CLARKE_LAEA_WITH_HELMERT =
        "+proj=laea +R_A +lat_0=45 +lon_0=-100 +x_0=0 +y_0=0 +ellps=clrk66 "
            + "+towgs84=-8,160,176,0,0,0,0 +units=m +no_defs";
    // The authalic radius of WGS 84, from PROJ: x of +proj=merc +R_A +ellps=WGS84 at 1 radian
    private static final double WGS84_AUTHALIC_RADIUS = 6371007.181082429;

    // The registry grid list of NAD27. Other tests leave some of these loaded in the shared
    // registry; the tests here are about the state with none, so they set them aside.
    private static final String[] NAD27_GRIDS = {"conus", "alaska", "ntv2_0.gsb", "ntv1_can.dat"};
    private final Map<String, GridData> setAside = new HashMap<>();

    @BeforeEach
    void setNad27GridsAside() {
        for (String key : NAD27_GRIDS) {
            GridData grid = NadgridRegistry.remove(key);
            if (grid != null) {
                setAside.put(key, grid);
            }
        }
    }

    @AfterEach
    void restoreNad27Grids() {
        for (Map.Entry<String, GridData> entry : setAside.entrySet()) {
            NadgridRegistry.put(entry.getKey(), entry.getValue());
        }
        setAside.clear();
    }

    private static void assertForwardAndInverse(
            String from, String to, double lon, double lat, double x, double y) {
        assertForwardAndInverse(from, to, lon, lat, x, y, LL_TOLERANCE);
    }

    private static void assertForwardAndInverse(
            String from, String to, double lon, double lat, double x, double y,
            double llTolerance) {
        // Proj objects built directly: Proj4.proj4(from, to) may inject a grid for the pair
        Point projected = Proj4.transform(new Proj(from), new Proj(to), new Point(lon, lat));
        assertEquals(x, projected.x, XY_TOLERANCE, "x of " + to);
        assertEquals(y, projected.y, XY_TOLERANCE, "y of " + to);
        Point geographic = Proj4.transform(new Proj(to), new Proj(from), new Point(x, y));
        assertEquals(lon, geographic.x, llTolerance, "lon of " + to);
        assertEquals(lat, geographic.y, llTolerance, "lat of " + to);
    }

    @Test
    void projectionParametersDescribeTheAuthalicSphere() {
        ProjectionParams params = new Proj(MILLER).getParams();
        assertEquals(WGS84_AUTHALIC_RADIUS, params.a, 1e-6);
        assertEquals(params.a, params.b, 0.0);
        assertTrue(params.sphere);
        assertEquals(0.0, params.es, 0.0);
        assertEquals(0.0, params.e, 0.0);
        assertEquals(0.0, params.ep2, 0.0);
    }

    @Test
    void datumKeepsTheEllipsoid() {
        DatumParams authalic = new Proj(MILLER).getParams().datum;
        DatumParams ellipsoidal = new Proj(MILLER.replace(" +R_A", "")).getParams().datum;
        assertEquals(6378137.0, authalic.getA(), 0.0);
        assertEquals(ellipsoidal.getB(), authalic.getB(), 0.0);
        assertEquals(ellipsoidal.getEs(), authalic.getEs(), 0.0);
        assertEquals(ellipsoidal.getEp2(), authalic.getEp2(), 0.0);
        assertTrue(authalic.getEs() > 0.006);
    }

    @Test
    void millerProjectsOnTheAuthalicSphere() {
        assertForwardAndInverse(WGS84, MILLER, 100, 40, 11119505.197809, 4698879.749326);
    }

    @Test
    void lambertAzimuthalEqualAreaProjectsOnTheAuthalicSphere() {
        // Within NAD27 there is no datum step
        assertForwardAndInverse(NAD27, NAD27_LAEA, -90, 40, 850045.547649, -504360.108327);
    }

    @Test
    void helmertShiftUsesTheEllipsoidNotTheSphere() {
        // PROJ runs +inv +proj=cart +ellps=clrk66 after the Helmert, not a sphere
        assertForwardAndInverse(WGS84, CLARKE_LAEA_WITH_HELMERT,
            -90, 40, 850053.867229, -504362.638027, HELMERT_LL_TOLERANCE);
    }

    @Test
    void registryGridDatumFallsBackToItsHelmertUnderRA() {
        // No NAD27 grid covers southern Texas unless conus is loaded, so the EPSG:4267
        // Helmert (-8, 160, 176) applies, as without +R_A. The expected value is PROJ's for
        // that Helmert spelled out; the point is outside the Canadian grid other tests load.
        assertHelmertFallbackInTexas(NAD27_LAEA);
    }

    private static void assertHelmertFallbackInTexas(String laea) {
        assertForwardAndInverse(WGS84, laea, -98, 27, 200630.863360, -1991042.386462,
            HELMERT_LL_TOLERANCE);
    }

    @Test
    void mercatorIsSphericalOnTheAuthalicSphere() {
        // merc derives its eccentricity from the axes, which are now those of the sphere
        Proj mercator = new Proj("+proj=merc +R_A +ellps=WGS84 +units=m +no_defs");
        Point projected = mercator.forward(new Point(Math.toRadians(12), Math.toRadians(40)));
        assertEquals(1334340.623737092, projected.x, XY_TOLERANCE);
        assertEquals(4860502.871833474, projected.y, XY_TOLERANCE);
    }

    @Test
    void projStringExportKeepsTheDatumEllipsoid() {
        Proj original = new Proj(NAD27_LAEA);
        String exported = CRSSerializer.toProjString(original);
        assertTrue(exported.contains("+R_A"), exported);
        assertTrue(exported.contains("+ellps=clrk66"), exported);
        assertTrue(exported.contains("+datum=NAD27"), exported);

        Proj reimported = new Proj(exported);
        assertEquals(original.getParams().a, reimported.getParams().a, 0.0, exported);
        assertEquals(original.getParams().datum.getEs(),
            reimported.getParams().datum.getEs(), 0.0, exported);
        assertHelmertFallbackInTexas(exported);
    }

    @Test
    void projStringExportKeepsAnExplicitHelmertAndEllipsoid() {
        String exported = CRSSerializer.toProjString(new Proj(CLARKE_LAEA_WITH_HELMERT));
        assertTrue(exported.contains("+R_A"), exported);
        assertTrue(exported.contains("+ellps=clrk66"), exported);
        assertTrue(exported.contains("+towgs84=-8,160,176"), exported);
        assertForwardAndInverse(WGS84, exported, -90, 40, 850053.867229, -504362.638027,
            HELMERT_LL_TOLERANCE);
    }

    @Test
    void standardExportsStillRejectRA() {
        Proj original = new Proj(NAD27_LAEA);
        assertThrows(UnsupportedOperationException.class, () -> CRSSerializer.toWkt1(original));
        assertThrows(UnsupportedOperationException.class, () -> CRSSerializer.toWkt2(original));
        assertThrows(UnsupportedOperationException.class,
            () -> CRSSerializer.toProjJson(original));
    }
}
