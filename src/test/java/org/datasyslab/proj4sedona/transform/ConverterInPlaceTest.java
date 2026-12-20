package org.datasyslab.proj4sedona.transform;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.datasyslab.proj4sedona.defs.BuiltInCRSProvider;
import org.datasyslab.proj4sedona.parser.ProjString;
import org.junit.jupiter.api.Test;

import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConverterInPlaceTest {

    private static final String WGS84 = "EPSG:4326";

    @Test
    void utmAgreesWithExtendedProjectionInBothHemispheres() {
        for (int zone : new int[] {1, 18, 60}) {
            for (boolean south : new boolean[] {false, true}) {
                String code = "EPSG:" + ((south ? 32700 : 32600) + zone);
                Converter converter = Proj4.cachedConverter(WGS84, code);
                double center = 6 * zone - 183;
                double sign = south ? -1 : 1;
                double limit = south ? -80 : 84;
                // Interior, near-equatorial worst case and the transition at the zone edge.
                for (Point p : new Point[] {
                        new Point(center + 1, sign * 40.72, 75, 345),
                        new Point(center - 2.99, sign * 0.01, 0, 42),
                        new Point(center + 2.995, limit - sign * 0.005, 2, 7)}) {
                    checkBothDirections(converter, p, 2e-5, 2e-10);
                }

                // At or outside a zone limit use the full projection, including the sign
                // of the longitude when the zone meets the antimeridian.
                for (Point p : new Point[] {
                        new Point(center - 3, sign * 69, 8, 9),
                        new Point(center + 3, sign * 69),
                        new Point(center + 4, sign * 70),
                        new Point(center - 1, -sign * 40),
                        new Point(center + 1, sign * 88)}) {
                    checkBothDirections(converter, p, 0, 0);
                }
            }
        }
    }

    @Test
    void utmIsContinuousAcrossTheZoneEdge() {
        Converter converter = Proj4.cachedConverter(WGS84, "EPSG:32618");
        double edge = -72;
        Point west = converter.forwardInPlace(new Point(Math.nextDown(edge), 40));
        Point east = converter.forwardInPlace(new Point(Math.nextUp(edge), 40));
        assertEquals(west.x, east.x, 1e-8);
        assertEquals(west.y, east.y, 1e-8);
    }

    @Test
    void webMercatorPreservesMeasuresAndWrapsLongitude() {
        Converter converter = Proj4.cachedConverter(WGS84, "EPSG:3857");
        checkBothDirections(converter, new Point(-74, 40.72, 75, 345), 0, 0);
        checkBothDirections(converter, new Point(181, -30, 0, 12), 0, 0);
        checkBothDirections(Proj4.cachedConverter("EPSG:3857", WGS84),
            new Point(20100000, -4000, 20, 800), 0, 0);
    }

    @Test
    void customUnitsDatumsAndPrimeMeridiansUseTheFullConverter() {
        // These feet would also be plausible UTM coordinates in metres.
        checkBothDirections(Proj4.cachedConverter("+proj=utm +zone=18 +datum=WGS84 +units=ft", WGS84),
            new Point(600000, 4500000, 15, 20), 0, 0);
        checkBothDirections(Proj4.cachedConverter("EPSG:26918", WGS84),
            new Point(536000, 4500000, 15, 20), 0, 0);
        checkBothDirections(Proj4.cachedConverter("EPSG:32618", "+proj=longlat +datum=WGS84 +pm=paris"),
            new Point(536000, 4500000, 15, 20), 0, 0);
    }

    @Test
    void parsedOverridesTakePrecedenceOverTheOriginalString() {
        ProjectionDef utm = ProjString.parse(BuiltInCRSProvider.wgs84Utm(18, false));
        utm.setToMeter(0.3048);
        checkBothDirections(new Converter(new Proj(WGS84), new Proj(utm)), new Point(-75, 40), 0, 0);

        utm.setToMeter(1.0);
        utm.setApprox(true);
        checkBothDirections(new Converter(new Proj(WGS84), new Proj(utm)), new Point(-72.001, 40), 0, 0);

        ProjectionDef geographic = ProjString.parse(BuiltInCRSProvider.WGS84);
        geographic.setFromGreenwich(0.1);
        checkBothDirections(new Converter(new Proj(geographic), new Proj("EPSG:32618")),
            new Point(-75, 40), 0, 0);
    }

    @Test
    void invalidInputsRetainStandardFailureSemantics() {
        for (String code : new String[] {"EPSG:3857", "EPSG:32618"}) {
            Converter converter = Proj4.cachedConverter(WGS84, code);
            for (double value : new double[] {Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY}) {
                assertThrows(IllegalArgumentException.class, () -> converter.forwardInPlace(new Point(value, 40)));
                assertThrows(IllegalArgumentException.class, () -> converter.inverseInPlace(new Point(500000, value)));
            }
        }
        assertNull(Proj4.cachedConverter(WGS84, "EPSG:3857").forwardInPlace(new Point(0, 90)));
        assertNull(Proj4.cachedConverter("EPSG:3857", WGS84).inverseInPlace(new Point(0, -90)));
    }

    private static void checkBothDirections(Converter converter, Point source, double forwardTolerance,
            double inverseTolerance) {
        Point original = source.copy();
        Point projected = converter.forward(source);
        assertEquals(original, source);
        // Start the inverse from the full result so the two approximations cannot cancel.
        Point saved = projected.copy();
        Point restored = converter.inverse(projected);
        assertEquals(saved, projected);

        Converter reverse = new Converter(converter.getTo(), converter.getFrom());
        checkResult(converter::forwardInPlace, source, projected, forwardTolerance);
        checkResult(reverse::inverseInPlace, source, projected, forwardTolerance);
        checkResult(converter::inverseInPlace, projected, restored, inverseTolerance);
        checkResult(reverse::forwardInPlace, projected, restored, inverseTolerance);
    }

    private static void checkResult(UnaryOperator<Point> transform, Point source, Point expected, double tolerance) {
        Point actual = source.copy();
        assertSame(actual, transform.apply(actual));
        assertEquals(expected.x, actual.x, tolerance);
        assertEquals(expected.y, actual.y, tolerance);
        assertEquals(expected.z, actual.z);
        assertEquals(expected.m, actual.m);
    }
}
