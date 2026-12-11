package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.common.ProjMath;
import org.datasyslab.proj4sedona.core.Point;

/**
 * Colombia Urban projection (col_urban), EPSG method 1052.
 * Mirrors: lib/projections/col_urban.js, which follows PROJ's col_urban.cpp
 *
 * <p>The projection of the urban grids of Colombia, such as EPSG:6247 (MAGNA-SIRGAS /
 * Bogota urban grid): a plane tangent to the ellipsoid raised to the mean height of the
 * city, the projection plane origin height. Esri calls the method IGAC_Plano_Cartesiano.
 * The formulas are those of IOGP Geomatics Guidance Note 7 part 2. They are for the few
 * tens of kilometres of a city, and the inverse is not the exact inverse of the forward:
 * it returns the forward's input to about 1e-8 degrees there, exactly as PROJ's does.</p>
 *
 * <p>The origin height is {@code +h_0} in a PROJ string and the projection plane origin
 * height in WKT and PROJJSON, in metres.</p>
 */
public class ColombiaUrban implements Projection {

    private static final String[] NAMES = {
        "Colombia Urban", "Colombia_Urban", "IGAC_Plano_Cartesiano", "col_urban"
    };

    private double a, es, h, lat0, long0, x0, y0;
    private double bigA, bigB, bigC, bigD, rho0;
    private Boolean over;

    @Override
    public String[] getNames() { return NAMES; }

    /**
     * The projection plane origin height in metres, 0 without one. A definition from a
     * PROJ string gives it as {@code +h_0} only: PROJ's col_urban does not read
     * {@code +h}. A WKT or PROJJSON definition gives it as a height parameter, and the
     * parsers hold every height as h.
     */
    public static double resolveOriginHeight(ProjectionParams params) {
        if (params.projStr == null && params.h != null) {
            return params.h;
        }
        return params.h0 != null ? params.h0 : 0.0;
    }

    @Override
    public void init(ProjectionParams params) {
        this.a = params.a;
        this.es = params.es;
        this.h = resolveOriginHeight(params);
        this.lat0 = params.getLat0();
        this.long0 = params.getLong0();
        this.x0 = params.x0;
        this.y0 = params.y0;
        this.over = params.over;

        double h0 = h / a;
        double sinphi0 = Math.sin(lat0);
        double nu0 = 1 / Math.sqrt(1 - es * sinphi0 * sinphi0);
        bigA = 1 + h0 / nu0;
        rho0 = (1 - es) / Math.pow(1 - es * sinphi0 * sinphi0, 1.5);
        bigB = Math.tan(lat0) / (2 * rho0 * nu0);
        bigC = 1 + h0;
        bigD = rho0 * (1 + h0 / (1 - es));
    }

    @Override
    public Point forward(Point p) {
        double lam = ProjMath.adjustLon(p.x - long0, over);
        double phi = p.y;

        double sinphi = Math.sin(phi);
        double nu = 1 / Math.sqrt(1 - es * sinphi * sinphi);
        double lamNuCosphi = lam * nu * Math.cos(phi);
        double sinphim = Math.sin(0.5 * (phi + lat0));
        double rhom = (1 - es) / Math.pow(1 - es * sinphim * sinphim, 1.5);
        double g = 1 + h / (a * rhom);

        double x = a * bigA * lamNuCosphi + x0;
        double y = a * g * rho0 * ((phi - lat0) + bigB * lamNuCosphi * lamNuCosphi) + y0;
        return new Point(x, y, p.z);
    }

    @Override
    public Point inverse(Point p) {
        double x = (p.x - x0) / a;
        double y = (p.y - y0) / a;

        double phi = lat0 + y / bigD - bigB * (x / bigC) * (x / bigC);
        double sinphi = Math.sin(phi);
        double nu = 1 / Math.sqrt(1 - es * sinphi * sinphi);
        double lam = x / (bigC * nu * Math.cos(phi));

        return new Point(ProjMath.adjustLon(lam + long0, over), phi, p.z);
    }
}
