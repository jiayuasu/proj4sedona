package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.transform.Converter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The inverse of the world projections at and beyond their limits (proj4js e8750a4).
 *
 * <p>A coordinate beyond the pole, or further than 180 degrees from the central meridian,
 * is outside the projected world. The inverse clamps it to the edge it lies beyond, so it
 * stays in its hemisphere; wrapping it instead moved a point east of the map to the western
 * hemisphere, and a point north of it to the southern one. PROJ has no single behavior
 * here (an error for some projections, a wrapped or unclamped value for others), so the
 * expectations are those of proj4js.</p>
 */
class WorldProjectionInverseLimitsTest {

    private static final String WGS84 = "EPSG:4326";
    private static final double LON_TOLERANCE = 1e-6;
    private static final double LAT_TOLERANCE = 1e-5;

    @BeforeEach
    void setUp() {
        ProjectionRegistry.reset();
        ProjectionRegistry.start();
    }

    private static void assertInverse(Converter converter, double x, double y,
                                      double lon, double lat, String what) {
        double[] result = converter.inverse(new double[] {x, y});
        assertNotNull(result, what);
        assertEquals(lon, result[0], LON_TOLERANCE, "longitude of " + what);
        assertEquals(lat, result[1], LAT_TOLERANCE, "latitude of " + what);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "+proj=moll +ellps=WGS84",
        "+proj=eqearth +ellps=WGS84",
        "+proj=robin +R=6371000",
        "+proj=sinu +R=6371000 +x_0=0 +y_0=0",
        "+proj=sinu +ellps=WGS84 +x_0=0 +y_0=0",
        "+proj=eck6 +R=6371000 +lon_0=0 +x_0=0 +y_0=0",
        "+proj=vandg +R=6371000 +lon_0=0 +x_0=0 +y_0=0"
    })
    void invertsThePolesAndClampsBeyondThemAndTheAntimeridian(String definition) {
        Converter converter = Proj4.proj4(WGS84, definition);
        double east = converter.forward(new double[] {180, 0})[0];
        double north = converter.forward(new double[] {0, 90})[1];
        double south = converter.forward(new double[] {0, -90})[1];

        assertInverse(converter, 0, north, 0, 90, "the north pole");
        assertInverse(converter, 0, south, 0, -90, "the south pole");
        assertInverse(converter, 1.5 * east, 0, 180, 0, "a point east of the map");
        assertInverse(converter, -1.5 * east, 0, -180, 0, "a point west of the map");
        assertInverse(converter, 0, 3 * north, 0, 90, "a point north of the map");
        assertInverse(converter, 0, 3 * south, 0, -90, "a point south of the map");
    }

    // Van der Grinten is bounded by a circle, so +over has no longitudes beyond it to keep
    @ParameterizedTest(name = "{0} +over")
    @ValueSource(strings = {
        "+proj=moll +ellps=WGS84",
        "+proj=eqearth +ellps=WGS84",
        "+proj=robin +R=6371000",
        "+proj=sinu +R=6371000 +x_0=0 +y_0=0",
        "+proj=sinu +ellps=WGS84 +x_0=0 +y_0=0",
        "+proj=eck6 +R=6371000 +lon_0=0 +x_0=0 +y_0=0"
    })
    void overKeepsLongitudesBeyondTheAntimeridian(String definition) {
        double east = Proj4.proj4(WGS84, definition).forward(new double[] {180, 0})[0];
        Converter over = Proj4.proj4(WGS84, definition + " +over");

        assertEquals(270, over.inverse(new double[] {1.5 * east, 0})[0], LON_TOLERANCE);
        assertEquals(-270, over.inverse(new double[] {-1.5 * east, 0})[0], LON_TOLERANCE);
    }
}
