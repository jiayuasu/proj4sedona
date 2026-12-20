package org.datasyslab.proj4sedona.transform;

import org.datasyslab.proj4sedona.constants.Values;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.defs.BuiltInCRSProvider;
import org.datasyslab.proj4sedona.projection.Mercator;
import org.datasyslab.proj4sedona.projection.Projection;
import org.datasyslab.proj4sedona.projection.ProjectionParams;
import org.datasyslab.proj4sedona.projection.UTM;

/**
 * A converter between two coordinate systems.
 * Mirrors: lib/core.js Converter interface
 * 
 * Provides forward and inverse transformation methods.
 */
public class Converter {

    private final Proj from;
    private final Proj to;
    private final Projection direct;

    /**
     * Create a converter from source to destination projection.
     * 
     * @param from Source projection
     * @param to Destination projection
     */
    public Converter(Proj from, Proj to) {
        this.from = from;
        this.to = to;
        this.direct = directProjection(from, to);
    }

    // Inspect resolved definitions once per converter. A provider may redefine an EPSG
    // code, and a custom datum, prime meridian or linear unit needs the full pipeline.
    private static Projection directProjection(Proj from, Proj to) {
        Proj projected;
        if (isWgs84(from)) {
            projected = to;
        } else if (isWgs84(to)) {
            projected = from;
        } else {
            return null;
        }
        Projection projection = projected.getProjection();
        if (projection instanceof UTM && ((UTM) projection).isStandardWgs84()) {
            return projection;
        }
        ProjectionParams params = projected.getParams();
        if (projection instanceof Mercator && BuiltInCRSProvider.WEB_MERCATOR.equals(params.projStr)
                && params.datum.isNoDatum() && (params.toMeter == null || params.toMeter == 1)
                && (params.fromGreenwich == null || params.fromGreenwich == 0)) {
            return projection;
        }
        return null;
    }

    private static boolean isWgs84(Proj proj) {
        ProjectionParams params = proj.getParams();
        return "longlat".equals(params.projName) && params.longWrap == null && params.hasWgs84Datum()
            && (BuiltInCRSProvider.WGS84.equals(params.projStr)
                || "+proj=longlat +datum=WGS84".equals(params.projStr));
    }

    /**
     * Transform a caller-owned point from source to destination, preserving its measure.
     * The built-in WGS 84 to/from Web Mercator and WGS 84 UTM paths allocate no objects
     * per coordinate. UTM uses a bounded approximation inside its nominal zone and the
     * extended projection at and beyond the boundary. Other CRS pairs use the standard
     * pipeline, which may allocate intermediate objects. Use {@link #forward(Point)} for
     * the original non-mutating, full-precision behavior.
     *
     * @param point input and output coordinates
     * @return the same point on success, or null if the transformation failed
     */
    public Point forwardInPlace(Point point) {
        return transformInPlace(from, to, point);
    }

    /**
     * Transform a caller-owned point from destination to source with the same precision
     * and allocation behavior as {@link #forwardInPlace(Point)}.
     *
     * @param point input and output coordinates
     * @return the same point on success, or null if the transformation failed
     */
    public Point inverseInPlace(Point point) {
        return transformInPlace(to, from, point);
    }

    private Point transformInPlace(Proj source, Proj dest, Point p) {
        if (direct == null) {
            Point result = Transform.transform(source, dest, p, false);
            if (result == null) {
                return null;
            }
            p.x = result.x;
            p.y = result.y;
            p.z = result.z;
            return p;
        }
        CheckSanity.check(p);
        if (direct == dest.getProjection()) {
            double lon = p.x;
            double lat = p.y;
            p.x *= Values.D2R;
            p.y *= Values.D2R;
            if (direct instanceof UTM) {
                return ((UTM) direct).forwardInPlace(p);
            }
            if (direct.forward(p) == null) {
                p.x = lon;
                p.y = lat;
                return null;
            }
        } else {
            if (direct instanceof UTM) {
                ((UTM) direct).inverseInPlace(p);
            } else if (direct.inverse(p) == null) {
                return null;
            }
            p.x *= Values.R2D;
            p.y *= Values.R2D;
        }
        return p;
    }

    /**
     * Forward transformation: from source to destination.
     * 
     * @param point Input coordinates in source CRS
     * @return Output coordinates in destination CRS
     */
    public Point forward(Point point) {
        return forward(point, false);
    }

    /**
     * Forward transformation with axis enforcement.
     * 
     * @param point Input coordinates in source CRS
     * @param enforceAxis Whether to apply axis order corrections
     * @return Output coordinates in destination CRS
     */
    public Point forward(Point point, boolean enforceAxis) {
        Point result = Transform.transform(from, to, point, enforceAxis);
        // Preserve the input measure, like proj4js's transformer adapter copies
        // extra keys (m) back onto the output.
        if (result != null && !Double.isNaN(point.m)) {
            result.m = point.m;
        }
        return result;
    }

    /**
     * Forward transformation from array coordinates.
     *
     * <p>Like proj4js's array adapter, a point that cannot be transformed comes back as
     * {@code [NaN, NaN]}.</p>
     *
     * @param coords Array [x, y] or [x, y, z]
     * @return Transformed array, or {@code [NaN, NaN]} if the point cannot be transformed
     */
    public double[] forward(double[] coords) {
        Point p = new Point(coords);
        Point result = forward(p);
        return adaptArray(coords, result, from, to);
    }

    /**
     * Inverse transformation: from destination to source.
     * 
     * @param point Input coordinates in destination CRS
     * @return Output coordinates in source CRS
     */
    public Point inverse(Point point) {
        return inverse(point, false);
    }

    /**
     * Inverse transformation with axis enforcement.
     * 
     * @param point Input coordinates in destination CRS
     * @param enforceAxis Whether to apply axis order corrections
     * @return Output coordinates in source CRS
     */
    public Point inverse(Point point, boolean enforceAxis) {
        Point result = Transform.transform(to, from, point, enforceAxis);
        if (result != null && !Double.isNaN(point.m)) {
            result.m = point.m;
        }
        return result;
    }

    /**
     * Inverse transformation from array coordinates.
     *
     * <p>Like proj4js's array adapter, a point that cannot be transformed comes back as
     * {@code [NaN, NaN]}.</p>
     *
     * @param coords Array [x, y] or [x, y, z]
     * @return Transformed array, or {@code [NaN, NaN]} if the point cannot be transformed
     */
    public double[] inverse(double[] coords) {
        Point p = new Point(coords);
        Point result = inverse(p);
        return adaptArray(coords, result, to, from);
    }

    /**
     * Shape the array result like proj4js's transformer adapter (lib/core.js):
     * when either CRS is geocentric, a 3-component input keeps its third component
     * (the computed z), instead of Point.toArray() collapsing z == 0 to two
     * components. Also preserves the input measure (m) for 4-component input. A
     * 2-component input from a geocentric source stays 2 components (see
     * {@link Transform#toArray}).
     *
     * @param source the CRS the input is in: {@code from} going forward, {@code to} inverse
     * @param dest the CRS of the result
     */
    private double[] adaptArray(double[] coords, Point result, Proj source, Proj dest) {
        if (result == null) {
            return new double[]{Double.NaN, Double.NaN};
        }
        if (coords.length > 2 && (isGeocent(from) || isGeocent(to))) {
            if (coords.length > 3) {
                return new double[]{result.x, result.y, result.z, coords[3]};
            }
            return new double[]{result.x, result.y, result.z};
        }
        return Transform.toArray(result, coords.length, source, dest);
    }

    private static boolean isGeocent(Proj proj) {
        return Transform.isGeocent(proj.getParams());
    }

    /**
     * Get the source projection.
     */
    public Proj getFrom() {
        return from;
    }

    /**
     * Get the destination projection.
     */
    public Proj getTo() {
        return to;
    }
}
