package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.common.ProjMath;
import org.datasyslab.proj4sedona.core.Point;

import java.util.Locale;

/**
 * Krovak (oblique conformal conic) projection.
 * Mirrors: lib/projections/krovak.js
 *
 * <p>Used by the Czech and Slovak national grids, e.g. EPSG:5514 / EPSG:2065
 * (S-JTSK / Krovak). Krovak is always defined on the Bessel 1841 ellipsoid, so the
 * ellipsoid constants are fixed here as in proj4js.</p>
 *
 * <p>Following proj4js, the {@code czech} orientation flag is never set. The resulting
 * negative easting/northing coordinates are the north-orientated form used by
 * {@code +proj=krovak} and EPSG:5514. The traditional southing/westing form is represented
 * at the CRS level by {@code +axis=swu}, not by different projection math.</p>
 *
 * <p>The false easting and northing follow EPSG methods 9819 and 1041: they are added to
 * the westing and the southing, before the north-orientated sign flip, as PROJ and proj4js
 * do. The inverse is the exact inverse of the forward.</p>
 *
 * <p>{@code +proj=mod_krovak}, or the method names Krovak Modified and Krovak Modified
 * (North Orientated) (EPSG methods 1042 and 1043, used by the S-JTSK/05 grids EPSG:5515
 * and EPSG:5516), select the modified Krovak projection: the southing and westing are
 * corrected by a polynomial of the fourth degree that brings S-JTSK onto ETRS89, a few
 * centimetres over Czechia. As in PROJ and EPSG guidance note 7-2, the inverse evaluates
 * the polynomial at the corrected coordinates instead of solving for the uncorrected
 * ones, so it returns the forward's input to a few micrometres there.</p>
 *
 * <p>{@link #init(ProjectionParams)} writes the effective public projection parameters
 * back for serialization. Explicit nonzero latitude of centre, longitude of origin, and
 * scale are honored (defaults are filled only when needed), while the cone-axis angle and
 * pseudo-standard parallel are replaced with the fixed values used by runtime math.</p>
 */
public class Krovak implements Projection {

    /** Effective angular constants (radians) fixed by the proj4js implementation. */
    public static final double DEFAULT_LATITUDE_OF_PROJECTION_CENTRE = 0.863937979737193;
    public static final double DEFAULT_LONGITUDE_OF_ORIGIN =
        0.7417649320975901 - 0.308341501185665;
    public static final double CO_LATITUDE_OF_CONE_AXIS =
        2 * 0.785398163397448 - 1.04216856380474;
    public static final double LATITUDE_OF_PSEUDO_STANDARD_PARALLEL = 1.37008346281555;
    public static final double DEFAULT_SCALE_FACTOR = 0.9999;

    private static final String[] NAMES = {
        "Krovak", "Krovak Modified", "Krovak (North Orientated)",
        "Krovak Modified (North Orientated)", "krovak", "mod_krovak"
    };

    // The correction of the modified Krovak projection (S-JTSK/05): the origin of the
    // reduced coordinates and the coefficients of EPSG guidance note 7-2, as in PROJ's
    // krovak.cpp
    private static final double REDUCTION_SOUTHING = 1089000;
    private static final double REDUCTION_WESTING = 654000;
    private static final double C1 = 2.946529277E-02;
    private static final double C2 = 2.515965696E-02;
    private static final double C3 = 1.193845912E-07;
    private static final double C4 = -4.668270147E-07;
    private static final double C5 = 9.233980362E-12;
    private static final double C6 = 1.523735715E-12;
    private static final double C7 = 1.696780024E-18;
    private static final double C8 = 4.408314235E-18;
    private static final double C9 = -8.331083518E-24;
    private static final double C10 = -3.689471323E-24;

    private double a, e, e2, lat0, long0, k0, x0, y0;
    private boolean modified;
    private double s45, s0, alfa, k, n0, n, ro0, ad;
    // proj4js never sets the czech flag. Its false branch is the north-orientated
    // easting/northing form; a CRS with traditional southing/westing axes is handled by
    // the transform pipeline's +axis=swu adjustment. Kept to mirror upstream structure.
    private final boolean czech = false;
    private Boolean over;

    @Override
    public String[] getNames() { return NAMES; }

    /**
     * Whether the parameters describe the modified Krovak projection of S-JTSK/05: by the
     * PROJ name {@code mod_krovak}, or by a method name that starts with Krovak Modified.
     */
    public static boolean isModified(ProjectionParams params) {
        if (params.projName == null) {
            return false;
        }
        String name = ProjectionRegistry.getNormalizedProjName(params.projName)
            .toLowerCase(Locale.ROOT);
        return "mod_krovak".equals(name) || name.startsWith("krovak_modified");
    }

    /**
     * The correction to the southing of the modified projection, in metres.
     *
     * @param xr southing less its reduction, without the false northing
     * @param yr westing less its reduction, without the false easting
     */
    private static double southingCorrection(double xr, double yr) {
        double xr2 = xr * xr;
        double yr2 = yr * yr;
        return C1 + C3 * xr - C4 * yr - 2 * C6 * xr * yr + C5 * (xr2 - yr2)
            + C7 * xr * (xr2 - 3 * yr2) - C8 * yr * (3 * xr2 - yr2)
            + 4 * C9 * xr * yr * (xr2 - yr2)
            + C10 * (xr2 * xr2 + yr2 * yr2 - 6 * xr2 * yr2);
    }

    /** The correction to the westing of the modified projection, in metres. */
    private static double westingCorrection(double xr, double yr) {
        double xr2 = xr * xr;
        double yr2 = yr * yr;
        return C2 + C3 * yr + C4 * xr + 2 * C5 * xr * yr + C6 * (xr2 - yr2)
            + C8 * xr * (xr2 - 3 * yr2) + C7 * yr * (3 * xr2 - yr2)
            - 4 * C10 * xr * yr * (xr2 - yr2)
            + C9 * (xr2 * xr2 + yr2 * yr2 - 6 * xr2 * yr2);
    }

    @Override
    public void init(ProjectionParams params) {
        // Krovak is always on the Bessel 1841 ellipsoid.
        this.a = 6377397.155;
        this.e2 = 0.006674372230614;
        this.e = Math.sqrt(this.e2);

        this.lat0 = params.getLat0();
        if (this.lat0 == 0) {
            this.lat0 = DEFAULT_LATITUDE_OF_PROJECTION_CENTRE;
        }
        this.long0 = params.getLong0();
        if (this.long0 == 0) {
            this.long0 = DEFAULT_LONGITUDE_OF_ORIGIN;
        }
        // Persist effective public projection parameters for serialization. Explicit
        // nonzero lat0/long0/k0 remain intact; defaults are filled only when needed,
        // while alpha/lat1 are fixed by the runtime math. k0Specified still records
        // whether scale was input.
        params.lat0 = this.lat0;
        params.long0 = this.long0;
        this.k0 = resolveScaleFactor(params);
        params.alpha = CO_LATITUDE_OF_CONE_AXIS;
        params.lat1 = LATITUDE_OF_PSEUDO_STANDARD_PARALLEL;
        params.k0 = this.k0;
        // EPSG methods 9819 and 1041 add the false easting to the westing and the false
        // northing to the southing, so both are applied before the north-orientated sign
        // flip (PROJ and proj4js ba9071a do the same).
        this.x0 = params.x0;
        this.y0 = params.y0;
        this.over = params.over;
        this.modified = isModified(params);

        this.s45 = 0.785398163397448; // 45 degrees
        double fi0 = this.lat0;
        this.alfa = Math.sqrt(1 + (this.e2 * Math.pow(Math.cos(fi0), 4)) / (1 - this.e2));
        double u0 = Math.asin(Math.sin(fi0) / this.alfa);
        double g = Math.pow((1 + this.e * Math.sin(fi0)) / (1 - this.e * Math.sin(fi0)), this.alfa * this.e / 2);
        this.k = Math.tan(u0 / 2 + this.s45) / Math.pow(Math.tan(fi0 / 2 + this.s45), this.alfa) * g;
        this.n0 = this.a * Math.sqrt(1 - this.e2) / (1 - this.e2 * Math.pow(Math.sin(fi0), 2));
        this.s0 = LATITUDE_OF_PSEUDO_STANDARD_PARALLEL;
        this.n = Math.sin(this.s0);
        this.ro0 = this.k0 * this.n0 / Math.tan(this.s0);
        this.ad = CO_LATITUDE_OF_CONE_AXIS;
    }

    /** Resolve Krovak's projection-specific scale default, including direct callers. */
    public static double resolveScaleFactor(ProjectionParams params) {
        boolean scaleSupplied = params.k0Specified || params.k0 != 1.0;
        return !scaleSupplied || params.k0 == 0 || Double.isNaN(params.k0)
            ? DEFAULT_SCALE_FACTOR : params.k0;
    }

    @Override
    public Point forward(Point p) {
        double lat = p.y;
        double deltaLon = ProjMath.adjustLon(p.x - long0, over);

        double gfi = Math.pow((1 + e * Math.sin(lat)) / (1 - e * Math.sin(lat)), alfa * e / 2);
        double u = 2 * (Math.atan(k * Math.pow(Math.tan(lat / 2 + s45), alfa) / gfi) - s45);
        double deltav = -deltaLon * alfa;
        double s = Math.asin(Math.cos(ad) * Math.sin(u) + Math.sin(ad) * Math.cos(u) * Math.cos(deltav));
        double d = Math.asin(Math.cos(u) * Math.sin(deltav) / Math.cos(s));
        double eps = n * d;
        double ro = ro0 * Math.pow(Math.tan(s0 / 2 + s45), n) / Math.pow(Math.tan(s / 2 + s45), n);

        double southing = ro * Math.cos(eps);
        double westing = ro * Math.sin(eps);
        if (modified) {
            double xr = southing - REDUCTION_SOUTHING;
            double yr = westing - REDUCTION_WESTING;
            southing -= southingCorrection(xr, yr);
            westing -= westingCorrection(xr, yr);
        }

        // Southing and westing, each with its false origin
        double y = southing + y0;
        double x = westing + x0;

        if (!czech) {
            y *= -1;
            x *= -1;
        }
        return new Point(x, y, p.z);
    }

    @Override
    public Point inverse(Point p) {
        // Revert x, y to southing, westing, then remove the false origin (as proj4js does).
        double px = p.y;
        double py = p.x;
        if (!czech) {
            py *= -1;
            px *= -1;
        }
        px -= y0;
        py -= x0;
        if (modified) {
            double xr = px - REDUCTION_SOUTHING;
            double yr = py - REDUCTION_WESTING;
            px += southingCorrection(xr, yr);
            py += westingCorrection(xr, yr);
        }

        double ro = Math.sqrt(px * px + py * py);
        double eps = Math.atan2(py, px);
        double d = eps / Math.sin(s0);
        double s = 2 * (Math.atan(Math.pow(ro0 / ro, 1 / n) * Math.tan(s0 / 2 + s45)) - s45);
        double u = Math.asin(Math.cos(ad) * Math.sin(s) - Math.sin(ad) * Math.cos(s) * Math.cos(d));
        double deltav = Math.asin(Math.cos(s) * Math.sin(d) / Math.cos(u));
        double lon = long0 - deltav / alfa;

        double fi1 = u;
        double lat = 0;
        boolean ok = false;
        int iter = 0;
        do {
            lat = 2 * (Math.atan(Math.pow(k, -1 / alfa) * Math.pow(Math.tan(u / 2 + s45), 1 / alfa)
                * Math.pow((1 + e * Math.sin(fi1)) / (1 - e * Math.sin(fi1)), e / 2)) - s45);
            if (Math.abs(fi1 - lat) < 0.0000000001) {
                ok = true;
            }
            fi1 = lat;
            iter += 1;
        } while (!ok && iter < 15);
        if (iter >= 15) {
            return null;
        }

        return new Point(lon, lat, p.z);
    }
}
