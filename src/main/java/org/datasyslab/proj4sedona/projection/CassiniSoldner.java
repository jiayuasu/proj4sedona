package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.common.ProjMath;
import org.datasyslab.proj4sedona.constants.Values;
import org.datasyslab.proj4sedona.core.Point;

/**
 * Cassini-Soldner projection (cass).
 * Mirrors: lib/projections/cass.js
 *
 * <p>A transverse cylindrical projection, true to scale along the central meridian
 * and lines perpendicular to it. Used by a number of older national and cadastral
 * grids, e.g. EPSG:2066 (Mount Dillon / Tobago Grid).</p>
 *
 * <p>The ellipsoidal form follows PROJ's cass.cpp, as proj4js does since c0fe44f: the
 * forward is the usual series, and the inverse refines the series inverse with a Newton
 * iteration on the forward, so the two agree far from the central meridian as well. An
 * inverse that does not converge returns null.</p>
 *
 * <p>{@code +hyperbolic}, or the method name Hyperbolic Cassini-Soldner (EPSG method 9833,
 * used by EPSG:3139 Vanua Levu Grid), selects the hyperbolic variant, which reduces the
 * northing by y^3 / (6 rho nu).</p>
 */
public class CassiniSoldner implements Projection {

    private static final String[] NAMES = {
        "Cassini", "Cassini_Soldner", "cass", "Hyperbolic_Cassini_Soldner"
    };

    /** The normalized, lower-case method name that selects the hyperbolic variant. */
    private static final String HYPERBOLIC_NAME = "hyperbolic_cassini_soldner";

    private static final int MAX_INVERSE_ITERATIONS = 15;

    private double a, es, lat0, long0, x0, y0, m0;
    private double[] en;
    private boolean sphere;
    private boolean hyperbolic;
    private Boolean over;

    @Override
    public String[] getNames() { return NAMES; }

    /**
     * Whether the parameters describe the hyperbolic variant: by the {@code +hyperbolic}
     * flag, or by the method name of a WKT or PROJJSON definition.
     */
    public static boolean isHyperbolic(ProjectionParams params) {
        if (Boolean.TRUE.equals(params.hyperbolic)) {
            return true;
        }
        return params.projName != null && HYPERBOLIC_NAME.equals(
            ProjectionRegistry.getNormalizedProjName(params.projName).toLowerCase());
    }

    @Override
    public void init(ProjectionParams params) {
        this.a = params.a;
        this.es = params.es;
        this.lat0 = params.getLat0();
        this.long0 = params.getLong0();
        this.x0 = params.x0;
        this.y0 = params.y0;
        this.sphere = params.sphere;
        this.over = params.over;
        this.hyperbolic = isHyperbolic(params);

        if (!sphere) {
            this.en = ProjMath.pjEnfn(es);
            this.m0 = ProjMath.pjMlfn(lat0, Math.sin(lat0), Math.cos(lat0), en);
        }
    }

    /**
     * Ellipsoidal forward on a unit semi-major axis, as in PROJ's cass.cpp.
     *
     * @param lam longitude relative to the central meridian
     * @param phi latitude
     * @param xy receives x and y
     */
    private void ellipsoidalForward(double lam, double phi, double[] xy) {
        double sinphi = Math.sin(phi);
        double cosphi = Math.cos(phi);
        double m = ProjMath.pjMlfn(phi, sinphi, cosphi, en);
        double nu = 1 / Math.sqrt(1 - es * sinphi * sinphi);
        double tanphi = Math.tan(phi);
        double t = tanphi * tanphi;
        double aa = lam * cosphi;
        double c = es * cosphi * cosphi / (1 - es);
        double a2 = aa * aa;

        double x = nu * aa * (1 - a2 * t * (1.0 / 6 + (8 - t + 8 * c) * a2 / 120));
        double y = m - m0 + nu * tanphi * a2 * (0.5 + (5 - t + 6 * c) * a2 / 24);
        if (hyperbolic) {
            double rho = nu * nu * nu * (1 - es);
            y -= y * y * y / (6 * rho * nu);
        }
        xy[0] = x;
        xy[1] = y;
    }

    /**
     * Refines an approximate inverse with Newton-Raphson on a numerical Jacobian of the
     * forward, as PROJ's pj_generic_inverse_2d (src/generic_inverse.cpp).
     *
     * @param x target x on a unit semi-major axis
     * @param y target y on a unit semi-major axis
     * @param lam initial longitude
     * @param phi initial latitude
     * @return longitude and latitude, or null if the iterations do not converge
     */
    private double[] genericInverse(double x, double y, double lam, double phi) {
        double derivLamX = 0;
        double derivLamY = 0;
        double derivPhiX = 0;
        double derivPhiY = 0;
        double[] approx = new double[2];
        double[] shifted = new double[2];
        for (int i = 0; i < MAX_INVERSE_ITERATIONS; i++) {
            ellipsoidalForward(lam, phi, approx);
            double deltaX = approx[0] - x;
            double deltaY = approx[1] - y;
            if (Math.abs(deltaX) < 1e-12 && Math.abs(deltaY) < 1e-12) {
                return new double[] {lam, phi};
            }

            if (i == 0 || Math.abs(deltaX) > 1e-6 || Math.abs(deltaY) > 1e-6) {
                double dLam = lam > 0 ? -1e-6 : 1e-6;
                ellipsoidalForward(lam + dLam, phi, shifted);
                double derivXLam = (shifted[0] - approx[0]) / dLam;
                double derivYLam = (shifted[1] - approx[1]) / dLam;

                double dPhi = phi > 0 ? -1e-6 : 1e-6;
                ellipsoidalForward(lam, phi + dPhi, shifted);
                double derivXPhi = (shifted[0] - approx[0]) / dPhi;
                double derivYPhi = (shifted[1] - approx[1]) / dPhi;

                double det = derivXLam * derivYPhi - derivXPhi * derivYLam;
                if (det != 0) {
                    derivLamX = derivYPhi / det;
                    derivLamY = -derivXPhi / det;
                    derivPhiX = -derivYLam / det;
                    derivPhiY = derivXLam / det;
                }
            }

            lam -= Math.max(Math.min(deltaX * derivLamX + deltaY * derivLamY, 0.3), -0.3);
            lam = Math.max(Math.min(lam, Math.PI), -Math.PI);
            phi -= Math.max(Math.min(deltaX * derivPhiX + deltaY * derivPhiY, 0.3), -0.3);
            phi = Math.max(Math.min(phi, Values.HALF_PI), -Values.HALF_PI);
        }
        return null;
    }

    @Override
    public Point forward(Point p) {
        double lam = ProjMath.adjustLon(p.x - long0, over);
        double phi = p.y;
        double x, y;

        if (sphere) {
            x = a * Math.asin(Math.cos(phi) * Math.sin(lam));
            y = a * (Math.atan2(Math.tan(phi), Math.cos(lam)) - lat0);
        } else {
            double[] xy = new double[2];
            ellipsoidalForward(lam, phi, xy);
            x = a * xy[0];
            y = a * xy[1];
        }

        return new Point(x + x0, y + y0, p.z);
    }

    @Override
    public Point inverse(Point p) {
        double x = (p.x - x0) / a;
        double y = (p.y - y0) / a;
        double phi, lam;

        if (sphere) {
            double dd = y + lat0;
            phi = Math.asin(Math.sin(dd) * Math.cos(x));
            lam = Math.atan2(Math.tan(x), Math.cos(dd));
        } else {
            double phi1 = ProjMath.pjInvMlfn(m0 + y, es, en);
            if (Math.abs(Math.abs(phi1) - Values.HALF_PI) <= Values.EPSLN) {
                double yPole = (y < 0) ? -Values.HALF_PI : Values.HALF_PI;
                return new Point(long0, yPole, p.z);
            }
            double tanphi1 = Math.tan(phi1);
            double t1 = tanphi1 * tanphi1;
            double sinphi1 = Math.sin(phi1);
            double nu1 = 1 / Math.sqrt(1 - es * sinphi1 * sinphi1);
            double rho1 = nu1 * nu1 * nu1 * (1 - es);
            double d = x / nu1;
            double d2 = d * d;
            phi = phi1 - (nu1 * tanphi1 / rho1) * d2 * (0.5 - (1 + 3 * t1) * d2 / 24);
            lam = d * (1 - t1 * d2 * (1.0 / 3 - (1 + 3 * t1) * d2 / 15)) / Math.cos(phi1);

            double[] refined = genericInverse(x, y, lam, phi);
            if (refined == null) {
                return null;
            }
            lam = refined[0];
            phi = refined[1];
        }

        return new Point(ProjMath.adjustLon(lam + long0, over),
            sphere ? ProjMath.adjustLat(phi) : phi, p.z);
    }
}
