package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.common.ProjMath;
import org.datasyslab.proj4sedona.constants.Values;
import org.datasyslab.proj4sedona.core.Point;

/**
 * Equidistant Cylindrical (Plate Carrée / Equirectangular) projection.
 * Mirrors: lib/projections/eqc.js
 * 
 * <p>A simple cylindrical projection where meridians and parallels are
 * equally spaced straight lines. Also known as Plate Carrée when lat_ts=0.</p>
 *
 * <p>On an ellipsoid this is EPSG method 1028: northings follow the meridian arc and
 * eastings are scaled by the prime vertical radius at the standard parallel, as in
 * proj4js (b43772f) and PROJ 9.8. On a sphere it reduces to EPSG method 1029. The
 * latitude difference from the origin is not wrapped (proj4js 2422c93), so a pole can
 * be more than 90 degrees away from {@code lat_0}.</p>
 */
public class EquidistantCylindrical implements Projection {

    private static final String[] NAMES = {
        "Equidistant_Cylindrical", "Plate_Carree", "eqc", "Equirectangular",
        "Equidistant_Cylindrical_Spherical", "Equidistant_Cylindrical_Ellipsoidal"
    };

    private double a, es, lat0, latTs, long0, x0, y0, rc, ml0;
    private double[] en;
    private boolean ellipsoidal;
    private Boolean over;

    @Override
    public String[] getNames() { return NAMES; }

    @Override
    public void init(ProjectionParams params) {
        this.a = params.a;
        this.lat0 = defaultToZero(params.lat0);
        this.latTs = resolveLatitudeOfTrueScale(params.latTs);
        this.long0 = defaultToZero(params.long0);
        this.x0 = defaultToZero(params.x0);
        this.y0 = defaultToZero(params.y0);
        this.over = params.over;
        this.rc = Math.cos(latTs);

        this.es = params.es;
        this.ellipsoidal = es != 0.0 && !Double.isNaN(es);
        if (ellipsoidal) {
            double sinphi1 = Math.sin(latTs);
            this.rc *= 1 / Math.sqrt(1 - es * sinphi1 * sinphi1);
            this.en = ProjMath.pjEnfn(es);
            this.ml0 = ProjMath.pjMlfn(lat0, Math.sin(lat0), Math.cos(lat0), en);
        }
    }

    /**
     * Resolve {@code +lat_ts} using JavaScript's {@code value || 0} semantics.
     * In particular, an omitted, zero, or NaN value selects Plate Carrée rather
     * than inheriting {@code +lat_0}.
     */
    public static double resolveLatitudeOfTrueScale(Double latTs) {
        return latTs == null ? 0.0 : defaultToZero(latTs);
    }

    private static double defaultToZero(Double value) {
        return value == null ? 0.0 : defaultToZero(value.doubleValue());
    }

    private static double defaultToZero(double value) {
        return value == 0.0 || Double.isNaN(value) ? 0.0 : value;
    }

    @Override
    public Point forward(Point p) {
        double lon = ProjMath.adjustLon(p.x - long0, over);
        double lat = p.y;
        double x = a * lon * rc + x0;
        double y = ellipsoidal
            ? a * (ProjMath.pjMlfn(lat, Math.sin(lat), Math.cos(lat), en) - ml0) + y0
            : a * (lat - lat0) + y0;
        return new Point(x, y, p.z);
    }

    @Override
    public Point inverse(Point p) {
        double x = p.x - x0;
        double y = p.y - y0;
        double lon = ProjMath.adjustLon(x / (a * rc) + long0, over);
        double lat = ellipsoidal
            ? ProjMath.pjInvMlfn(y / a + ml0, es, en)
            : lat0 + y / a;
        return new Point(lon, lat, p.z);
    }
}
