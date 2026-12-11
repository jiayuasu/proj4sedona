package org.datasyslab.proj4sedona.constants;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PROJ's ellipsoid names for WGS72, APL4.9, danish, GSK2011 and PZ90 (proj4js 2316bde).
 * An unknown {@code +ellps} silently falls back to WGS 84, so a missing name is a wrong
 * figure of the Earth rather than an error. The parameters are those of {@code proj -le};
 * the projected points are upstream's test/testData.js, confirmed with {@code cs2cs}.
 */
class EllipsoidNamesTest {

    private static final Proj WGS84 = Proj4.projection("WGS84");

    @Test
    void resolvesProjEllipsoidNames() {
        assertEllipsoid("WGS72", 6378135, 298.26, "WGS 72");
        assertEllipsoid("APL4.9", 6378137, 298.25, "Appl. Physics. 1965");
        assertEllipsoid("danish", 6377019.2563, 300, "Andrae 1876 (Denmark, Iceland)");
        assertEllipsoid("GSK2011", 6378136.5, 298.2564151, "GSK-2011");
        assertEllipsoid("PZ90", 6378136, 298.25784, "PZ-90");
    }

    @Test
    void danishIsNotAndrae() {
        // Both are "Andrae 1876" at rf = 300, but with different semi-major axes.
        assertNotNull(Ellipsoid.get("danish"));
        assertNotSame(Ellipsoid.get("andrae"), Ellipsoid.get("danish"));
        assertEquals(6377104.43, Ellipsoid.get("andrae").getA(), 0);
    }

    @Test
    void keepsTheNamesProj4jsUsedBefore() {
        // proj4js called these WGS7 and APL4 until 2316bde. PROJ never did, but
        // definitions written for this library may, so they stay as aliases.
        assertSame(Ellipsoid.get("WGS72"), Ellipsoid.get("WGS7"));
        assertSame(Ellipsoid.get("APL4.9"), Ellipsoid.get("APL4"));
        assertSame(Ellipsoid.WGS7, Ellipsoid.get("WGS72"));
        assertSame(Ellipsoid.APL4, Ellipsoid.get("APL4.9"));
    }

    @Test
    void projectsOnWgs72() {
        String utm1 = "+proj=utm +zone=1 +ellps=WGS72 +units=m +no_defs";
        assertPoint(utm1, -177.78, 75.6, 478347.584886, 8390693.131553);
        assertPoint(utm1, -176.22, 8.4, 585872.032216, 928604.062033);
    }

    @Test
    void projectsOnGsk2011() {
        assertPoint("+proj=tmerc +lat_0=0 +lon_0=39 +k=1 +x_0=13500000 +y_0=0 +ellps=GSK2011 +units=m +no_defs",
                40.5, 55.75, 13594188.454925, 6181746.788489);
    }

    @Test
    void projectsOnPz90() {
        assertPoint("+proj=tmerc +lat_0=0 +lon_0=39 +k=1 +x_0=7500000 +y_0=0 +ellps=PZ90 +units=m +no_defs",
                40.5, 55.75, 7594188.446509, 6181746.424936);
    }

    @Test
    void projectsOnDanish() {
        assertPoint("+proj=tmerc +lat_0=0 +lon_0=9 +k=0.9996 +x_0=500000 +y_0=0 +ellps=danish +units=m +no_defs",
                10.5, 56, 593530.07673, 6206154.182981);
    }

    @Test
    void projectsOnApl49() {
        assertPoint("+proj=utm +zone=31 +ellps=APL4.9 +units=m +no_defs",
                4.5, 52, 602972.986873, 5762099.87792);
    }

    @Test
    void exportsTheProjNames() {
        // PROJ rejects +ellps=WGS7 and +ellps=APL4, so the export must not write them.
        String wgs72 = CRSSerializer.toProjString(Proj4.projection("+proj=longlat +ellps=WGS7 +no_defs"));
        assertTrue(wgs72.contains("+ellps=WGS72"), wgs72);
        String apl = CRSSerializer.toProjString(Proj4.projection("+proj=longlat +ellps=APL4 +no_defs"));
        assertTrue(apl.contains("+ellps=APL4.9"), apl);
    }

    private static void assertEllipsoid(String code, double a, double rf, String name) {
        Ellipsoid ellipsoid = Ellipsoid.get(code);
        assertNotNull(ellipsoid, code);
        assertEquals(code, ellipsoid.getCode());
        assertEquals(a, ellipsoid.getA(), 0, code + " a");
        assertEquals(rf, ellipsoid.getRf(), 0, code + " rf");
        assertEquals(name, ellipsoid.getEllipseName());
    }

    private static void assertPoint(String code, double lon, double lat, double x, double y) {
        Proj proj = Proj4.projection(code);

        Point forward = Proj4.transform(WGS84, proj, new Point(lon, lat));
        assertEquals(x, forward.x, 1e-2, "x");
        assertEquals(y, forward.y, 1e-2, "y");

        Point inverse = Proj4.transform(proj, WGS84, new Point(x, y));
        assertEquals(lon, inverse.x, 1e-6, "longitude");
        assertEquals(lat, inverse.y, 1e-6, "latitude");
    }
}
