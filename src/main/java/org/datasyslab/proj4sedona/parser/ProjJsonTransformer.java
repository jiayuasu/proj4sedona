package org.datasyslab.proj4sedona.parser;

import org.datasyslab.proj4sedona.constants.Datum;
import org.datasyslab.proj4sedona.constants.Values;
import org.datasyslab.proj4sedona.core.CoordinateAxis;
import org.datasyslab.proj4sedona.core.ProjectionDef;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Transforms PROJJSON-like Map structures into ProjectionDef objects.
 * Mirrors: wkt-parser/transformPROJJSON.js
 * 
 * This class handles the conversion of PROJJSON structures (from WKT2 parsing
 * or direct PROJJSON input) into the ProjectionDef format used by proj4sedona.
 */
public final class ProjJsonTransformer {

    /**
     * The units of datum_params, as factors to metres, radians and unity: metres for
     * the translations, arc-seconds for the rotations, parts per million for the scale.
     */
    private static final double[] TOWGS84_UNIT_FACTORS = {
        1.0, 1.0, 1.0, Values.SEC_TO_RAD, Values.SEC_TO_RAD, Values.SEC_TO_RAD, 1e-6
    };

    /** EPSG Coordinate Frame rotation: geog2D, geocentric and geog3D domains. */
    private static final Set<Integer> COORDINATE_FRAME_METHOD_CODES =
        new HashSet<>(Arrays.asList(9607, 1032, 1038));

    private static final String COORDINATE_FRAME_METHOD_NAME = "coordinate frame rotation";

    private static final String[] TOWGS84_PARAMETER_NAMES = {
        "X-axis translation",
        "Y-axis translation",
        "Z-axis translation",
        "X-axis rotation",
        "Y-axis rotation",
        "Z-axis rotation",
        "Scale difference"
    };

    private ProjJsonTransformer() {
        // Utility class
    }

    /**
     * Transform a PROJJSON-like Map into a ProjectionDef.
     * 
     * @param projjson The PROJJSON Map structure
     * @return The populated ProjectionDef
     */
    @SuppressWarnings("unchecked")
    public static ProjectionDef transform(Map<String, Object> projjson) {
        if (projjson == null) {
            return new ProjectionDef();
        }

        // Only the horizontal CRS of a compound CRS can be used (ISO 19111:2019, 9.3.2;
        // wkt-parser 15d3733): the definition is that of the first horizontal component
        if ("CompoundCRS".equals(projjson.get("type"))) {
            Map<String, Object> horizontal = horizontalComponent(projjson.get("components"));
            if (horizontal == null) {
                // wkt-parser returns an empty definition here, which cannot be used
                throw new IllegalArgumentException(
                    "CompoundCRS has no horizontal component CRS");
            }
            ProjectionDef horizontalDef = transform(horizontal);
            horizontalDef.setHorizontalOfCompound(true);
            return horizontalDef;
        }

        ProjectionDef def = new ProjectionDef();
        // Handle BoundCRS specially - recurse into source_crs
        if ("BoundCRS".equals(projjson.get("type"))) {
            Object sourceCrs = projjson.get("source_crs");
            if (!(sourceCrs instanceof Map)) {
                throw new IllegalArgumentException("BoundCRS requires a source_crs");
            }
            Object transformation = projjson.get("transformation");
            if (!(transformation instanceof Map)) {
                throw new IllegalArgumentException("BoundCRS requires a transformation");
            }

            Map<String, Object> source = (Map<String, Object>) sourceCrs;
            Map<String, Object> operation = (Map<String, Object>) transformation;
            if (!isNtv2Transformation(operation)) {
                validateSupportedTowgs84BoundCrs(projjson, source, operation);
            }

            def = transform(source);
            processTransformation(operation, def);
            return def;
        }

        // Process each key in the PROJJSON
        for (Map.Entry<String, Object> entry : projjson.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            
            if (value == null) {
                continue;
            }

            processKey(key, value, projjson, def);
        }

        // Geographic and geodetic CRSs have no base_crs, so use their own id as
        // datumCode (wkt-parser 1.6.0), which lets the registry supply their datum
        // shift. Java keeps the datum name instead when the registry resolves it, or
        // when the id has no record, because the name also serves identification.
        Object type = projjson.get("type");
        if (("GeographicCRS".equals(type) || "GeodeticCRS".equals(type))
                && Datum.get(def.getDatumCode()) == null) {
            String idCode = authorityCode(projjson.get("id"));
            if (idCode != null && Datum.get(idCode) != null) {
                def.setDatumCode(idCode);
            }
        }

        // Apply calculated properties (parameter normalization)
        applyCalculatedProperties(def);

        // Apply projection defaults
        WktUtils.applyProjectionDefaults(def);

        return def;
    }

    /** The first component of a CompoundCRS that is a horizontal CRS, or null. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> horizontalComponent(Object components) {
        if (components instanceof List) {
            for (Object component : (List<?>) components) {
                if (component instanceof Map && isHorizontalCrs((Map<String, Object>) component)) {
                    return (Map<String, Object>) component;
                }
            }
        }
        return null;
    }

    /**
     * Whether a CRS is horizontal: geographic, projected, a geodetic CRS that is not
     * geocentric, or a BoundCRS around one of these.
     */
    @SuppressWarnings("unchecked")
    private static boolean isHorizontalCrs(Map<String, Object> crs) {
        Object type = crs.get("type");
        if ("BoundCRS".equals(type)) {
            Object source = crs.get("source_crs");
            return source instanceof Map && isHorizontalCrs((Map<String, Object>) source);
        }
        if ("GeodeticCRS".equals(type)) {
            Object coordinateSystem = crs.get("coordinate_system");
            return !(coordinateSystem instanceof Map) || !"Cartesian".equals(
                ((Map<String, Object>) coordinateSystem).get("subtype"));
        }
        return "GeographicCRS".equals(type) || "ProjectedCRS".equals(type);
    }

    /**
     * Process a single key-value pair from the PROJJSON.
     */
    @SuppressWarnings("unchecked")
    private static void processKey(String key, Object value, Map<String, Object> projjson, ProjectionDef def) {
        switch (key) {
            case "name":
                if (def.getSrsCode() == null) {
                    def.setTitle(value.toString());
                    def.setSrsCode(value.toString());
                }
                break;

            case "type":
                if ("GeographicCRS".equals(value)) {
                    def.setProjName("longlat");
                } else if ("GeodeticCRS".equals(value)) {
                    // As in wkt-parser's transformPROJJSON: a GeodeticCRS with a
                    // Cartesian coordinate system is a geocentric CRS (e.g. EPSG:4978)
                    // and maps to geocent; any other subtype (ellipsoidal) is a
                    // geographic CRS and maps to longlat.
                    Object coordSys = projjson.get("coordinate_system");
                    boolean cartesian = coordSys instanceof Map
                        && "Cartesian".equals(((Map<String, Object>) coordSys).get("subtype"));
                    def.setProjName(cartesian ? "geocent" : "longlat");
                } else if ("ProjectedCRS".equals(value)) {
                    // projName will be set from conversion.method.name
                    Object conversion = projjson.get("conversion");
                    if (conversion instanceof Map) {
                        Object method = ((Map<String, Object>) conversion).get("method");
                        if (method instanceof Map) {
                            Object methodName = ((Map<String, Object>) method).get("name");
                            if (methodName != null) {
                                def.setProjName(methodName.toString());
                            }
                        }
                    }
                }
                break;

            case "datum":
            case "datum_ensemble":
                if (value instanceof Map) {
                    processDatum((Map<String, Object>) value, def);
                    // Store datum name in datumCode for geographic CRS identification
                    // (e.g., "NAD83 (National Spatial Reference System 2011)" -> EPSG:6318)
                    if (def.getDatumCode() == null) {
                        Object datumName = ((Map<String, Object>) value).get("name");
                        if (datumName != null) {
                            def.setDatumCode(datumName.toString());
                        }
                    }
                }
                break;

            case "ellipsoid":
                if (value instanceof Map) {
                    processEllipsoid((Map<String, Object>) value, def);
                }
                break;

            case "prime_meridian":
                if (value instanceof Map) {
                    Object longitude = ((Map<String, Object>) value).get("longitude");
                    if (longitude != null) {
                        def.setLong0(primeMeridianToRadians(longitude));
                    }
                }
                break;

            case "coordinate_system":
                if (value instanceof Map) {
                    processCoordinateSystem((Map<String, Object>) value, def);
                }
                break;

            case "id":
                if (value instanceof Map) {
                    processAuthorityId((Map<String, Object>) value, def);
                }
                break;

            case "ids":
                if (value instanceof List) {
                    for (Object id : (List<?>) value) {
                        if (id instanceof Map
                                && processAuthorityId(
                                    (Map<String, Object>) id, def)) {
                            break;
                        }
                    }
                }
                break;

            case "conversion":
                if (value instanceof Map) {
                    processConversion((Map<String, Object>) value, def);
                }
                break;

            case "unit":
                processUnit(value, def);
                break;

            case "base_crs":
                if (value instanceof Map) {
                    Map<String, Object> baseCrs = (Map<String, Object>) value;
                    // Recurse into base_crs to get datum info
                    transform(baseCrs); // Process but merge into current def
                    Object baseDatum = baseCrs.get("datum");
                    Object baseDatumEnsemble = baseCrs.get("datum_ensemble");
                    if (baseDatum instanceof Map) {
                        processDatum((Map<String, Object>) baseDatum, def);
                    } else if (baseDatumEnsemble instanceof Map) {
                        processDatum((Map<String, Object>) baseDatumEnsemble, def);
                    }
                    // Set datumCode from datum name (preferred) or base CRS id/name
                    String resolvedDatumCode = null;
                    // First, try to get datum name from the datum/datum_ensemble object
                    Map<String, Object> datumSource = baseDatum instanceof Map
                            ? (Map<String, Object>) baseDatum
                            : (baseDatumEnsemble instanceof Map ? (Map<String, Object>) baseDatumEnsemble : null);
                    if (datumSource != null) {
                        Object datumName = datumSource.get("name");
                        if (datumName != null) {
                            // Resolve via Datum registry to get the short code
                            // (e.g., "World Geodetic System 1984" -> "wgs84")
                            // This avoids datum names with spaces producing invalid +datum= values.
                            // If the name is not in the registry, skip it and fall through to
                            // the base CRS id fallback — raw names may contain whitespace or
                            // be legacy placeholders (e.g., "Base").
                            Datum datum = Datum.get(datumName.toString());
                            if (datum != null) {
                                resolvedDatumCode = datum.getCode();
                            }
                        }
                    }
                    // Fall back to base CRS id if datum name not found
                    if (resolvedDatumCode == null) {
                        resolvedDatumCode = authorityCode(baseCrs.get("id"));
                    }
                    // Last resort: base CRS name, normalized to a PROJ-safe
                    // token (strip whitespace, lowercase).  e.g. "WGS 84" -> "wgs84".
                    if (resolvedDatumCode == null) {
                        Object baseName = baseCrs.get("name");
                        if (baseName != null) {
                            String normalized = baseName.toString()
                                    .replaceAll("\\s+", "").toLowerCase();
                            if (!normalized.isEmpty()
                                    && !"base".equals(normalized)) {
                                resolvedDatumCode = normalized;
                            }
                        }
                    }
                    if (resolvedDatumCode != null) {
                        def.setDatumCode(resolvedDatumCode);
                    }
                }
                break;

            default:
                // Ignore unrecognized keys
                break;
        }
    }

    private static boolean processAuthorityId(
            Map<String, Object> id, ProjectionDef def) {
        Object authority = id.get("authority");
        Object code = id.get("code");
        if (authority == null || code == null) {
            return false;
        }
        String authorityCode =
            authority.toString() + ":" + toIntString(code);
        def.setTitle(authorityCode);
        // Store authority:code for toEpsgCode()/toAuthority() lookup.
        def.setSrsCode(authorityCode);
        return true;
    }

    /**
     * Process datum/datum_ensemble node.
     */
    @SuppressWarnings("unchecked")
    private static void processDatum(Map<String, Object> datum, ProjectionDef def) {
        Object ellipsoid = datum.get("ellipsoid");
        if (ellipsoid instanceof Map) {
            Map<String, Object> ellipsoidMap = (Map<String, Object>) ellipsoid;
            def.setEllps(ellipsoidMap.get("name") != null ? ellipsoidMap.get("name").toString() : null);
            calculateEllipsoid(ellipsoidMap, def);
        }

        Object primeMeridian = datum.get("prime_meridian");
        if (primeMeridian instanceof Map) {
            Object longitude = ((Map<String, Object>) primeMeridian).get("longitude");
            if (longitude != null) {
                def.setFromGreenwich(primeMeridianToRadians(longitude));
            }
        }
    }

    /**
     * Resolve a PROJJSON prime-meridian longitude to radians. The field is either a
     * plain number in degrees, or a value-with-unit object as PROJ emits for
     * non-degree meridians (EPSG:4807's Paris meridian is
     * {"value": 2.5969213, "unit": {..."grad", "conversion_factor": 0.0157...}});
     * the previous degree assumption fed the object through toDouble, which lost
     * the meridian entirely (0.0). Divergence from wkt-parser 1.5.5, which assumes
     * degrees unconditionally.
     */
    @SuppressWarnings("unchecked")
    private static double primeMeridianToRadians(Object longitude) {
        if (longitude instanceof Map) {
            Map<String, Object> lon = (Map<String, Object>) longitude;
            double value = toDouble(lon.get("value"));
            Object unit = lon.get("unit");
            if (unit instanceof Map) {
                Object factor = ((Map<String, Object>) unit).get("conversion_factor");
                if (factor != null && toDouble(factor) > 0) {
                    // Rounded at 1e-9 in degrees (as the towgs84 re-encode does) so
                    // the unit conversion's float noise does not leak into +pm=.
                    double degrees = Math.round(
                        value * toDouble(factor) * Values.R2D * 1e9) / 1e9;
                    return degrees * Values.D2R;
                }
            }
            return value * Values.D2R;
        }
        return toDouble(longitude) * Values.D2R;
    }

    /**
     * Process ellipsoid node.
     */
    private static void processEllipsoid(Map<String, Object> ellipsoid, ProjectionDef def) {
        def.setEllps(ellipsoid.get("name") != null ? ellipsoid.get("name").toString() : null);
        calculateEllipsoid(ellipsoid, def);
    }

    /**
     * Calculate ellipsoid parameters.
     */
    private static void calculateEllipsoid(Map<String, Object> ellipsoid, ProjectionDef def) {
        Object radius = ellipsoid.get("radius");
        if (radius != null) {
            double r = lengthInMetres(radius);
            def.setA(r);
            def.setRf(0.0);
            return;
        }

        Object sma = ellipsoid.get("semi_major_axis");
        if (sma != null) {
            double a = lengthInMetres(sma);
            def.setA(a);

            Object invFlat = ellipsoid.get("inverse_flattening");
            if (invFlat != null) {
                def.setRf(toDouble(invFlat));
            } else {
                Object smb = ellipsoid.get("semi_minor_axis");
                if (smb != null) {
                    double b = lengthInMetres(smb);
                    def.setRf(a == b ? 0.0 : a / (a - b));
                }
            }
        }
    }

    /**
     * Decode a PROJJSON value_in_metre_or_value_and_unit value.
     */
    @SuppressWarnings("unchecked")
    private static double lengthInMetres(Object length) {
        if (!(length instanceof Map)) {
            return toDouble(length);
        }
        Map<String, Object> valueAndUnit = (Map<String, Object>) length;
        double value = toDouble(valueAndUnit.get("value"));
        Object unit = valueAndUnit.get("unit");
        if (unit instanceof Map) {
            Object conversionFactor =
                ((Map<String, Object>) unit).get("conversion_factor");
            if (conversionFactor != null) {
                value *= toDouble(conversionFactor);
            }
        }
        return value;
    }

    /**
     * Process coordinate_system node.
     */
    @SuppressWarnings("unchecked")
    private static void processCoordinateSystem(Map<String, Object> coordSys, ProjectionDef def) {
        Object subtypeValue = coordSys.get("subtype");
        String subtype = subtypeValue == null ? null : subtypeValue.toString();
        def.setCoordinateSystemType(subtype);

        Object axisList = coordSys.get("axis");
        if (axisList instanceof List) {
            List<?> axisValues = (List<?>) axisList;
            List<Map<String, Object>> axes = new ArrayList<>();
            List<CoordinateAxis> coordinateAxes = new ArrayList<>();
            Object sharedUnit = coordSys.get("unit");
            for (Object axisValue : axisValues) {
                if (axisValue instanceof Map) {
                    Map<String, Object> axis = (Map<String, Object>) axisValue;
                    axes.add(axis);
                    coordinateAxes.add(parseCoordinateAxis(axis, sharedUnit, subtype));
                }
            }
            def.setCoordinateAxes(coordinateAxes);

            // Mirrors wkt-parser's transformPROJJSON direction map: the axis string is
            // set only when every direction maps (all-or-nothing), preserving the
            // document's axis order — including geocentric X/Y/Z permutations — and a
            // 2-axis system gets the implicit up axis appended.
            StringBuilder axisOrder = new StringBuilder();
            boolean allMapped = !axes.isEmpty();
            for (Map<String, Object> axis : axes) {
                Object direction = axis.get("direction");
                String mapped = direction == null ? null
                    : mapAxisDirection(direction.toString().toLowerCase());
                if (mapped == null) {
                    allMapped = false;
                    break;
                }
                axisOrder.append(mapped);
            }
            if (allMapped) {
                if (axisOrder.length() == 2) {
                    axisOrder.append('u');
                }
                def.setAxis(axisOrder.toString());
            }

            // Process units from coordinate system
            if (sharedUnit != null) {
                processUnit(sharedUnit, def);
            } else if (!axes.isEmpty()) {
                // Try to get unit from first axis
                Object axisUnit = axes.get(0).get("unit");
                if (axisUnit != null) {
                    processUnit(axisUnit, def);
                }
            }
        }
    }

    private static CoordinateAxis parseCoordinateAxis(
            Map<String, Object> axis, Object sharedUnit, String subtype) {
        Object nameValue = axis.get("name");
        String name = nameValue == null ? "Unknown" : nameValue.toString();
        Object abbreviationValue = axis.get("abbreviation");
        String abbreviation =
            abbreviationValue == null ? null : abbreviationValue.toString();
        Object directionValue = axis.get("direction");
        String direction =
            directionValue == null ? "unknown" : directionValue.toString();
        Integer order = axis.containsKey("order")
            ? parseRequiredAxisOrder(axis.get("order")) : null;
        Object unitValue = axis.containsKey("unit") ? axis.get("unit") : sharedUnit;
        CoordinateAxis.Unit unit = parseAxisUnit(unitValue, subtype);
        CoordinateAxis.Meridian meridian = axis.containsKey("meridian")
            ? parseAxisMeridian(axis.get("meridian")) : null;
        return new CoordinateAxis(
            name, abbreviation, direction, order, unit, meridian);
    }

    @SuppressWarnings("unchecked")
    private static CoordinateAxis.Unit parseAxisUnit(Object unitValue, String subtype) {
        if (unitValue == null) {
            return null;
        }

        String type = null;
        String name;
        Double conversionFactor = null;
        if (unitValue instanceof Map) {
            Map<String, Object> unit = (Map<String, Object>) unitValue;
            Object nameValue = unit.get("name");
            if (nameValue == null) {
                return null;
            }
            name = nameValue.toString();
            Object typeValue = unit.get("type");
            if (typeValue != null) {
                type = canonicalUnitType(typeValue.toString());
            }
            if (unit.containsKey("conversion_factor")) {
                conversionFactor =
                    parseOptionalDouble(unit.get("conversion_factor"));
                if (conversionFactor == null) {
                    throw new IllegalArgumentException(
                        "Axis unit conversion factor must be numeric");
                }
            }
        } else {
            name = unitValue.toString();
        }

        if (type == null || "Unit".equals(type)) {
            type = inferAxisUnitType(subtype, name);
        }
        if (conversionFactor == null) {
            conversionFactor = knownUnitFactor(name);
        }
        return new CoordinateAxis.Unit(type, name, conversionFactor);
    }

    @SuppressWarnings("unchecked")
    private static CoordinateAxis.Meridian parseAxisMeridian(Object meridianValue) {
        if (!(meridianValue instanceof Map)) {
            throw new IllegalArgumentException(
                "Axis meridian must be an object");
        }
        Map<String, Object> meridian = (Map<String, Object>) meridianValue;
        if (!meridian.containsKey("longitude")) {
            throw new IllegalArgumentException(
                "Axis meridian requires longitude");
        }
        Object longitudeValue = meridian.get("longitude");
        Object unitValue = meridian.get("unit");
        boolean unitSpecified = meridian.containsKey("unit");
        if (longitudeValue instanceof Map) {
            Map<String, Object> valueAndUnit = (Map<String, Object>) longitudeValue;
            if (!valueAndUnit.containsKey("value")
                    || !valueAndUnit.containsKey("unit")) {
                throw new IllegalArgumentException(
                    "Axis meridian longitude object requires value and unit");
            }
            longitudeValue = valueAndUnit.get("value");
            unitValue = valueAndUnit.get("unit");
            unitSpecified = true;
        }

        Double longitude = parseOptionalDouble(longitudeValue);
        if (longitude == null || !Double.isFinite(longitude)) {
            throw new IllegalArgumentException(
                "Axis meridian longitude must be a finite number");
        }
        CoordinateAxis.Unit unit;
        if (!unitSpecified) {
            unit = new CoordinateAxis.Unit("AngularUnit", "degree", Values.D2R);
        } else {
            unit = parseAxisUnit(unitValue, "ellipsoidal");
        }
        if (unit == null
                || !"AngularUnit".equals(unit.getType())
                || unit.getConversionFactor() == null
                || !Double.isFinite(unit.getConversionFactor())
                || unit.getConversionFactor() <= 0) {
            throw new IllegalArgumentException(
                "Axis meridian requires a positive finite angular unit");
        }
        return new CoordinateAxis.Meridian(longitude, unit);
    }

    private static String canonicalUnitType(String type) {
        if ("linearunit".equalsIgnoreCase(type)) {
            return "LinearUnit";
        }
        if ("angularunit".equalsIgnoreCase(type)) {
            return "AngularUnit";
        }
        if ("scaleunit".equalsIgnoreCase(type)) {
            return "ScaleUnit";
        }
        if ("unit".equalsIgnoreCase(type)) {
            return "Unit";
        }
        return type;
    }

    private static String inferAxisUnitType(String subtype, String name) {
        if (isNamedUnit(name, "degree", "grad", "gon", "radian")) {
            return "AngularUnit";
        }
        if (isNamedUnit(name, "metre", "meter", "m")) {
            return "LinearUnit";
        }
        if (isNamedUnit(name, "unity")) {
            return "ScaleUnit";
        }
        if (subtype != null
                && ("ellipsoidal".equalsIgnoreCase(subtype)
                    || "spherical".equalsIgnoreCase(subtype))) {
            return "AngularUnit";
        }
        if (subtype != null
                && ("cartesian".equalsIgnoreCase(subtype)
                    || "vertical".equalsIgnoreCase(subtype))) {
            return "LinearUnit";
        }
        return "Unit";
    }

    private static Double knownUnitFactor(String name) {
        if (isNamedUnit(name, "degree")) {
            return Values.D2R;
        }
        if (isNamedUnit(name, "grad", "gon")) {
            return Math.PI / 200.0;
        }
        if (isNamedUnit(name, "radian")) {
            return 1.0;
        }
        if (isNamedUnit(name, "metre", "meter", "m", "unity")) {
            return 1.0;
        }
        return null;
    }

    private static boolean isNamedUnit(String actual, String... names) {
        for (String name : names) {
            if (name.equalsIgnoreCase(actual)) {
                return true;
            }
        }
        return false;
    }

    private static Integer parseRequiredAxisOrder(Object value) {
        Double numeric = parseOptionalDouble(value);
        if (numeric == null || !Double.isFinite(numeric)
                || numeric != Math.rint(numeric)
                || numeric < Integer.MIN_VALUE || numeric > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                "Axis order must be an integer: " + value);
        }
        return numeric.intValue();
    }

    private static Double parseOptionalDouble(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Process unit info. PROJJSON units are either an object with name and
     * conversion_factor, or a bare string for well-known units (e.g. the "metre"
     * on EPSG:4978's geocentric axes).
     */
    @SuppressWarnings("unchecked")
    private static void processUnit(Object unit, ProjectionDef def) {
        if (unit instanceof String) {
            setUnitsFromName(unit.toString(), def);
            // wkt-parser's processUnit records the identity factor for the
            // well-known metre; the proj-string parser does the same for +units=m.
            if ("meter".equals(def.getUnits())) {
                def.setToMeter(1.0);
            }
            return;
        }
        if (!(unit instanceof Map)) {
            return;
        }
        Map<String, Object> unitMap = (Map<String, Object>) unit;
        Object unitName = unitMap.get("name");
        if (unitName != null) {
            setUnitsFromName(unitName.toString(), def);
        }
        Object convFactor = unitMap.get("conversion_factor");
        if (convFactor != null) {
            def.setToMeter(toDouble(convFactor));
        }
    }

    private static void setUnitsFromName(String unitName, ProjectionDef def) {
        String units = unitName.toLowerCase();
        if ("metre".equals(units)) {
            units = "meter";
        }
        def.setUnits(units);
    }

    private static String mapAxisDirection(String direction) {
        switch (direction) {
            case "east": return "e";
            case "north": return "n";
            case "west": return "w";
            case "south": return "s";
            case "up": return "u";
            case "down": return "d";
            case "geocentricx": return "e";
            case "geocentricy": return "n";
            case "geocentricz": return "u";
            default: return null;
        }
    }

    /**
     * Process conversion node (method and parameters).
     */
    @SuppressWarnings("unchecked")
    private static void processConversion(Map<String, Object> conversion, ProjectionDef def) {
        // Get method name as projName
        Object method = conversion.get("method");
        if (method instanceof Map) {
            Object methodName = ((Map<String, Object>) method).get("name");
            if (methodName != null) {
                def.setProjName(methodName.toString());
            }
        }

        // Process parameters
        Object params = conversion.get("parameters");
        if (params instanceof List) {
            List<Map<String, Object>> paramList = (List<Map<String, Object>>) params;
            Map<String, Double> wkt1Style = new HashMap<>();
            for (Map<String, Object> param : paramList) {
                processParameter(param, def, wkt1Style);
            }
            applyWkt1StyleParameters(wkt1Style, def);
        }
    }

    /**
     * WKT2 PARAMETER names are not limited to the EPSG names: PROJ also accepts the
     * WKT1/ESRI spellings. Apply the ones set aside by {@link #setParameterByName}, each
     * only where no EPSG-named parameter of the conversion set the value, whatever the
     * order the two were written in (wkt-parser bc9032e).
     */
    private static void applyWkt1StyleParameters(Map<String, Double> wkt1Style, ProjectionDef def) {
        if (def.getLong0() == null && wkt1Style.containsKey("central_meridian")) {
            def.setLong0(wkt1Style.get("central_meridian"));
        }
        if (def.getLat0() == null && wkt1Style.containsKey("latitude_of_origin")) {
            def.setLat0(wkt1Style.get("latitude_of_origin"));
        }
        if (def.getLat0() == null && wkt1Style.containsKey("latitude_of_center")) {
            def.setLat0(wkt1Style.get("latitude_of_center"));
        }
        if (def.getLongc() == null && wkt1Style.containsKey("longitude_of_center")) {
            def.setLongc(wkt1Style.get("longitude_of_center"));
        }
        if (!def.isK0Specified() && wkt1Style.containsKey("scale_factor")) {
            def.setK0(wkt1Style.get("scale_factor"));
        }
    }

    /**
     * Process a single parameter.
     */
    @SuppressWarnings("unchecked")
    private static void processParameter(Map<String, Object> param, ProjectionDef def,
                                         Map<String, Double> wkt1Style) {
        Object nameObj = param.get("name");
        if (nameObj == null) {
            return;
        }

        String paramName = nameObj.toString().toLowerCase().replace(" ", "_");
        Object valueObj = param.get("value");
        if (valueObj == null) {
            return;
        }

        double value = toDouble(valueObj);

        // Apply unit conversion if present
        Object unit = param.get("unit");
        if (unit instanceof Map) {
            Object convFactor = ((Map<String, Object>) unit).get("conversion_factor");
            if (convFactor != null) {
                value *= toDouble(convFactor);
            }
        } else if ("degree".equals(unit)) {
            value *= Values.D2R;
        }

        // Store the parameter using normalized name
        setParameterByName(def, paramName, value, wkt1Style);
    }

    /**
     * Set a parameter on the ProjectionDef by normalized name. A WKT1-style name that
     * has an EPSG-named equivalent is set aside in {@code wkt1Style} instead, for
     * {@link #applyWkt1StyleParameters}.
     */
    private static void setParameterByName(ProjectionDef def, String name, double value,
                                           Map<String, Double> wkt1Style) {
        // Store raw value for later normalization
        switch (name) {
            case "latitude_of_false_origin":
            case "latitude_of_natural_origin":
            case "latitude_of_projection_centre":
            case "latitude_of_standard_parallel":
                // Will be normalized to lat0 later
                def.setLat0(value);
                break;
            case "longitude_of_false_origin":
            case "longitude_of_natural_origin":
            case "longitude_of_origin":
                // Will be normalized to long0 later
                def.setLong0(value);
                break;
            case "longitude_of_projection_centre":
                def.setLongc(value);
                break;
            case "latitude_of_1st_standard_parallel":
            case "latitude_of_pseudo_standard_parallel":
            case "standard_parallel_1":
                def.setLat1(value);
                break;
            case "latitude_of_2nd_standard_parallel":
            case "standard_parallel_2":
                def.setLat2(value);
                break;
            case "easting_at_false_origin":
            case "false_easting":
            case "easting_at_projection_centre":
                def.setX0(value);
                break;
            case "northing_at_false_origin":
            case "false_northing":
            case "northing_at_projection_centre":
                def.setY0(value);
                break;
            case "scale_factor_at_natural_origin":
            case "scale_factor_at_projection_centre":
            case "scale_factor_on_pseudo_standard_parallel":
                def.setK0(value);
                break;
            case "azimuth":
            case "azimuth_at_projection_centre":
            case "co-latitude_of_cone_axis":
            case "co_latitude_of_cone_axis":
                def.setAlpha(value);
                break;
            case "angle_from_rectified_to_skew_grid":
                def.setRectifiedGridAngle(value);
                break;
            case "projection_plane_origin_height":
            case "satellite_height":
            case "viewpoint_height":
                // Every height maps to the single h, in metres (wkt-parser b157549)
                def.setH(value);
                break;
            case "central_meridian":
            case "latitude_of_origin":
            case "latitude_of_center":
            case "longitude_of_center":
            case "scale_factor":
                wkt1Style.put(name, value);
                break;
            default:
                // Unknown parameters are ignored
                break;
        }
    }

    /**
     * Process transformation node (for BoundCRS).
     */
    @SuppressWarnings("unchecked")
    private static void processTransformation(Map<String, Object> transformation, ProjectionDef def) {
        if (isNtv2Transformation(transformation)) {
            // Set nadgrids from parameter file
            Object params = transformation.get("parameters");
            if (params instanceof List) {
                List<Map<String, Object>> paramList = (List<Map<String, Object>>) params;
                if (!paramList.isEmpty()) {
                    Object value = paramList.get(0).get("value");
                    if (value != null) {
                        def.setNadgrids(value.toString());
                    }
                }
            }
            return;
        }

        // For non-NTv2 transformations, extract datum_params: translations in metres,
        // rotations in arc-seconds in the Position Vector convention, scale in ppm
        Object params = transformation.get("parameters");
        if (params instanceof List) {
            List<Map<String, Object>> paramList = (List<Map<String, Object>>) params;
            double[] datumParams = new double[paramList.size()];
            for (int i = 0; i < paramList.size(); i++) {
                Object value = paramList.get(i).get("value");
                datumParams[i] = value != null ? toDouble(value) : 0.0;
                if (i < TOWGS84_UNIT_FACTORS.length) {
                    datumParams[i] = toTowgs84Unit(
                        datumParams[i], paramList.get(i).get("unit"), i);
                }
            }
            // Coordinate Frame rotations have the opposite sign of the Position Vector
            // rotations datum_params uses (IOGP Guidance Note 7-2, 4.2.3; wkt-parser
            // 12974ed). A zero stays a positive zero so that it serializes as 0.
            if (datumParams.length == 7
                    && isCoordinateFrameRotation(transformation.get("method"))) {
                for (int i = 3; i < 6; i++) {
                    datumParams[i] = datumParams[i] == 0.0 ? 0.0 : -datumParams[i];
                }
            }
            def.setDatumParams(datumParams);
        }
    }

    /**
     * Whether a BoundCRS transformation method is a Coordinate Frame rotation: EPSG
     * 9607 (geog2D domain), 1038 (geog3D domain) or 1032 (geocentric domain), or, with
     * no EPSG identifier, a method named so.
     */
    @SuppressWarnings("unchecked")
    private static boolean isCoordinateFrameRotation(Object methodValue) {
        if (!(methodValue instanceof Map)) {
            return false;
        }
        Map<String, Object> method = (Map<String, Object>) methodValue;
        Object idValue = method.get("id");
        if (idValue instanceof Map) {
            Map<String, Object> id = (Map<String, Object>) idValue;
            Object authority = id.get("authority");
            Double code = parseOptionalDouble(id.get("code"));
            return authority != null && "EPSG".equalsIgnoreCase(authority.toString())
                && code != null && COORDINATE_FRAME_METHOD_CODES.contains(code.intValue());
        }
        Object name = method.get("name");
        return name != null && name.toString().toLowerCase(Locale.ROOT)
            .startsWith(COORDINATE_FRAME_METHOD_NAME);
    }

    /**
     * Convert a transformation parameter from its unit to the unit datum_params uses
     * at its position. Without a unit, or with that very unit, the value is kept as
     * written.
     */
    private static double toTowgs84Unit(double value, Object unitValue, int parameterIndex) {
        Double factor = towgs84UnitFactor(unitValue, parameterIndex);
        double expected = TOWGS84_UNIT_FACTORS[parameterIndex];
        if (factor == null
                || Math.abs(factor - expected) <= Math.max(1e-15, Math.abs(expected) * 1e-12)) {
            return value;
        }
        return value * factor / expected;
    }

    @SuppressWarnings("unchecked")
    private static boolean isNtv2Transformation(Map<String, Object> transformation) {
        Object method = transformation.get("method");
        if (!(method instanceof Map)) {
            return false;
        }
        Object methodName = ((Map<String, Object>) method).get("name");
        return methodName != null && "NTv2".equals(methodName.toString());
    }

    /**
     * ProjectionDef can represent only PROJ's legacy three/seven-parameter
     * transformation to WGS 84. Reject other BoundCRS operations before flattening
     * them into datumParams, otherwise a later export would silently replace the
     * original target or operation. A Coordinate Frame rotation is that same
     * seven-parameter operation with the rotation signs reversed, so it is accepted
     * and held, like every datumParams, in the Position Vector convention, which is
     * also the convention of the export.
     */
    @SuppressWarnings("unchecked")
    private static void validateSupportedTowgs84BoundCrs(
            Map<String, Object> boundCrs,
            Map<String, Object> sourceCrs,
            Map<String, Object> transformation) {
        boolean geocentric = isGeocentricCrs(sourceCrs);

        Object parametersValue = transformation.get("parameters");
        if (!(parametersValue instanceof List)) {
            throw unsupportedBoundCrs(
                "transformation parameters must be a three- or seven-element array");
        }
        List<?> parameters = (List<?>) parametersValue;
        if (parameters.size() != 3 && parameters.size() != 7) {
            throw unsupportedBoundCrs(
                "transformation must contain exactly three or seven parameters");
        }

        // The method and, after it, the Coordinate Frame rotation that describes the
        // same seven-parameter operation with the opposite rotation signs
        // (processTransformation negates them). Other methods stay rejected.
        int[] methodCodes;
        String[] methodNames;
        if (parameters.size() == 3) {
            methodCodes = new int[]{geocentric ? 1031 : 9603};
            methodNames = new String[]{geocentric
                ? "Geocentric translations (geocentric domain)"
                : "Geocentric translations (geog2D domain)"};
        } else if (geocentric) {
            methodCodes = new int[]{1033, 1032};
            methodNames = new String[]{
                "Position Vector transformation (geocentric domain)",
                "Coordinate Frame rotation (geocentric domain)",
                "Coordinate Frame rotation"};
        } else {
            methodCodes = new int[]{9606, 9607, 1038};
            methodNames = new String[]{
                "Position Vector transformation (geog2D domain)",
                "Coordinate Frame rotation (geog2D domain)",
                "Coordinate Frame rotation (geog3D domain)",
                "Coordinate Frame rotation"};
        }

        validateBoundCrsTarget(boundCrs.get("target_crs"), geocentric);
        validateBoundCrsMethod(transformation.get("method"), methodCodes, methodNames);
        validateTowgs84Parameters(parameters);
    }

    @SuppressWarnings("unchecked")
    private static boolean isGeocentricCrs(Map<String, Object> crs) {
        Object type = crs.get("type");
        if ("GeographicCRS".equals(type) || "ProjectedCRS".equals(type)) {
            return false;
        }
        if (!"GeodeticCRS".equals(type)) {
            throw unsupportedBoundCrs("source CRS type is not supported");
        }
        Object coordinateSystem = crs.get("coordinate_system");
        return coordinateSystem instanceof Map
            && "Cartesian".equals(((Map<String, Object>) coordinateSystem).get("subtype"));
    }

    @SuppressWarnings("unchecked")
    private static void validateBoundCrsTarget(Object targetValue, boolean geocentric) {
        if (!(targetValue instanceof Map)) {
            throw unsupportedBoundCrs("target_crs must be WGS 84");
        }
        Map<String, Object> target = (Map<String, Object>) targetValue;

        Object type = target.get("type");
        Object coordinateSystem = target.get("coordinate_system");
        boolean cartesian = coordinateSystem instanceof Map
            && "Cartesian".equals(((Map<String, Object>) coordinateSystem).get("subtype"));
        if (geocentric) {
            if (!"GeodeticCRS".equals(type) || !cartesian) {
                throw unsupportedBoundCrs(
                    "geocentric sources require a geocentric WGS 84 target");
            }
        } else if (!(("GeographicCRS".equals(type) || "GeodeticCRS".equals(type))
                && !cartesian)) {
            throw unsupportedBoundCrs(
                "geographic and projected sources require a geographic WGS 84 target");
        }

        Object idValue = target.get("id");
        if (idValue != null) {
            if (!(idValue instanceof Map)) {
                throw unsupportedBoundCrs("target CRS identifier is malformed");
            }
            Map<String, Object> id = (Map<String, Object>) idValue;
            Object authority = id.get("authority");
            Object code = id.get("code");
            int expectedCode = geocentric ? 4978 : 4326;
            if (authority == null || code == null
                    || !"EPSG".equalsIgnoreCase(authority.toString())
                    || parseInteger(code, "target CRS identifier") != expectedCode) {
                throw unsupportedBoundCrs(
                    "target CRS must be EPSG:" + expectedCode);
            }
            return;
        }

        if (!hasWgs84Identity(target)) {
            throw unsupportedBoundCrs(
                "ID-less target CRS must identify the WGS 84 datum and ellipsoid");
        }
    }

    @SuppressWarnings("unchecked")
    private static boolean hasWgs84Identity(Map<String, Object> target) {
        Object datumValue = target.get("datum");
        if (!(datumValue instanceof Map)) {
            datumValue = target.get("datum_ensemble");
        }
        if (!(datumValue instanceof Map)) {
            return false;
        }
        Map<String, Object> datum = (Map<String, Object>) datumValue;
        Object ellipsoidValue = datum.get("ellipsoid");
        return isWgs84Name(datum.get("name")) && ellipsoidValue instanceof Map
            && isWgs84Ellipsoid((Map<String, Object>) ellipsoidValue);
    }

    private static boolean isWgs84Name(Object value) {
        if (value == null) {
            return false;
        }
        String normalized = value.toString().replaceAll("[^A-Za-z0-9]", "");
        return "WGS84".equalsIgnoreCase(normalized)
            || "WorldGeodeticSystem1984".equalsIgnoreCase(normalized)
            || "WorldGeodeticSystem1984ensemble".equalsIgnoreCase(normalized);
    }

    private static boolean isWgs84Ellipsoid(Map<String, Object> ellipsoid) {
        Object semiMajor = ellipsoid.get("semi_major_axis");
        Object inverseFlattening = ellipsoid.get("inverse_flattening");
        if (semiMajor == null || inverseFlattening == null) {
            return false;
        }
        // A semi-major axis may be a value with its unit, as for any ellipsoid
        double semiMajorMetres = semiMajor instanceof Map
            ? lengthInMetres(semiMajor)
            : parseFiniteDouble(semiMajor, "target semi-major axis");
        return Math.abs(semiMajorMetres - 6378137.0) < 1e-6
            && Math.abs(parseFiniteDouble(
                    inverseFlattening, "target inverse flattening")
                - 298.257223563) < 1e-9;
    }

    /**
     * Require one of the given methods: by its EPSG code when the method has an
     * identifier, which is authoritative over its label, and by its name otherwise.
     */
    @SuppressWarnings("unchecked")
    private static void validateBoundCrsMethod(
            Object methodValue, int[] acceptedCodes, String[] acceptedNames) {
        if (!(methodValue instanceof Map)) {
            throw unsupportedBoundCrs("transformation method is required");
        }
        Map<String, Object> method = (Map<String, Object>) methodValue;
        Object name = method.get("name");
        Object idValue = method.get("id");
        if (name == null && idValue == null) {
            throw unsupportedBoundCrs("transformation method is required");
        }
        if (idValue != null) {
            if (!(idValue instanceof Map)) {
                throw unsupportedBoundCrs("transformation method identifier is malformed");
            }
            Map<String, Object> id = (Map<String, Object>) idValue;
            Object authority = id.get("authority");
            Object code = id.get("code");
            if (authority != null && code != null
                    && "EPSG".equalsIgnoreCase(authority.toString())) {
                int actual = parseInteger(code, "transformation method identifier");
                for (int accepted : acceptedCodes) {
                    if (accepted == actual) {
                        return;
                    }
                }
            }
            StringBuilder codes = new StringBuilder();
            for (int accepted : acceptedCodes) {
                codes.append(codes.length() == 0 ? "EPSG:" : " or EPSG:").append(accepted);
            }
            throw unsupportedBoundCrs("transformation method must use " + codes);
        }
        if (!equalsAnyIgnoreCase(name.toString(), acceptedNames)) {
            throw unsupportedBoundCrs(
                "transformation method must be " + String.join(" or ", acceptedNames));
        }
    }

    @SuppressWarnings("unchecked")
    private static void validateTowgs84Parameters(List<?> parameters) {
        for (int i = 0; i < parameters.size(); i++) {
            Object parameterValue = parameters.get(i);
            if (!(parameterValue instanceof Map)) {
                throw unsupportedBoundCrs("transformation parameter is malformed");
            }
            Map<String, Object> parameter = (Map<String, Object>) parameterValue;
            String expectedName = TOWGS84_PARAMETER_NAMES[i];
            int expectedCode = 8605 + i;
            Object name = parameter.get("name");
            Object id = parameter.get("id");
            if (name == null && id == null) {
                throw unsupportedBoundCrs(
                    "transformation parameter " + (i + 1) + " has no identity");
            }
            if (id != null) {
                requireEpsgCode(id, expectedCode, "transformation parameter");
            } else if (!expectedName.equalsIgnoreCase(name.toString())) {
                throw unsupportedBoundCrs(
                    "transformation parameters must use canonical TOWGS84 order");
            }
            parseFiniteDouble(parameter.get("value"), expectedName);
            validateTowgs84Unit(parameter.get("unit"), i);
        }
    }

    /**
     * Reject a transformation parameter unit that cannot be converted to the unit
     * datum_params uses at its position.
     */
    private static void validateTowgs84Unit(Object unitValue, int parameterIndex) {
        towgs84UnitFactor(unitValue, parameterIndex);
    }

    /**
     * The conversion factor of a transformation parameter's unit to metres, radians or
     * unity, or null when the parameter has no unit and its value is taken to be in
     * the unit datum_params uses: metres for the translations, arc-seconds for the
     * rotations and parts per million for the scale difference.
     *
     * <p>A unit is given as an object with a conversion factor, or by a name: one of
     * PROJJSON's bare unit names (metre, degree, unity) or the name of the unit
     * datum_params uses. A unit of another kind than the parameter's, or one that is
     * only named and not known, is rejected, where wkt-parser 12974ed takes the value
     * as written.</p>
     */
    @SuppressWarnings("unchecked")
    private static Double towgs84UnitFactor(Object unitValue, int parameterIndex) {
        if (unitValue == null) {
            // WKT2 ABRIDGEDTRANSFORMATION parameters carry no unit.
            return null;
        }

        String expectedType;
        if (parameterIndex < 3) {
            expectedType = "LinearUnit";
        } else if (parameterIndex < 6) {
            expectedType = "AngularUnit";
        } else {
            expectedType = "ScaleUnit";
        }

        Object name;
        if (unitValue instanceof String) {
            name = unitValue;
        } else if (unitValue instanceof Map) {
            Map<String, Object> unit = (Map<String, Object>) unitValue;
            Object type = unit.get("type");
            if (type != null && !expectedType.equalsIgnoreCase(type.toString())) {
                throw unsupportedBoundCrs("transformation parameter unit type is not supported");
            }
            Object factor = unit.get("conversion_factor");
            if (factor != null) {
                double actualFactor =
                    parseFiniteDouble(factor, "transformation unit conversion factor");
                if (actualFactor <= 0) {
                    throw unsupportedBoundCrs(
                        "transformation unit conversion factor is not positive");
                }
                return actualFactor;
            }
            name = unit.get("name");
        } else {
            throw unsupportedBoundCrs("transformation parameter unit is malformed");
        }

        Double factor = name == null
            ? null : namedTowgs84UnitFactor(name.toString(), parameterIndex);
        if (factor == null) {
            throw unsupportedBoundCrs("transformation parameter unit is not supported");
        }
        return factor;
    }

    private static Double namedTowgs84UnitFactor(String name, int parameterIndex) {
        if (parameterIndex < 3) {
            return equalsAnyIgnoreCase(name, new String[]{"metre", "meter", "m"}) ? 1.0 : null;
        }
        if (parameterIndex < 6) {
            if (equalsAnyIgnoreCase(name, new String[]{"arc-second", "arcsecond", "arc second"})) {
                return Values.SEC_TO_RAD;
            }
            return "degree".equalsIgnoreCase(name) ? Values.D2R : null;
        }
        if (equalsAnyIgnoreCase(name, new String[]{"parts per million", "ppm"})) {
            return 1e-6;
        }
        return "unity".equalsIgnoreCase(name) ? 1.0 : null;
    }

    private static boolean equalsAnyIgnoreCase(String value, String[] candidates) {
        for (String candidate : candidates) {
            if (candidate.equalsIgnoreCase(value)) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static void requireEpsgCode(
            Object idValue, int expectedCode, String description) {
        if (!(idValue instanceof Map)) {
            throw unsupportedBoundCrs(description + " identifier is malformed");
        }
        Map<String, Object> id = (Map<String, Object>) idValue;
        Object authority = id.get("authority");
        Object code = id.get("code");
        if (authority == null || code == null
                || !"EPSG".equalsIgnoreCase(authority.toString())
                || parseInteger(code, description + " identifier") != expectedCode) {
            throw unsupportedBoundCrs(
                description + " must use EPSG:" + expectedCode);
        }
    }

    private static int parseInteger(Object value, String description) {
        double numeric = parseFiniteDouble(value, description);
        if (numeric != Math.rint(numeric)
                || numeric < Integer.MIN_VALUE || numeric > Integer.MAX_VALUE) {
            throw unsupportedBoundCrs(description + " is not an integer");
        }
        return (int) numeric;
    }

    private static double parseFiniteDouble(Object value, String description) {
        if (value == null) {
            throw unsupportedBoundCrs(description + " is missing");
        }
        final double numeric;
        if (value instanceof Number) {
            numeric = ((Number) value).doubleValue();
        } else {
            try {
                numeric = Double.parseDouble(value.toString());
            } catch (NumberFormatException e) {
                throw unsupportedBoundCrs(description + " is not numeric");
            }
        }
        if (!Double.isFinite(numeric)) {
            throw unsupportedBoundCrs(description + " is not finite");
        }
        return numeric;
    }

    private static IllegalArgumentException unsupportedBoundCrs(String detail) {
        return new IllegalArgumentException(
            "Unsupported BoundCRS: " + detail);
    }

    /**
     * Apply calculated properties for parameter normalization.
     * This mirrors the post-processing in transformPROJJSON.js
     */
    private static void applyCalculatedProperties(ProjectionDef def) {
        // The standard parallel of Equidistant Cylindrical is its latitude of true
        // scale and its latitude of origin is a separate parameter, so neither stands
        // in for the other (wkt-parser 6a5ceff): a lone standard parallel leaves the
        // origin on the equator, and a lone latitude of origin leaves lat_ts at 0.
        if (WktUtils.isEquidistantCylindrical(def.getProjName())) {
            return;
        }

        // lat0 from lat1 if only lat1 is set (for some projections)
        if (def.getLat0() == null && def.getLat1() != null) {
            def.setLat0(def.getLat1());
        }
        
        // If latitude_of_standard_parallel was set (stored in lat0), also set lat1
        // This handles projections that use a single standard parallel
        if (def.getLat1() == null && def.getLat0() != null) {
            def.setLat1(def.getLat0());
        }
    }

    /**
     * Convert a value to an integer string representation.
     * Handles the case where GSON parses JSON integer codes (e.g., 6318) as Double (6318.0).
     */
    /** The {@code AUTHORITY_code} datum key of a PROJJSON id, or null without one. */
    @SuppressWarnings("unchecked")
    private static String authorityCode(Object idValue) {
        if (!(idValue instanceof Map)) {
            return null;
        }
        Map<String, Object> id = (Map<String, Object>) idValue;
        Object authority = id.get("authority");
        Object code = id.get("code");
        if (authority == null || code == null) {
            return null;
        }
        return authority.toString() + "_" + toIntString(code);
    }

    private static String toIntString(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            if (d == Math.floor(d) && !Double.isInfinite(d)) {
                return String.valueOf((long) d);
            }
            return value.toString();
        }
        return value.toString();
    }

    /**
     * Safely convert value to double.
     */
    private static double toDouble(Object value) {
        if (value == null) {
            return 0.0;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}
