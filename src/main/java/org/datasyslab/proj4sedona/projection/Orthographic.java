package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.common.ProjMath;
import org.datasyslab.proj4sedona.constants.Values;
import org.datasyslab.proj4sedona.core.Point;

/**
 * Orthographic projection (ortho).
 * Mirrors: lib/projections/ortho.js
 *
 * <p>Azimuthal projection giving the view of the globe from infinite distance; only the
 * near hemisphere is visible. Points on the far hemisphere are unprojectable (null).</p>
 *
 * <p>On an ellipsoid this is the ellipsoidal form of EPSG guidance note 7-2 (method 9840),
 * as in PROJ and proj4js 4fc965e; it reduces to the spherical form when the eccentricity is
 * 0. {@code +alpha} rotates the grid about the projection centre and {@code +k_0} scales
 * it, which together make EPSG method 1130, Local Orthographic. The ellipsoidal inverse is
 * closed-form in the polar and equatorial aspects and a Newton iteration in the oblique
 * one; it returns null outside the projected disc or when the iteration does not
 * converge.</p>
 */
public class Orthographic implements Projection {

    // "Orthographic" is the EPSG and Esri name of method 9840, "Local_Orthographic" that of
    // method 1130
    private static final String[] NAMES = {"ortho", "Orthographic", "Local_Orthographic"};

    private static final int N_POLE = 1;
    private static final int S_POLE = 2;
    private static final int EQUIT = 3;
    private static final int OBLIQ = 4;

    private static final int MAX_INVERSE_ITERATIONS = 20;

    private double a, b, es, lat0, long0, x0, y0, k0;
    private double sinP14, cosP14, sinAlpha, cosAlpha;
    private double nu0, yShift, yScale;
    private int mode;
    private Boolean over;

    @Override
    public String[] getNames() { return NAMES; }

    /**
     * The rotation of the grid, with JavaScript's {@code alpha || 0}: an omitted, zero or
     * NaN azimuth is no rotation.
     */
    public static double resolveAzimuth(ProjectionParams params) {
        return params.alpha == null || Double.isNaN(params.alpha) ? 0.0 : params.alpha;
    }

    /** Whether the parameters need EPSG method 1130: a rotated or scaled grid. */
    public static boolean isLocal(ProjectionParams params) {
        return resolveAzimuth(params) != 0.0 || params.getK0OrDefault(1.0) != 1.0;
    }

    @Override
    public void init(ProjectionParams params) {
        this.a = params.a;
        this.b = params.b;
        this.es = params.es;
        this.lat0 = params.getLat0();
        this.long0 = params.getLong0();
        this.x0 = params.x0;
        this.y0 = params.y0;
        this.k0 = params.getK0OrDefault(1.0);
        this.over = params.over;

        this.sinP14 = Math.sin(lat0);
        this.cosP14 = Math.cos(lat0);
        double alpha = resolveAzimuth(params);
        this.sinAlpha = Math.sin(alpha);
        this.cosAlpha = Math.cos(alpha);

        if (Math.abs(Math.abs(lat0) - Values.HALF_PI) <= Values.EPSLN) {
            this.mode = lat0 < 0 ? S_POLE : N_POLE;
        } else if (Math.abs(lat0) > Values.EPSLN) {
            this.mode = OBLIQ;
        } else {
            this.mode = EQUIT;
        }

        this.nu0 = 1 / Math.sqrt(1 - es * sinP14 * sinP14);
        this.yShift = es * nu0 * sinP14 * cosP14;
        this.yScale = 1 / Math.sqrt(1 - es * cosP14 * cosP14);
    }

    @Override
    public Point forward(Point p) {
        double lat = p.y;
        double dlon = ProjMath.adjustLon(p.x - long0, over);
        double sinphi = Math.sin(lat);
        double cosphi = Math.cos(lat);
        double coslon = Math.cos(dlon);
        double g = sinP14 * sinphi + cosP14 * cosphi * coslon;

        if (g > 0 || Math.abs(g) <= Values.EPSLN) {
            double ak = a * k0;
            // EPSG guidance note 7-2, Orthographic (the spherical form when es is 0)
            double nu = 1 / Math.sqrt(1 - es * sinphi * sinphi);
            double xp = ak * nu * cosphi * Math.sin(dlon);
            double yp = ak * (nu * (sinphi * cosP14 - cosphi * sinP14 * coslon)
                + es * (nu0 * sinP14 - nu * sinphi) * cosP14);
            return new Point(
                x0 + cosAlpha * xp - sinAlpha * yp,
                y0 + sinAlpha * xp + cosAlpha * yp,
                p.z);
        }
        // Far hemisphere: unprojectable.
        return null;
    }

    @Override
    public Point inverse(Point p) {
        // Remove the false origin, then the rotation and the scale
        double xf = p.x - x0;
        double yf = p.y - y0;
        double x = (cosAlpha * xf + sinAlpha * yf) / k0;
        double y = (-sinAlpha * xf + cosAlpha * yf) / k0;

        if (es != 0) {
            return ellipsoidalInverse(x / a, y / a, p.z);
        }

        double rh = Math.sqrt(x * x + y * y);
        double z = ProjMath.asinz(rh / a);
        double sinz = Math.sin(z);
        double cosz = Math.cos(z);

        double lon = long0;
        if (Math.abs(rh) <= Values.EPSLN) {
            return new Point(lon, lat0, p.z);
        }
        double lat = ProjMath.asinz(cosz * sinP14 + (y * sinz * cosP14) / rh);
        double con = Math.abs(lat0) - Values.HALF_PI;
        if (Math.abs(con) <= Values.EPSLN) {
            if (lat0 >= 0) {
                lon = ProjMath.adjustLon(long0 + Math.atan2(x, -y), over);
            } else {
                lon = ProjMath.adjustLon(long0 - Math.atan2(-x, y), over);
            }
            return new Point(lon, lat, p.z);
        }
        lon = ProjMath.adjustLon(long0 + Math.atan2(x * sinz, rh * cosP14 * cosz - y * sinP14 * sinz), over);
        return new Point(lon, lat, p.z);
    }

    /**
     * The ellipsoidal inverse.
     *
     * @param xf easting from the centre on a unit semi-major axis, unrotated and unscaled
     * @param yf northing from the centre, likewise
     * @param z the height to carry through
     * @return the geographic point, or null outside the disc or without convergence
     */
    private Point ellipsoidalInverse(double xf, double yf, double z) {
        double lon;
        double lat;
        if (mode == N_POLE || mode == S_POLE) {
            double rh2 = xf * xf + yf * yf;
            if (rh2 >= 1 - 1e-15) {
                if (rh2 - 1 > Values.EPSLN) {
                    return null;
                }
                lat = 0;
            } else {
                lat = Math.acos(Math.sqrt(rh2 * (1 - es) / (1 - es * rh2)))
                    * (mode == N_POLE ? 1 : -1);
            }
            lon = Math.atan2(xf, yf * (mode == N_POLE ? -1 : 1));
        } else if (mode == EQUIT) {
            double yr = yf * a / b;
            if (xf * xf + yr * yr > 1 + 1e-11) {
                return null;
            }
            double con = (1 - es) / yf;
            double sinphi2 = yf == 0 ? 0 : 1 / (con * con + es);
            if (sinphi2 > 1 - 1e-11) {
                lat = Values.HALF_PI * (yf > 0 ? 1 : -1);
                lon = 0;
            } else {
                lat = Math.asin(Math.sqrt(sinphi2)) * (yf > 0 ? 1 : -1);
                double sinlam = xf * Math.sqrt((1 - es * sinphi2) / (1 - sinphi2));
                lon = Math.abs(sinlam) - 1 > -1e-15
                    ? Values.HALF_PI * (xf > 0 ? 1 : -1) : Math.asin(sinlam);
            }
        } else {
            double yr = (yf - yShift) / yScale;
            double rh2 = xf * xf + yr * yr;
            if (rh2 > 1 + 1e-11) {
                return null;
            }
            double rh = Math.sqrt(rh2);
            // The spherical solution as the initial guess, then Newton iteration (EPSG
            // guidance note 7-2). The guess uses xf and yr, which no longer carry alpha
            // and k.
            if (rh <= Values.EPSLN) {
                lat = lat0;
                lon = 0;
            } else {
                double sinz = Math.min(rh, 1);
                double cosz = Math.sqrt(1 - sinz * sinz);
                double sinphi = cosz * sinP14 + yr * sinz * cosP14 / rh;
                lat = ProjMath.asinz(sinphi);
                lon = Math.atan2(xf * sinz * cosP14, (cosz - sinP14 * sinphi) * rh);
            }
            int i;
            for (i = 0; i < MAX_INVERSE_ITERATIONS; i++) {
                double sinphi = Math.sin(lat);
                double cosphi = Math.cos(lat);
                double sinlam = Math.sin(lon);
                double coslam = Math.cos(lon);
                double con = 1 - es * sinphi * sinphi;
                double nu = 1 / Math.sqrt(con);
                double rho = (1 - es) * nu / con;
                double j11 = -rho * sinphi * sinlam;
                double j12 = nu * cosphi * coslam;
                double j21 = rho * (cosphi * cosP14 + sinphi * sinP14 * coslam);
                double j22 = nu * sinP14 * cosphi * sinlam;
                double det = j11 * j22 - j12 * j21;
                double dx = xf - nu * cosphi * sinlam;
                double dy = yf - (nu * (sinphi * cosP14 - cosphi * sinP14 * coslam)
                    + es * (nu0 * sinP14 - nu * sinphi) * cosP14);
                // Stop when the current estimate already matches xf/yf. Near the horizon
                // det is close to 0, so even this tiny residual can give steps that stay
                // above 1e-12.
                if (Math.abs(dx) < 1e-15 && Math.abs(dy) < 1e-15) {
                    break;
                }
                double dphi = (j22 * dx - j12 * dy) / det;
                double dlam = (-j21 * dx + j11 * dy) / det;
                lat += dphi;
                if (lat > Values.HALF_PI) {
                    lat = Values.HALF_PI - (lat - Values.HALF_PI);
                    lon = ProjMath.adjustLon(lon + Math.PI);
                } else if (lat < -Values.HALF_PI) {
                    lat = -Values.HALF_PI + (-Values.HALF_PI - lat);
                    lon = ProjMath.adjustLon(lon + Math.PI);
                }
                lon += dlam;
                if (Math.abs(dphi) < 1e-12 && Math.abs(dlam) < 1e-12) {
                    break;
                }
            }
            if (i == MAX_INVERSE_ITERATIONS) {
                return null;
            }
        }
        return new Point(ProjMath.adjustLon(lon + long0, over), lat, z);
    }
}
