package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.common.ProjMath;
import org.datasyslab.proj4sedona.constants.Values;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.defs.BuiltInCRSProvider;

/**
 * Universal Transverse Mercator (UTM) projection implementation.
 * Mirrors: lib/projections/utm.js
 * 
 * <p>UTM is a global map projection system that divides the world into 60 zones,
 * each 6 degrees of longitude wide. It is based on the Transverse Mercator projection
 * with specific parameters for each zone.</p>
 * 
 * <p>Zone characteristics:</p>
 * <ul>
 *   <li>Central meridian: calculated from zone number</li>
 *   <li>Scale factor (k0): 0.9996</li>
 *   <li>False easting: 500,000 meters</li>
 *   <li>False northing: 0 (northern hemisphere) or 10,000,000 (southern hemisphere)</li>
 * </ul>
 * 
 * <p>PROJ string examples:</p>
 * <pre>
 * +proj=utm +zone=32 +datum=WGS84           // UTM zone 32N
 * +proj=utm +zone=56 +south +datum=WGS84    // UTM zone 56S (Sydney area)
 * </pre>
 * 
 * <p>This implementation delegates to {@link ExtendedTransverseMercator} for the
 * actual projection math, after setting up the UTM-specific parameters. With
 * {@code +approx}, this port intentionally keeps the traditional TM path selected by
 * that delegate. Current proj4js (commit 955bfd6) overwrites the approximate functions
 * after initialization and effectively ignores the flag for UTM. Honoring it matches
 * proj4js's own {@code +proj=tmerc +approx} expansion and PROJ more closely.</p>
 */
public class UTM implements Projection {

    private static final String[] NAMES = {
        "Universal Transverse Mercator System", 
        "Universal_Transverse_Mercator", 
        "utm"
    };

    /** Delegate to etmerc for actual projection calculations */
    private final ExtendedTransverseMercator etmerc = new ExtendedTransverseMercator();

    private boolean wgs84;
    private boolean south;

    @Override
    public String[] getNames() {
        return NAMES;
    }

    /**
     * Initialize the UTM projection.
     * 
     * <p>Sets up UTM-specific parameters based on the zone number:</p>
     * <ul>
     *   <li>lat0 = 0 (equator)</li>
     *   <li>long0 = (zone * 6 - 183)° (central meridian)</li>
     *   <li>k0 = 0.9996 (UTM scale factor)</li>
     *   <li>x0 = 500,000 m (false easting)</li>
     *   <li>y0 = 0 or 10,000,000 m (false northing for N/S hemisphere)</li>
     * </ul>
     * 
     * @param params Projection parameters (must include zone or long0)
     * @throws IllegalArgumentException if zone cannot be determined
     */
    @Override
    public void init(ProjectionParams params) {
        // Determine zone from explicit zone parameter or from longitude
        int zone = ProjMath.adjustZone(params.zone, params.getLong0());
        if (zone == 0) {
            throw new IllegalArgumentException("Unknown UTM zone");
        }

        // Set UTM-specific parameters
        // Keep an auto-derived zone on the public parameter object.  Serialization
        // happens after projection initialization, and without this assignment a
        // valid zone-less definition (for example +proj=utm +lon_0=9 +south) lost
        // both its zone and, historically, its hemisphere on PROJ-string export.
        params.zone = zone;
        params.lat0 = 0.0;
        params.long0 = ((6 * Math.abs(zone)) - 183) * Values.D2R;
        params.x0 = 500000.0;
        params.y0 = Boolean.TRUE.equals(params.utmSouth) ? 10000000.0 : 0.0;
        params.k0 = 0.9996;

        // Initialize the underlying etmerc projection
        etmerc.init(params);

        // Match the resolved definition, since a provider can override an EPSG code.
        south = Boolean.TRUE.equals(params.utmSouth);
        wgs84 = zone >= 1 && zone <= 60 && !etmerc.useApprox && params.hasWgs84Datum()
            && (params.toMeter == null || params.toMeter == 1) && !Boolean.TRUE.equals(params.over)
            && BuiltInCRSProvider.wgs84Utm(zone, south).equals(params.projStr);
    }

    /**
     * Forward projection: geographic (lon/lat in radians) to UTM (easting/northing in meters).
     */
    @Override
    public Point forward(Point p) {
        return etmerc.forward(p);
    }

    /**
     * Inverse projection: UTM (easting/northing in meters) to geographic (lon/lat in radians).
     */
    @Override
    public Point inverse(Point p) {
        return etmerc.inverse(p);
    }

    /** Whether this is a built-in WGS 84 UTM definition in metres. */
    public boolean isStandardWgs84() {
        return wgs84;
    }

    private static final double EDGE = 0.01 * Values.D2R;
    private static final double[] MERIDIAN = ProjMath.pjEnfn(Values.SRS_WGS84_ESQUARED);
    private static final double[] FOOTPOINT = footpointCoefficients();

    // Signed distance in radians to the nearest limit of the nominal zone.
    private double margin(double lon, double lat) {
        double longitude = 3 * Values.D2R - Math.abs(lon - etmerc.long0);
        double latitude = south ? Math.min(-lat, 80 * Values.D2R + lat)
                                : Math.min(lat, 84 * Values.D2R - lat);
        return Math.min(longitude, latitude);
    }

    // A hard switch can reverse the order of adjacent points at the edge.
    private static void blend(Point extended, double x, double y, double margin) {
        double weight = margin / EDGE;
        extended.x += weight * (x - extended.x);
        extended.y += weight * (y - extended.y);
    }

    /**
     * Project radians to metres in place. For standard WGS 84 zones use the traditional
     * TM series in the interior and transition to the extended projection at the edge.
     */
    public Point forwardInPlace(Point p) {
        double lon = p.x;
        double lat = p.y;
        double margin = margin(lon, lat);
        if (!wgs84 || margin <= 0) {
            return etmerc.forwardInPlace(p);
        }
        double sin = Math.sin(lat);
        double cos = Math.cos(lat);
        etmerc.forwardSeries(p, lon - etmerc.long0, sin, cos, sin / cos, MERIDIAN);
        if (margin < EDGE) {
            double x = p.x;
            double y = p.y;
            p.x = lon;
            p.y = lat;
            blend(etmerc.forwardExtended(p), x, y, margin);
        }
        return p;
    }

    // Snyder, Map Projections — A Working Manual, equations 3-24 and 3-26.
    // Evaluate the footpoint latitude with gatg instead of iterating at each point.
    private static double[] footpointCoefficients() {
        double bOverA = Math.sqrt(1 - Values.SRS_WGS84_ESQUARED);
        double n = (1 - bOverA) / (1 + bOverA);
        double n2 = n * n;
        return new double[] {
            n * (3.0 / 2 - 27.0 / 32 * n2),
            n2 * (21.0 / 16 - 55.0 / 32 * n2),
            151.0 / 96 * n * n2,
            1097.0 / 512 * n2 * n2
        };
    }

    /** Invert metres to radians in place, with the same zone limits as forwardInPlace. */
    public Point inverseInPlace(Point p) {
        double easting = p.x;
        double northing = p.y;
        double x = easting - etmerc.x0;
        double y = northing - etmerc.y0;
        // This rectangle encloses the nominal zone. Near the poles we must also
        // check the estimated longitude before accepting the traditional series.
        double distance = south ? -y : y;
        if (!wgs84 || Math.abs(x) > 335000 || distance < 0 || distance > (south ? 8890000 : 9330000)) {
            return etmerc.inverseInPlace(p);
        }
        double phi = ProjMath.gatg(FOOTPOINT, y / (etmerc.a * etmerc.k0 * MERIDIAN[0]));
        double sin = Math.sin(phi);
        double cos = Math.cos(phi);
        etmerc.inverseSeries(p, x / etmerc.a, phi, sin, cos, sin / cos);
        double margin = margin(p.x, p.y);
        if (margin < EDGE) {
            double lon = p.x;
            double lat = p.y;
            p.x = easting;
            p.y = northing;
            etmerc.inverseExtended(p);
            // Inside the angular error of the estimate, keep the full inverse.
            // In particular, never blend +180 and -180 at the antimeridian.
            if (margin > 1e-9 * Values.D2R) {
                blend(p, lon, lat, margin);
            }
        }
        return p;
    }
}
