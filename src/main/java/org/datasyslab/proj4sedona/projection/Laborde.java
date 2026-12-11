package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.common.ProjMath;
import org.datasyslab.proj4sedona.constants.Values;
import org.datasyslab.proj4sedona.core.Point;

/**
 * Laborde projection (labrd), the Laborde Oblique Mercator of EPSG method 9813.
 * Mirrors: lib/projections/labrd.js, which follows PROJ's labrd.cpp
 *
 * <p>The oblique conformal projection of the Laborde Grid of Madagascar: EPSG:8441
 * (Tananarive / Laborde Grid) and EPSG:29701 (the same grid from the Paris meridian).
 * The ellipsoid is mapped to a Gauss sphere, the sphere is projected with a transverse
 * Mercator series, and the plane is then rotated by a cubic conformal polynomial whose
 * coefficients depend on the azimuth of the central line. Both directions are truncated
 * series, so the inverse returns the forward's input to about 1e-7 degrees over
 * Madagascar and not exactly.</p>
 *
 * <p>The azimuth is {@code +azi} in a PROJ string and the azimuth at the projection
 * centre in WKT and PROJJSON. A PROJ string's {@code +alpha} is not an azimuth here: PROJ's
 * labrd does not read it, where proj4js does. The latitude of the projection centre must
 * not be 0.</p>
 */
public class Laborde implements Projection {

    private static final String[] NAMES = {"Laborde_Oblique_Mercator", "labrd"};

    private static final int MAX_ITERATIONS = 20;

    private double a, e, es, k0, lat0, long0, x0, y0;
    private double kRg, p0s, bigA, bigC, ca, cb, cc, cd;
    private Boolean over;

    @Override
    public String[] getNames() { return NAMES; }

    /**
     * The azimuth of the central line at the projection centre, in radians, 0 without one.
     * A definition from a PROJ string gives it as {@code +azi} only. A WKT or PROJJSON
     * definition gives it as its azimuth, which the parsers hold as alpha.
     */
    public static double resolveAzimuth(ProjectionParams params) {
        if (params.projStr == null && params.alpha != null) {
            return params.alpha;
        }
        return params.azi != null ? params.azi : 0.0;
    }

    @Override
    public void init(ProjectionParams params) {
        this.lat0 = params.getLat0();
        if (lat0 == 0) {
            throw new IllegalArgumentException(
                "Invalid value for lat_0: lat_0 should be different from 0");
        }
        this.a = params.a;
        this.e = params.e;
        this.es = params.es;
        this.k0 = params.getK0OrDefault(1.0);
        this.long0 = params.getLong0();
        this.x0 = params.x0;
        this.y0 = params.y0;
        this.over = params.over;

        double az = resolveAzimuth(params);
        double sinp = Math.sin(lat0);
        double t = 1 - es * sinp * sinp;
        double n = 1 / Math.sqrt(t);
        double r = (1 - es) * n / t;
        kRg = k0 * Math.sqrt(n * r);
        p0s = Math.atan(Math.sqrt(r / n) * Math.tan(lat0));
        bigA = sinp / Math.sin(p0s);
        t = e * sinp;
        bigC = 0.5 * e * bigA * Math.log((1 + t) / (1 - t))
            - bigA * Math.log(Math.tan(Values.FORTPI + 0.5 * lat0))
            + Math.log(Math.tan(Values.FORTPI + 0.5 * p0s));
        t = az + az;
        cb = 1 / (12 * kRg * kRg);
        ca = (1 - Math.cos(t)) * cb;
        cb *= Math.sin(t);
        cc = 3 * (ca * ca - cb * cb);
        cd = 6 * ca * cb;
    }

    @Override
    public Point forward(Point p) {
        double lam = ProjMath.adjustLon(p.x - long0, over);
        double phi = p.y;

        double v1 = bigA * Math.log(Math.tan(Values.FORTPI + 0.5 * phi));
        double t = e * Math.sin(phi);
        double v2 = 0.5 * e * bigA * Math.log((1 + t) / (1 - t));
        double ps = 2 * (Math.atan(Math.exp(v1 - v2 + bigC)) - Values.FORTPI);
        double i1 = ps - p0s;
        double cosps = Math.cos(ps);
        double cosps2 = cosps * cosps;
        double sinps = Math.sin(ps);
        double sinps2 = sinps * sinps;
        double i4 = bigA * cosps;
        double i2 = 0.5 * bigA * i4 * sinps;
        double i3 = i2 * bigA * bigA * (5 * cosps2 - sinps2) / 12;
        double i6 = i4 * bigA * bigA;
        double i5 = i6 * (cosps2 - sinps2) / 6;
        i6 *= bigA * bigA * (5 * cosps2 * cosps2 + sinps2 * (sinps2 - 18 * cosps2)) / 120;
        t = lam * lam;
        double x = kRg * lam * (i4 + t * (i5 + t * i6));
        double y = kRg * (i1 + t * (i2 + t * i3));
        double x2 = x * x;
        double y2 = y * y;
        v1 = 3 * x * y2 - x * x2;
        v2 = y * y2 - 3 * x2 * y;
        x += ca * v1 + cb * v2;
        y += ca * v2 - cb * v1;

        return new Point(a * x + x0, a * y + y0, p.z);
    }

    @Override
    public Point inverse(Point p) {
        double x = (p.x - x0) / a;
        double y = (p.y - y0) / a;

        double x2 = x * x;
        double y2 = y * y;
        double v1 = 3 * x * y2 - x * x2;
        double v2 = y * y2 - 3 * x2 * y;
        double v3 = x * (5 * y2 * y2 + x2 * (-10 * y2 + x2));
        double v4 = y * (5 * x2 * x2 + y2 * (-10 * x2 + y2));
        x += -ca * v1 - cb * v2 + cc * v3 + cd * v4;
        y += cb * v1 - ca * v2 - cd * v3 + cc * v4;
        double ps = p0s + y / kRg;
        double pe = ps + lat0 - p0s;

        double t;
        for (int i = MAX_ITERATIONS; i > 0; i--) {
            v1 = bigA * Math.log(Math.tan(Values.FORTPI + 0.5 * pe));
            double tpe = e * Math.sin(pe);
            v2 = 0.5 * e * bigA * Math.log((1 + tpe) / (1 - tpe));
            t = ps - 2 * (Math.atan(Math.exp(v1 - v2 + bigC)) - Values.FORTPI);
            pe += t;
            if (Math.abs(t) < Values.EPSLN) {
                break;
            }
        }

        t = e * Math.sin(pe);
        t = 1 - t * t;
        double re = (1 - es) / (t * Math.sqrt(t));
        t = Math.tan(ps);
        double t2 = t * t;
        double s = kRg * kRg;
        double d = re * k0 * kRg;
        double i7 = t / (2 * d);
        double i8 = t * (5 + 3 * t2) / (24 * d * s);
        d = Math.cos(ps) * kRg * bigA;
        double i9 = 1 / d;
        d *= s;
        double i10 = (1 + 2 * t2) / (6 * d);
        double i11 = (5 + t2 * (28 + 24 * t2)) / (120 * d * s);
        x2 = x * x;

        double lon = ProjMath.adjustLon(x * (i9 + x2 * (-i10 + x2 * i11)) + long0, over);
        double lat = pe + x2 * (-i7 + i8 * x2);
        return new Point(lon, lat, p.z);
    }
}
