package org.datasyslab.proj4sedona.transform;

import org.datasyslab.proj4sedona.constants.Values;
import org.datasyslab.proj4sedona.common.MeridianAxisResolver;
import org.datasyslab.proj4sedona.core.DatumParams;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.datum.DatumTransform;
import org.datasyslab.proj4sedona.datum.DatumUtils;
import org.datasyslab.proj4sedona.common.ProjMath;
import org.datasyslab.proj4sedona.projection.ProjectionParams;
import org.datasyslab.proj4sedona.projection.UTM;

/**
 * Core transformation pipeline between two coordinate reference systems.
 * Mirrors: lib/transform.js
 * 
 * <p>This class orchestrates the complete transformation process from a source
 * projection to a destination projection. The transformation pipeline consists
 * of the following steps:</p>
 * 
 * <ol>
 *   <li><b>Datum routing</b>: If source and destination use different datums
 *       (neither being WGS84), transform through WGS84 as an intermediate step</li>
 *   <li><b>Axis adjustment</b>: Handle non-standard axis orders (e.g., "neu" for northing-easting-up)</li>
 *   <li><b>Inverse projection</b>: Convert source coordinates to geographic (lon/lat in radians)</li>
 *   <li><b>Prime meridian adjustment</b>: Shift for non-Greenwich prime meridians</li>
 *   <li><b>Datum transformation</b>: Apply 3-param, 7-param, or grid shift transformation</li>
 *   <li><b>Forward projection</b>: Convert geographic coordinates to destination projection</li>
 *   <li><b>Unit conversion</b>: Apply any unit conversion factors</li>
 *   <li><b>Final axis adjustment</b>: Apply destination axis order</li>
 * </ol>
 * 
 * <p>Example usage:</p>
 * <pre>
 * Proj source = new Proj("+proj=longlat +datum=WGS84");
 * Proj dest = new Proj("+proj=utm +zone=32 +datum=WGS84");
 * Point p = new Point(9.0 * Values.D2R, 48.0 * Values.D2R);  // Munich in radians
 * Point result = Transform.transform(source, dest, p);
 * </pre>
 */
public final class Transform {

    /** Cached WGS84 projection for datum transformations through WGS84 */
    private static volatile Proj wgs84;

    private Transform() {
        // Utility class - prevent instantiation
    }

    /**
     * Get or create the cached WGS84 projection instance.
     * Uses double-checked locking for thread safety.
     */
    private static Proj getWgs84() {
        if (wgs84 == null) {
            synchronized (Transform.class) {
                if (wgs84 == null) {
                    wgs84 = new Proj("+proj=longlat +datum=WGS84");
                }
            }
        }
        return wgs84;
    }

    /**
     * Canonical geocentric identity: matches any registered alias of the Geocentric
     * projection (geocent/geocentric/Geocent/Geocentric), not just the raw "geocent"
     * spelling (mirrors proj4js, whose geocent init sets a canonical name).
     *
     * <p>This runs for every coordinate, so it compares without building a lower-case
     * copy of the name: a name read from WKT, such as "Transverse Mercator", would cost
     * a string per point.</p>
     */
    static boolean isGeocent(ProjectionParams params) {
        return isGeocentName(params.projName);
    }

    /** Whether a projection name is one of the Geocentric projection's, in any case. */
    static boolean isGeocentName(String projName) {
        return "geocent".equalsIgnoreCase(projName) || "geocentric".equalsIgnoreCase(projName);
    }

    /**
     * The array form of a transformed point for an input of the given number of components:
     * {@link Point#toArray()}, which leaves out a zero z, except that a two-component input
     * from a geocentric source stays two components.
     *
     * <p>From a geocentric source the transform keeps the height it computes, because
     * {@code (X, Y, 0)} is a position in the equatorial plane and not a missing height. A
     * caller who passed only X and Y still gets two components back, whatever that height
     * is, as from proj4js's array adapter: otherwise the shape of the result would depend on
     * whether the point happens to lie on the ellipsoid.</p>
     *
     * @param result the transformed point
     * @param inputComponents the length of the coordinate array that was transformed
     * @param source the CRS the input was in
     * @param dest the CRS of the result
     * @return the result as an array
     */
    public static double[] toArray(Point result, int inputComponents, Proj source, Proj dest) {
        if (inputComponents == 2
                && isGeocent(source.getParams()) && !isGeocent(dest.getParams())) {
            return new double[] {result.x, result.y};
        }
        return result.toArray();
    }

    /**
     * Whether two datums are the same datum: {@link DatumUtils#compareDatums} (type,
     * ellipsoid and shift parameters), and for grid-shift datums the same grid list and the
     * same Helmert fallback, which compareDatums does not look at. A registry NAD27 and an
     * explicit copy of its grid list on the bare ellipsoid differ: only the first falls
     * back to a Helmert where no grid applies.
     */
    private static boolean sameDatum(DatumParams a, DatumParams b) {
        if (!DatumUtils.compareDatums(a, b)) {
            return false;
        }
        if (a.getDatumType() != Values.PJD_GRIDSHIFT) {
            return true;
        }
        if (a.getNadgrids() == null || !a.getNadgrids().equals(b.getNadgrids())) {
            return false;
        }
        DatumParams fa = a.getGridFallback();
        DatumParams fb = b.getGridFallback();
        return fa == null ? fb == null : fb != null && DatumUtils.compareDatums(fa, fb);
    }

    /**
     * Check if transformation through WGS84 is needed for datum shift.
     * 
     * <p>This is required when both source and destination have datum shift
     * parameters but neither is WGS84. In this case, we must transform:
     * source → WGS84 → destination.</p>
     *
     * @param source Source projection parameters
     * @param dest Destination projection parameters
     * @return true if WGS84 intermediate transformation is needed
     */
    private static boolean checkNotWGS(ProjectionParams source, ProjectionParams dest) {
        DatumParams srcDatum = source.datum;
        DatumParams destDatum = dest.datum;

        // The same datum on both sides needs no datum step, as in PROJ. proj4js goes through
        // WGS84 here, which applies the datum's shift and then undoes it: harmless for a
        // datum without one, but with a Helmert (including a grid datum's fallback) the
        // round trip is not exact: 2e-9 degrees for NAD27, 1e-8 degrees (1 mm) for OSGB36.
        if (srcDatum != null && destDatum != null && sameDatum(srcDatum, destDatum)) {
            return false;
        }

        boolean sourceNeedsShift = srcDatum != null && 
            (srcDatum.getDatumType() == Values.PJD_3PARAM || 
             srcDatum.getDatumType() == Values.PJD_7PARAM || 
             srcDatum.getDatumType() == Values.PJD_GRIDSHIFT);

        boolean destNeedsShift = destDatum != null && 
            (destDatum.getDatumType() == Values.PJD_3PARAM || 
             destDatum.getDatumType() == Values.PJD_7PARAM || 
             destDatum.getDatumType() == Values.PJD_GRIDSHIFT);

        // Check if destination is WGS84-equivalent
        boolean destIsWGS84 = "WGS84".equalsIgnoreCase(dest.datumCode) || 
                              (destDatum != null && destDatum.isWgs84());

        // Check if source is WGS84-equivalent
        boolean sourceIsWGS84 = "WGS84".equalsIgnoreCase(source.datumCode) ||
                                (srcDatum != null && srcDatum.isWgs84());

        // If source needs shift and dest is not WGS84
        if (sourceNeedsShift && !destIsWGS84) {
            return true;
        }

        // If dest needs shift and source is not WGS84
        if (destNeedsShift && !sourceIsWGS84) {
            return true;
        }

        return false;
    }

    /**
     * Transform a point from source projection to destination projection.
     * 
     * <p>This is the main transformation method that handles the complete
     * pipeline including datum shifts, axis adjustments, and projection
     * forward/inverse operations.</p>
     *
     * @param source The source Proj object
     * @param dest The destination Proj object
     * @param point The point to transform (coordinates in source CRS units)
     * @param enforceAxis If true, apply axis order adjustments for non-ENU systems
     * @return The transformed point in destination CRS units, or null if transformation fails
     */
    public static Point transform(Proj source, Proj dest, Point point, boolean enforceAxis) {
        return transformOwned(source, dest, point.copy(), enforceAxis);
    }

    // Projectors may return a different point. Commit its coordinates only on success
    // and restore the input if a later step fails after modifying it.
    static Point transformInPlace(Proj source, Proj dest, Point point) {
        double x = point.x;
        double y = point.y;
        double z = point.z;
        double m = point.m;
        Point result = null;
        try {
            result = transformOwned(source, dest, point, false);
            return result == null ? null : point;
        } finally {
            if (result != point) {
                point.x = result == null ? x : result.x;
                point.y = result == null ? y : result.y;
                point.z = result == null ? z : result.z;
            }
            point.m = m;
        }
    }

    private static Point project(Proj proj, Point p, boolean inverse) {
        // Subclasses may override forward/inverse or return a different point.
        if (proj.getClass() == Proj.class && proj.getProjection().getClass() == UTM.class) {
            UTM utm = (UTM) proj.getProjection();
            // UTM.forward and inverse produce XYZ. Preserve that contract for downstream
            // projections. The converter restores the caller's measure at the API boundary.
            p.m = Double.NaN;
            return inverse ? utm.inverseInPlace(p) : utm.forwardInPlace(p);
        }
        return inverse ? proj.inverse(p) : proj.forward(p);
    }

    // Both callers supply a writable point. Only the non-mutating API needs a copy.
    private static Point transformOwned(Proj source, Proj dest, Point p, boolean enforceAxis) {
        double measure = p.m;

        // Validate input coordinates
        CheckSanity.check(p);

        ProjectionParams srcParams = source.getParams();
        ProjectionParams destParams = dest.getParams();
        // A zero z means a 2D input, except from a geocentric source: there Z = 0 is the
        // equatorial plane, and the geodetic height it converts to must be kept.
        boolean hasZ = p.z != 0 || isGeocent(srcParams);

        // Step 1: Handle datum shift through WGS84 if needed
        if (srcParams.datum != null && destParams.datum != null && 
            checkNotWGS(srcParams, destParams)) {
            Proj wgs84Proj = getWgs84();
            p = transform(source, wgs84Proj, p, enforceAxis);
            if (p == null) {
                return null;
            }
            source = wgs84Proj;
            srcParams = source.getParams();
        }

        // Step 2: Adjust for source axis order (e.g., "neu" to "enu").
        // Duplicate polar directions (nnu/ssu) are resolved from their retained
        // axis meridians; those direction tokens are geometry, not sign changes.
        if (enforceAxis) {
            String sourceAxis = axisForEnforcement(srcParams);
            if (sourceAxis == null) {
                return null;
            }
            if (!"enu".equals(sourceAxis)) {
                p = AdjustAxis.adjustAxisToEnu(sourceAxis, p, hasZ);
                if (p == null) {
                    return null;
                }
            }
        }

        // Step 3: Transform source coordinates to geodetic (lon/lat in radians)
        if ("longlat".equals(srcParams.projName)) {
            // Already in lon/lat, just convert degrees to radians
            p.x *= Values.D2R;
            p.y *= Values.D2R;
            p.m = measure;
        } else {
            // Apply unit conversion if needed
            if (srcParams.toMeter != null && srcParams.toMeter != 0 && srcParams.toMeter != 1) {
                // Geocentric CRSs carry the linear unit on all three axes (as in PROJ;
                // proj4js leaves z unscaled, producing mixed units).
                double zIn = isGeocent(srcParams)
                    ? p.z * srcParams.toMeter : p.z;
                p = new Point(p.x * srcParams.toMeter, p.y * srcParams.toMeter, zIn);
                p.m = measure;
            }
            // Inverse projection: projected → geodetic
            Point inverse = project(source, p, true);
            if (inverse == null) {
                return null;
            }
            // A custom inverse may reuse its own scratch point on the next call.
            // Keep subsequent mutations and the returned result on our working point.
            if (inverse != p) {
                p.x = inverse.x;
                p.y = inverse.y;
                p.z = inverse.z;
                p.m = inverse.m;
            }
        }

        // Step 4: Adjust for source prime meridian offset
        if (srcParams.fromGreenwich != null && srcParams.fromGreenwich != 0) {
            p.x += srcParams.fromGreenwich;
        }

        // Step 5: Datum transformation (geodetic source datum → geodetic dest datum)
        p = DatumTransform.transform(srcParams.datum, destParams.datum, p);
        if (p == null) {
            return null;
        }

        // Step 6: Adjust for destination prime meridian offset
        if (destParams.fromGreenwich != null && destParams.fromGreenwich != 0) {
            p = new Point(p.x - destParams.fromGreenwich, p.y, p.z);
            p.m = measure;
        }

        // Step 7: Transform geodetic to destination coordinates
        if ("longlat".equals(destParams.projName)) {
            // Wrap longitude into the range centered on longWrap, if requested
            // (+lon_wrap). Mirrors lib/transform.js (proj4js bad16a6 + 39e7abc).
            if (destParams.longWrap != null) {
                p.x = destParams.longWrap + ProjMath.adjustLon(p.x - destParams.longWrap);
            }
            // Convert radians to degrees
            p.x *= Values.R2D;
            p.y *= Values.R2D;
            p.m = measure;
        } else {
            // Forward projection: geodetic → projected
            p = project(dest, p, false);
            if (p == null) {
                return null;
            }
            // Apply inverse unit conversion if needed
            if (destParams.toMeter != null && destParams.toMeter != 0 && destParams.toMeter != 1) {
                // Geocentric CRSs carry the linear unit on all three axes (as in PROJ).
                double zOut = isGeocent(destParams)
                    ? p.z / destParams.toMeter : p.z;
                p = new Point(p.x / destParams.toMeter, p.y / destParams.toMeter, zOut);
            }
        }

        // Step 8: Adjust for destination axis order (e.g., "enu" to "neu")
        if (enforceAxis) {
            String destinationAxis = axisForEnforcement(destParams);
            if (destinationAxis == null) {
                return null;
            }
            if (!"enu".equals(destinationAxis)) {
                p = AdjustAxis.adjustAxisFromEnu(
                    destinationAxis, p, hasZ || isGeocent(destParams));
            }
        }

        // Reset z if it wasn't in the original input — except when the destination is
        // geocentric, where z is a computed coordinate even for 2D input (proj4js
        // 0ee1202).
        if (p != null && !hasZ && !isGeocent(destParams)) {
            p.z = 0;
        }

        return p;
    }

    /**
     * Return the ordinary ENU permutation used by the axis adjuster.
     *
     * <p>Most definitions use the compact PROJ axis string directly. Polar
     * coordinate systems with duplicate north/south directions require the
     * richer meridian metadata to distinguish easting from northing. Invalid or
     * drifted retained metadata returns {@code null} so enforcement fails
     * safely instead of silently duplicating or dropping a coordinate.</p>
     */
    private static String axisForEnforcement(ProjectionParams params) {
        if (!MeridianAxisResolver.requiresResolution(params)) {
            return params.axis != null ? params.axis : "enu";
        }
        MeridianAxisResolver.Resolution resolution =
            MeridianAxisResolver.resolve(params);
        return resolution.isValid()
            ? resolution.getConventionalAxis() : null;
    }

    /**
     * Transform a point without axis enforcement.
     * 
     * <p>Convenience overload that calls {@link #transform(Proj, Proj, Point, boolean)}
     * with enforceAxis=false.</p>
     *
     * @param source The source Proj object
     * @param dest The destination Proj object
     * @param point The point to transform
     * @return The transformed point, or null if transformation fails
     */
    public static Point transform(Proj source, Proj dest, Point point) {
        return transform(source, dest, point, false);
    }
}
