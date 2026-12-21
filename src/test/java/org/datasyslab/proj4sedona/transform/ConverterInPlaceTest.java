package org.datasyslab.proj4sedona.transform;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.datasyslab.proj4sedona.defs.BuiltInCRSProvider;
import org.datasyslab.proj4sedona.parser.ProjString;
import org.datasyslab.proj4sedona.projection.Mercator;
import org.datasyslab.proj4sedona.projection.ProjectionRegistry;
import org.datasyslab.proj4sedona.projection.UTM;
import org.junit.jupiter.api.Test;

import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConverterInPlaceTest {

    private static final String WGS84 = "EPSG:4326";

    @Test
    void utmAgreesWithExtendedProjectionInBothHemispheres() {
        for (int zone = 1; zone <= 60; zone++) {
            for (boolean south : new boolean[] {false, true}) {
                String code = "EPSG:" + ((south ? 32700 : 32600) + zone);
                Converter converter = Proj4.cachedConverter(WGS84, code);
                double center = 6 * zone - 183;
                double sign = south ? -1 : 1;
                double limit = south ? -80 : 84;
                // Include the zone interior, both edges, the antimeridian and points outside the zone.
                for (Point p : new Point[] {
                        new Point(center + 1, sign * 40.72, 75, 345),
                        new Point(center - 2.99, sign * 0.01, 0, 42),
                        new Point(center + 2.995, limit - sign * 0.005, 2, 7),
                        new Point(center - 3, sign * 69, 8, 9),
                        new Point(center + 3, sign * 69),
                        new Point(center + 4, sign * 70),
                        new Point(center - 1, -sign * 40),
                        new Point(center + 1, sign * 88)}) {
                    checkBothDirections(converter, p);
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
        checkBothDirections(converter, new Point(-74, 40.72, 75, 345));
        checkBothDirections(converter, new Point(181, -30, 0, 12));
        checkBothDirections(Proj4.cachedConverter("EPSG:3857", WGS84),
            new Point(20100000, -4000, 20, 800));
    }

    @Test
    void customUnitsDatumsAndPrimeMeridiansUseTheFullConverter() {
        // These feet would also be plausible UTM coordinates in metres.
        checkBothDirections(Proj4.cachedConverter("+proj=utm +zone=18 +datum=WGS84 +units=ft", WGS84),
            new Point(600000, 4500000, 15, 20));
        checkBothDirections(Proj4.cachedConverter("EPSG:26918", WGS84),
            new Point(536000, 4500000, 15, 20));
        checkBothDirections(Proj4.cachedConverter("EPSG:32618", "+proj=longlat +datum=WGS84 +pm=paris"),
            new Point(536000, 4500000, 15, 20));
    }

    @Test
    void parsedOverridesTakePrecedenceOverTheOriginalString() {
        ProjectionDef utm = ProjString.parse(BuiltInCRSProvider.wgs84Utm(18, false));
        utm.setToMeter(0.3048);
        checkBothDirections(new Converter(new Proj(WGS84), new Proj(utm)), new Point(-75, 40));

        utm.setToMeter(1.0);
        utm.setApprox(true);
        checkBothDirections(new Converter(new Proj(WGS84), new Proj(utm)), new Point(-72.001, 40));

        ProjectionDef geographic = ProjString.parse(BuiltInCRSProvider.WGS84);
        geographic.setFromGreenwich(0.1);
        checkBothDirections(new Converter(new Proj(geographic), new Proj("EPSG:32618")),
            new Point(-75, 40));
    }

    @Test
    void utmUsesUnitsChangedAfterProjectionInitialization() {
        Proj utm = new Proj("EPSG:32618");
        utm.getParams().toMeter = 0.3048;
        checkBothDirections(new Converter(new Proj(WGS84), utm), new Point(-74, 40.72));
    }

    @Test
    void webMercatorUsesPrimeMeridianChangedAfterConverterCreation() {
        Converter converter = new Converter(new Proj(WGS84), new Proj("EPSG:3857"));
        converter.getTo().getParams().fromGreenwich = 0.1;
        checkBothDirections(converter, new Point(-74, 40.72));
    }

    @Test
    void registeredSubclassesRetainTheirProjectionBehavior() {
        ProjectionRegistry.start();
        try {
            ProjectionRegistry.add(() -> new UTM() {
                @Override
                public Point forward(Point p) {
                    Point result = super.forward(p);
                    result.x += 500;
                    return result;
                }

                @Override
                public Point inverse(Point p) {
                    p.x -= 500;
                    return super.inverse(p);
                }
            });
            ProjectionRegistry.add(() -> new Mercator() {
                @Override
                public Point forward(Point p) {
                    return super.forward(p.copy());
                }

                @Override
                public Point inverse(Point p) {
                    return super.inverse(p.copy());
                }
            });
            assertAll(
                () -> checkBothDirections(new Converter(new Proj(WGS84), new Proj("EPSG:32618")),
                    new Point(-74, 40.72, 75, 345)),
                () -> checkBothDirections(new Converter(new Proj(WGS84), new Proj("EPSG:3857")),
                    new Point(-74, 40.72, 75, 345)));
        } finally {
            ProjectionRegistry.reset();
            ProjectionRegistry.start();
        }
    }

    @Test
    void utmInverseSuppliesTheSameIntermediateCoordinatesToCustomProjections() {
        Proj target = new Proj("EPSG:3857") {
            @Override
            public Point forward(Point p) {
                // UTM.inverse returns XYZ. The converter restores the measure at the end.
                assertEquals(Double.NaN, p.m);
                return super.forward(p);
            }
        };
        Converter converter = new Converter(new Proj("EPSG:32618"), target);
        Point input = new Point(584457, 4508156, 75, 345);
        Point expected = converter.forward(input);
        assertEquals(345, expected.m);
        assertEquals(expected, converter.forwardInPlace(input));
    }

    @Test
    void projectionFailureRestoresTheOriginalPoint() {
        Proj failing = new Proj("EPSG:32618") {
            @Override
            public Point forward(Point point) {
                point.z = point.m = Double.NaN;
                throw new IllegalStateException("projection failed");
            }
        };
        Converter converter = new Converter(new Proj(WGS84), failing);
        Point input = new Point(-74, 40.72, 75, 345);
        Point original = input.copy();
        assertThrows(IllegalStateException.class, () -> converter.forwardInPlace(input));
        assertEquals(original, input);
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
        Point pole = new Point(15, 90, 20, 35);
        Point original = pole.copy();
        assertNull(Proj4.cachedConverter(WGS84, "EPSG:3857").forwardInPlace(pole));
        assertEquals(original, pole);
        assertNull(Proj4.cachedConverter("EPSG:3857", WGS84).inverseInPlace(pole));
        assertEquals(original, pole);
    }

    private static void checkBothDirections(Converter converter, Point source) {
        Point original = source.copy();
        Point projected = converter.forward(source);
        assertEquals(original, source);
        Point saved = projected.copy();
        Point restored = converter.inverse(projected);
        assertEquals(saved, projected);

        Converter reverse = new Converter(converter.getTo(), converter.getFrom());
        checkResult(converter::forwardInPlace, source, projected);
        checkResult(reverse::inverseInPlace, source, projected);
        checkResult(converter::inverseInPlace, projected, restored);
        checkResult(reverse::forwardInPlace, projected, restored);
    }

    private static void checkResult(UnaryOperator<Point> transform, Point source, Point expected) {
        Point actual = source.copy();
        assertSame(actual, transform.apply(actual));
        assertEquals(expected, actual);
    }
}
