package org.datasyslab.proj4sedona.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Projection definition - holds all parsed parameters for a coordinate system.
 * Mirrors: ProjectionDefinition type in lib/defs.js
 * 
 * This class stores the raw parsed values from PROJ strings, WKT, etc.
 * before they are processed into a full Projection object.
 */
public class ProjectionDef {

    // Projection identification
    private String title;
    private String projName;       // proj: merc, longlat, utm, lcc, etc.
    private String srsCode;        // Original definition string
    private boolean horizontalOfCompound; // The horizontal CRS of a compound CRS

    // Ellipsoid parameters
    private String ellps;          // Ellipsoid name: WGS84, GRS80, etc.
    private Double a;              // Semi-major axis
    private Double b;              // Semi-minor axis
    private Double rf;             // Inverse flattening
    private Boolean sphere;        // True if using a sphere

    // Datum parameters
    private String datumCode;      // Datum name: wgs84, nad83, etc.
    private String datumName;
    private double[] datumParams;  // towgs84 parameters (3 or 7 values)
    private String nadgrids;       // NAD grid files

    // Projection parameters (angles in radians after parsing)
    private Double lat0;           // lat_0: Latitude of origin
    private Double lat1;           // lat_1: First standard parallel
    private Double lat2;           // lat_2: Second standard parallel
    private Double latTs;          // lat_ts: Latitude of true scale
    private Double long0;          // lon_0: Central meridian
    private Double long1;          // lon_1
    private Double long2;          // lon_2
    private Double alpha;          // alpha: Azimuth
    private Double longc;          // longc: Longitude of center
    private Double rectifiedGridAngle;  // gamma: Rectified grid angle

    // Scale and offsets
    private Double k0;             // k_0 or k (default 1)
    private boolean k0Specified;   // True when k_0 or k was explicitly supplied
    private Double x0;             // x_0: False easting (default 0)
    private Double y0;             // y_0: False northing (default 0)

    // Units and coordinate handling
    private Double toMeter;        // Conversion factor to meters
    private String units;          // Unit name: m, ft, us-ft, etc.
    private Double fromGreenwich;  // Prime meridian offset in radians
    private String axis;           // Axis order: enu, neu, etc. (default "enu")
    private boolean axisDeclared;  // whether the source declared its axes (AXIS nodes, +axis=, PROJJSON axes)
    private String coordinateSystemType;
    private List<CoordinateAxis> coordinateAxes = Collections.emptyList();

    // UTM specific
    private Integer zone;          // UTM zone number
    private Boolean utmSouth;      // True for southern hemisphere UTM

    // Other flags
    private Boolean rA;            // R_A: Use authalic radius
    private Boolean approx;        // Use approximate algorithms
    private Boolean over;          // Allow longitude wrapping
    private Boolean hyperbolic;    // hyperbolic: Hyperbolic Cassini-Soldner (EPSG method 9833)
    private Boolean guam;          // guam: Guam projection, a variant of aeqd (EPSG method 9831)
    private Boolean noUoff;        // no_uoff / no_off: Oblique Mercator without origin offset (variant A)
    private Boolean noRot;         // no_rot: Oblique Mercator without rectification rotation
    private Double longWrap;       // lon_wrap: center of longitude wrapping range
    private Double h;              // h: satellite/view height (Geostationary, Tilted Perspective)
    private Double h0;             // h_0: projection plane origin height (Colombia Urban)
    private String projStr;        // full original PROJ string (when parsed from one)
    private String oProj;          // o_proj: inner projection (General Oblique Transformation)
    private Double oLatP;          // o_lat_p: latitude of new pole (ob_tran)
    private Double oLonP;          // o_lon_p: longitude of new pole (ob_tran)
    private Double oAlpha;         // o_alpha: rotation angle (ob_tran)
    private Double oLonC;          // o_lon_c: rotation center longitude (ob_tran)
    private Double oLatC;          // o_lat_c: rotation center latitude (ob_tran)
    private Double oLon1;          // o_lon_1: first new-equator point longitude (ob_tran)
    private Double oLat1;          // o_lat_1: first new-equator point latitude (ob_tran)
    private Double oLon2;          // o_lon_2: second new-equator point longitude (ob_tran)
    private Double oLat2;          // o_lat_2: second new-equator point latitude (ob_tran)
    private Double tilt;           // tilt: camera tilt from nadir (Tilted Perspective)
    private Double azi;            // azi: camera azimuth from north (Tilted Perspective)
    private String sweep;          // sweep: sweep axis 'x' or 'y' (Geostationary)

    // Datum object (populated after parsing)
    private DatumParams datum;

    public ProjectionDef() {
        // Default values matching proj4js
        this.k0 = 1.0;
        this.x0 = 0.0;
        this.y0 = 0.0;
        this.axis = "enu";
    }

    // Getters and setters

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getProjName() { return projName; }
    public void setProjName(String projName) { this.projName = projName; }

    public String getSrsCode() { return srsCode; }

    /**
     * Whether this definition was read from a compound CRS and is its horizontal CRS, the
     * vertical CRS having been dropped. A code such a document is registered or looked up
     * under names the compound, so it is the lookup key only and never the identity of
     * this definition: {@link #getSrsCode()} stays that of the horizontal CRS.
     */
    public boolean isHorizontalOfCompound() { return horizontalOfCompound; }
    public void setHorizontalOfCompound(boolean horizontalOfCompound) {
        this.horizontalOfCompound = horizontalOfCompound;
    }
    public void setSrsCode(String srsCode) { this.srsCode = srsCode; }

    public String getEllps() { return ellps; }
    public void setEllps(String ellps) { this.ellps = ellps; }

    public Double getA() { return a; }
    public void setA(Double a) { this.a = a; }

    public Double getB() { return b; }
    public void setB(Double b) { this.b = b; }

    public Double getRf() { return rf; }
    public void setRf(Double rf) { this.rf = rf; }

    public Boolean getSphere() { return sphere; }
    public void setSphere(Boolean sphere) { this.sphere = sphere; }

    public String getDatumCode() { return datumCode; }
    public void setDatumCode(String datumCode) { this.datumCode = datumCode; }

    public String getDatumName() { return datumName; }
    public void setDatumName(String datumName) { this.datumName = datumName; }

    public double[] getDatumParams() { return datumParams; }
    public void setDatumParams(double[] datumParams) { this.datumParams = datumParams; }

    public String getNadgrids() { return nadgrids; }
    public void setNadgrids(String nadgrids) { this.nadgrids = nadgrids; }

    public Double getLat0() { return lat0; }
    public void setLat0(Double lat0) { this.lat0 = lat0; }

    public Double getLat1() { return lat1; }
    public void setLat1(Double lat1) { this.lat1 = lat1; }

    public Double getLat2() { return lat2; }
    public void setLat2(Double lat2) { this.lat2 = lat2; }

    public Double getLatTs() { return latTs; }
    public void setLatTs(Double latTs) { this.latTs = latTs; }

    public Double getLong0() { return long0; }
    public void setLong0(Double long0) { this.long0 = long0; }

    public Double getLong1() { return long1; }
    public void setLong1(Double long1) { this.long1 = long1; }

    public Double getLong2() { return long2; }
    public void setLong2(Double long2) { this.long2 = long2; }

    public Double getAlpha() { return alpha; }
    public void setAlpha(Double alpha) { this.alpha = alpha; }

    public Double getLongc() { return longc; }
    public void setLongc(Double longc) { this.longc = longc; }

    public Double getRectifiedGridAngle() { return rectifiedGridAngle; }
    public void setRectifiedGridAngle(Double rectifiedGridAngle) { this.rectifiedGridAngle = rectifiedGridAngle; }

    public Double getK0() { return k0; }
    public void setK0(Double k0) {
        this.k0 = k0;
        this.k0Specified = k0 != null;
    }
    public boolean isK0Specified() { return k0Specified; }

    public Double getX0() { return x0; }
    public void setX0(Double x0) { this.x0 = x0; }

    public Double getY0() { return y0; }
    public void setY0(Double y0) { this.y0 = y0; }

    public Double getToMeter() { return toMeter; }
    public void setToMeter(Double toMeter) { this.toMeter = toMeter; }

    public String getUnits() { return units; }
    public void setUnits(String units) { this.units = units; }

    public Double getFromGreenwich() { return fromGreenwich; }
    public void setFromGreenwich(Double fromGreenwich) { this.fromGreenwich = fromGreenwich; }

    public String getAxis() { return axis; }

    /**
     * Set the axis order. Setting one, whether a parser read it from its source or a caller
     * chose it, declares it: identification then holds it against a registry definition
     * instead of treating it as the library's default. Pass {@code null} to leave the order
     * undeclared, in which case {@link org.datasyslab.proj4sedona.core.Proj} fills in the
     * default {@code enu} without declaring it.
     */
    public void setAxis(String axis) {
        this.axis = axis;
        this.axisDeclared = axis != null;
    }

    /** Fill in the default axis order without declaring it. */
    void applyDefaultAxis() {
        this.axis = "enu";
        this.axisDeclared = false;
    }

    /** Whether an axis order was declared (by a parser's source or through the API), as opposed to defaulted. */
    public boolean isAxisDeclared() { return axisDeclared; }
    public void setAxisDeclared(boolean axisDeclared) { this.axisDeclared = axisDeclared; }

    public String getCoordinateSystemType() { return coordinateSystemType; }
    public void setCoordinateSystemType(String coordinateSystemType) {
        this.coordinateSystemType = coordinateSystemType;
    }

    public List<CoordinateAxis> getCoordinateAxes() { return coordinateAxes; }
    public void setCoordinateAxes(List<CoordinateAxis> coordinateAxes) {
        if (coordinateAxes == null || coordinateAxes.isEmpty()) {
            this.coordinateAxes = Collections.emptyList();
        } else {
            this.axisDeclared = true;
            this.coordinateAxes =
                Collections.unmodifiableList(new ArrayList<>(coordinateAxes));
        }
    }

    public Integer getZone() { return zone; }
    public void setZone(Integer zone) { this.zone = zone; }

    public Boolean getUtmSouth() { return utmSouth; }
    public void setUtmSouth(Boolean utmSouth) { this.utmSouth = utmSouth; }

    public Boolean getRA() { return rA; }
    public void setRA(Boolean rA) { this.rA = rA; }

    public Boolean getApprox() { return approx; }
    public void setApprox(Boolean approx) { this.approx = approx; }

    public Boolean getOver() { return over; }
    public void setOver(Boolean over) { this.over = over; }

    public Boolean getHyperbolic() { return hyperbolic; }
    public void setHyperbolic(Boolean hyperbolic) { this.hyperbolic = hyperbolic; }

    public Boolean getGuam() { return guam; }
    public void setGuam(Boolean guam) { this.guam = guam; }

    public Boolean getNoUoff() { return noUoff; }
    public void setNoUoff(Boolean noUoff) { this.noUoff = noUoff; }

    public Boolean getNoRot() { return noRot; }
    public void setNoRot(Boolean noRot) { this.noRot = noRot; }

    public Double getLongWrap() { return longWrap; }
    public void setLongWrap(Double longWrap) { this.longWrap = longWrap; }

    public Double getH() { return h; }
    public void setH(Double h) { this.h = h; }

    public Double getH0() { return h0; }
    public void setH0(Double h0) { this.h0 = h0; }

    public String getProjStr() { return projStr; }
    public void setProjStr(String projStr) { this.projStr = projStr; }

    public String getOProj() { return oProj; }
    public void setOProj(String oProj) { this.oProj = oProj; }

    public Double getOLatP() { return oLatP; }
    public void setOLatP(Double v) { this.oLatP = v; }
    public Double getOLonP() { return oLonP; }
    public void setOLonP(Double v) { this.oLonP = v; }
    public Double getOAlpha() { return oAlpha; }
    public void setOAlpha(Double v) { this.oAlpha = v; }
    public Double getOLonC() { return oLonC; }
    public void setOLonC(Double v) { this.oLonC = v; }
    public Double getOLatC() { return oLatC; }
    public void setOLatC(Double v) { this.oLatC = v; }
    public Double getOLon1() { return oLon1; }
    public void setOLon1(Double v) { this.oLon1 = v; }
    public Double getOLat1() { return oLat1; }
    public void setOLat1(Double v) { this.oLat1 = v; }
    public Double getOLon2() { return oLon2; }
    public void setOLon2(Double v) { this.oLon2 = v; }
    public Double getOLat2() { return oLat2; }
    public void setOLat2(Double v) { this.oLat2 = v; }

    public Double getTilt() { return tilt; }
    public void setTilt(Double tilt) { this.tilt = tilt; }

    public Double getAzi() { return azi; }
    public void setAzi(Double azi) { this.azi = azi; }

    public String getSweep() { return sweep; }
    public void setSweep(String sweep) { this.sweep = sweep; }

    public DatumParams getDatum() { return datum; }
    public void setDatum(DatumParams datum) { this.datum = datum; }

    @Override
    public String toString() {
        return "ProjectionDef{" +
                "projName='" + projName + '\'' +
                ", ellps='" + ellps + '\'' +
                ", datumCode='" + datumCode + '\'' +
                '}';
    }
}
