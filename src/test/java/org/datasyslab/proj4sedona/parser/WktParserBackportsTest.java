package org.datasyslab.proj4sedona.parser;

import com.google.gson.Gson;
import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.datasyslab.proj4sedona.defs.Defs;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Behaviour backported from wkt-parser 1.7.0 to 1.9.0, one nested class per upstream
 * change. {@link WktParserFixtureParityTest} runs upstream's own fixtures; the tests
 * here pin each change on its own and cover what the fixtures leave out.
 */
class WktParserBackportsTest {

    /** Parses a PROJJSON document the way {@code Proj} does. */
    @SuppressWarnings("unchecked")
    private static ProjectionDef parseProjJson(String json) {
        return WktParser.parse(new Gson().fromJson(json, Map.class));
    }

    /** wkt-parser aa8819e: scientific notation with a lowercase 'e'. */
    @Nested
    class LowercaseExponent {

        @Test
        void tokenizerReadsALowercaseExponent() {
            List<Object> ast = WktParser.parseToAst(
                    "PARAMETER[\"Scale difference\",2.19e-07,SCALEUNIT[\"unity\",1E+00]]");

            assertEquals(2.19e-07, (Double) ast.get(2), 0.0);
        }

        @Test
        void wkt1NumbersMayUseEitherExponentCase() {
            String lower = geogcs("6.378137e6", "2.98257223563e+2", "1.74532925199433e-2");
            String upper = geogcs("6.378137E6", "2.98257223563E+2", "1.74532925199433E-2");

            ProjectionDef fromLower = WktParser.parse(lower);
            ProjectionDef fromUpper = WktParser.parse(upper);

            assertEquals(6378137.0, fromLower.getA(), 0.0);
            assertEquals(298.257223563, fromLower.getRf(), 1e-12);
            assertEquals(fromUpper.getA(), fromLower.getA(), 0.0);
            assertEquals(fromUpper.getRf(), fromLower.getRf(), 0.0);
            assertEquals(fromUpper.getToMeter(), fromLower.getToMeter(), 0.0);
        }

        private String geogcs(String a, String rf, String degree) {
            return "GEOGCS[\"WGS 84\",DATUM[\"WGS_1984\",SPHEROID[\"WGS 84\"," + a + "," + rf
                    + "]],PRIMEM[\"Greenwich\",0],UNIT[\"degree\"," + degree + "]]";
        }
    }

    /** wkt-parser 1d9f9b8 and proj4js e2a6d3f: parentheses as delimiters. */
    @Nested
    class ParenthesesAsDelimiters {

        private static final String UTM_32N =
                "PROJCS[\"ETRS89 / UTM zone 32N\",GEOGCS[\"ETRS89\","
                + "DATUM[\"European_Terrestrial_Reference_System_1989\","
                + "SPHEROID[\"GRS 1980\",6378137,298.257222101]],PRIMEM[\"Greenwich\",0],"
                + "UNIT[\"degree\",0.0174532925199433]],PROJECTION[\"Transverse_Mercator\"],"
                + "PARAMETER[\"latitude_of_origin\",0],PARAMETER[\"central_meridian\",9],"
                + "PARAMETER[\"scale_factor\",0.9996],PARAMETER[\"false_easting\",500000],"
                + "PARAMETER[\"false_northing\",0],UNIT[\"metre\",1]]";

        private String withParentheses(String wkt) {
            return wkt.replace('[', '(').replace(']', ')');
        }

        @Test
        void tokenizerReadsParenthesesLikeBrackets() {
            assertEquals(WktParser.parseToAst(UTM_32N),
                    WktParser.parseToAst(withParentheses(UTM_32N)));
        }

        @Test
        void parenthesesInsideAQuotedNameAreText() {
            List<Object> ast = WktParser.parseToAst(
                    "PROJCS(\"NAD83 / Kentucky (ftUS)\",UNIT(\"US survey foot\",0.3048006))");

            assertEquals("NAD83 / Kentucky (ftUS)", ast.get(1));
        }

        @Test
        void projectsThroughWkt1WrittenWithParentheses() {
            double[] point = {9.5, 53.5};

            assertArrayEquals(Proj4.proj4(UTM_32N, point),
                    Proj4.proj4(withParentheses(UTM_32N), point), 0.0);
        }

        @Test
        void recognisesAKeywordFollowedByAParenthesisAsWkt() {
            assertTrue(WktParser.isWkt(withParentheses(UTM_32N)));
            assertTrue(WktParser.isWkt("GEOGCS (\"WGS 84\")"));
        }

        @Test
        void aParenthesisElsewhereDoesNotMakeAStringWkt() {
            assertFalse(WktParser.isWkt("+proj=longlat +ellps=GRS80 +title=NAD83(HARN)"));
            assertFalse(WktParser.isWkt("title=NAD83(HARN) +proj=longlat +ellps=GRS80"));
            assertFalse(WktParser.isWkt("NAD83 (HARN) / Texas Centric"));
            assertFalse(WktParser.isWkt("EPSG:4326"));
        }

        @Test
        void anUnregisteredNameWithAParenthesisIsStillRejected() {
            assertThrows(IllegalArgumentException.class, () -> new Proj("NAD83(HARN)"));
            assertThrows(IllegalArgumentException.class,
                    () -> new Proj("NAD83 (HARN) / Texas Centric"));
        }

        @Test
        void aRegisteredNameWithAParenthesisIsLookedUpNotParsed() {
            Defs.set("NAD83(HARN)", "+proj=longlat +ellps=GRS80 +no_defs");
            try {
                Proj proj = new Proj("NAD83(HARN)");

                assertEquals("longlat", proj.getParams().projName);
                assertEquals(298.257222101, proj.getParams().rf, 1e-9);
            } finally {
                Defs.remove("NAD83(HARN)");
            }
        }
    }

    /** wkt-parser 6d0e49c: WKT2 keywords are case insensitive. */
    @Nested
    class CaseInsensitiveWkt2Keywords {

        private static final String GEOGCRS =
                "GEOGCRS[\"WGS 84\",DATUM[\"World Geodetic System 1984\","
                + "ELLIPSOID[\"WGS 84\",6378137,298.257223563,LENGTHUNIT[\"metre\",1]]],"
                + "PRIMEM[\"Greenwich\",0,ANGLEUNIT[\"degree\",0.0174532925199433]],"
                + "CS[ellipsoidal,2],AXIS[\"geodetic latitude (Lat)\",north,ORDER[1],"
                + "ANGLEUNIT[\"degree\",0.0174532925199433]],"
                + "AXIS[\"geodetic longitude (Lon)\",east,ORDER[2],"
                + "ANGLEUNIT[\"degree\",0.0174532925199433]],ID[\"EPSG\",4326]]";

        /** Lower-cases every keyword, leaving quoted text and enumerated values alone. */
        private String withKeywords(String wkt, boolean lower) {
            java.util.regex.Matcher matcher =
                    java.util.regex.Pattern.compile("([A-Za-z_]+)\\[").matcher(wkt);
            StringBuffer out = new StringBuffer();
            while (matcher.find()) {
                String keyword = matcher.group(1);
                String cased = lower
                        ? keyword.toLowerCase()
                        : keyword.charAt(0) + keyword.substring(1).toLowerCase();
                matcher.appendReplacement(out, cased + "[");
            }
            matcher.appendTail(out);
            return out.toString();
        }

        @Test
        void lowerCaseKeywordsParseLikeUpperCaseOnes() {
            ProjectionDef upper = WktParser.parse(GEOGCRS);
            ProjectionDef lower = WktParser.parse(withKeywords(GEOGCRS, true));

            assertEquals("longlat", lower.getProjName());
            assertEquals(upper.getA(), lower.getA());
            assertEquals(upper.getRf(), lower.getRf());
            assertEquals(upper.getAxis(), lower.getAxis());
            assertEquals(upper.getUnits(), lower.getUnits());
            assertEquals(upper.getTitle(), lower.getTitle());
        }

        @Test
        void mixedCaseKeywordsParseLikeUpperCaseOnes() {
            ProjectionDef upper = WktParser.parse(GEOGCRS);
            ProjectionDef mixed = WktParser.parse(withKeywords(GEOGCRS, false));

            assertEquals("longlat", mixed.getProjName());
            assertEquals(upper.getA(), mixed.getA());
            assertEquals(upper.getAxis(), mixed.getAxis());
        }

        @Test
        void theSyntaxTreeHandedToTheBuilderIsNotModified() {
            List<Object> ast = WktParser.parseToAst(withKeywords(GEOGCRS, true));

            ProjJsonBuilder.build(ast);

            assertEquals("geogcrs", ast.get(0));
        }
    }

    /** wkt-parser 087d1e3: the alternative WKT2 keywords. */
    @Nested
    class AlternativeWkt2Keywords {

        /** WKT2:2015 simplified: plain UNIT keywords, so only the CRS keyword says WKT2. */
        private String simplified(String crs, String datum, String ellipsoid, String primem) {
            return crs + "[\"WGS 84\"," + datum + "[\"World Geodetic System 1984\","
                    + ellipsoid + "[\"WGS 84\",6378137,298.257223563]],"
                    + primem + "[\"Greenwich\",0],"
                    + "CS[ellipsoidal,2],AXIS[\"latitude\",north],AXIS[\"longitude\",east],"
                    + "UNIT[\"degree\",0.0174532925199433]]";
        }

        @Test
        void aGeographicCrsMayUseEveryAlternativeKeyword() {
            ProjectionDef preferred =
                    WktParser.parse(simplified("GEOGCRS", "DATUM", "ELLIPSOID", "PRIMEM"));
            ProjectionDef alternative = WktParser.parse(
                    simplified("GEOGRAPHICCRS", "TRF", "SPHEROID", "PRIMEMERIDIAN"));

            assertEquals("longlat", alternative.getProjName());
            assertEquals(6378137.0, alternative.getA(), 0.0);
            assertEquals(298.257223563, alternative.getRf(), 0.0);
            assertEquals(preferred.getAxis(), alternative.getAxis());
            assertEquals(preferred.getUnits(), alternative.getUnits());
        }

        @Test
        void geodeticDatumIsAnAlternativeForDatum() {
            ProjectionDef def = WktParser.parse(
                    simplified("GEODETICCRS", "GEODETICDATUM", "ELLIPSOID", "PRIMEM"));

            assertEquals("longlat", def.getProjName());
            assertEquals(6378137.0, def.getA(), 0.0);
        }

        @Test
        void alternativeKeywordsAreCaseInsensitiveToo() {
            ProjectionDef def = WktParser.parse(
                    simplified("GeographicCrs", "Trf", "Spheroid", "PrimeMeridian"));

            assertEquals("longlat", def.getProjName());
            assertEquals(6378137.0, def.getA(), 0.0);
        }

        @Test
        void theAlternativeCrsKeywordsMarkADocumentAsWkt2() {
            assertTrue(WktParser.isWkt2(
                    simplified("GEOGRAPHICCRS", "DATUM", "ELLIPSOID", "PRIMEM")));
            assertTrue(WktParser.isWkt2(
                    simplified("GEODETICCRS", "DATUM", "ELLIPSOID", "PRIMEM")));
            assertTrue(WktParser.isWkt2("PROJECTEDCRS[\"x\",BASEGEODCRS[\"y\"]]"));
        }

        @Test
        void projectionIsAnAlternativeForMethod() {
            String wkt = "PROJECTEDCRS[\"WGS 84 / UTM zone 32N\","
                    + "BASEGEOGCRS[\"WGS 84\",TRF[\"World Geodetic System 1984\","
                    + "SPHEROID[\"WGS 84\",6378137,298.257223563,LENGTHUNIT[\"metre\",1]]],"
                    + "PRIMEMERIDIAN[\"Greenwich\",0,ANGLEUNIT[\"degree\",0.0174532925199433]]],"
                    + "CONVERSION[\"UTM zone 32N\",PROJECTION[\"Transverse Mercator\","
                    + "ID[\"EPSG\",9807]],"
                    + "PARAMETER[\"Latitude of natural origin\",0,"
                    + "ANGLEUNIT[\"degree\",0.0174532925199433]],"
                    + "PARAMETER[\"Longitude of natural origin\",9,"
                    + "ANGLEUNIT[\"degree\",0.0174532925199433]],"
                    + "PARAMETER[\"Scale factor at natural origin\",0.9996,SCALEUNIT[\"unity\",1]],"
                    + "PARAMETER[\"False easting\",500000,LENGTHUNIT[\"metre\",1]],"
                    + "PARAMETER[\"False northing\",0,LENGTHUNIT[\"metre\",1]]],"
                    + "CS[Cartesian,2],AXIS[\"(E)\",east,ORDER[1],LENGTHUNIT[\"metre\",1]],"
                    + "AXIS[\"(N)\",north,ORDER[2],LENGTHUNIT[\"metre\",1]]]";

            ProjectionDef def = WktParser.parse(wkt);

            assertEquals("Transverse Mercator", def.getProjName());
            assertEquals(0.9996, def.getK0(), 0.0);
            assertEquals(Math.toRadians(9), def.getLong0(), 1e-15);
            assertEquals(500000.0, def.getX0(), 0.0);
        }
    }

    /** wkt-parser bc9032e: WKT1-style parameter names in a WKT2 conversion. */
    @Nested
    class Wkt1StyleParameterNamesInWkt2 {

        private static final String DEGREE = "ANGLEUNIT[\"degree\",0.0174532925199433]";
        private static final String METRE = "LENGTHUNIT[\"metre\",1]";

        private String projected(String method, String... parameters) {
            return "PROJCRS[\"Local\",BASEGEOGCRS[\"WGS 84\","
                    + "DATUM[\"World Geodetic System 1984\","
                    + "ELLIPSOID[\"WGS 84\",6378137,298.257223563," + METRE + "]],"
                    + "PRIMEM[\"Greenwich\",0," + DEGREE + "]],"
                    + "CONVERSION[\"Local\",METHOD[\"" + method + "\"],"
                    + String.join(",", parameters) + "],"
                    + "CS[Cartesian,2],AXIS[\"e\",east,ORDER[1]," + METRE + "],"
                    + "AXIS[\"n\",north,ORDER[2]," + METRE + "]]";
        }

        private String angle(String name, double degrees) {
            return "PARAMETER[\"" + name + "\"," + degrees + "," + DEGREE + "]";
        }

        private String scale(String name, double value) {
            return "PARAMETER[\"" + name + "\"," + value + ",SCALEUNIT[\"unity\",1]]";
        }

        @Test
        void readsTheOriginAndScaleOfATransverseMercator() {
            ProjectionDef def = WktParser.parse(projected("Transverse_Mercator",
                    angle("central_meridian", 10.4521),
                    angle("latitude_of_origin", 51.2763),
                    scale("scale_factor", 1.0000124)));

            assertEquals(Math.toRadians(10.4521), def.getLong0(), 1e-15);
            assertEquals(Math.toRadians(51.2763), def.getLat0(), 1e-15);
            assertEquals(1.0000124, def.getK0(), 0.0);
            assertTrue(def.isK0Specified());
        }

        @Test
        void readsTheProjectionCentre() {
            ProjectionDef def = WktParser.parse(projected("Hotine_Oblique_Mercator",
                    angle("latitude_of_center", 4),
                    angle("longitude_of_center", 115)));

            assertEquals(Math.toRadians(4), def.getLat0(), 1e-15);
            assertEquals(Math.toRadians(115), def.getLongc(), 1e-15);
        }

        @Test
        void readsTheStandardParallels() {
            ProjectionDef def = WktParser.parse(projected("Lambert_Conformal_Conic_2SP",
                    angle("latitude_of_origin", 41),
                    angle("central_meridian", -71.5),
                    angle("standard_parallel_1", 42.6833333333333),
                    angle("standard_parallel_2", 41.7166666666667)));

            assertEquals(Math.toRadians(42.6833333333333), def.getLat1(), 1e-15);
            assertEquals(Math.toRadians(41.7166666666667), def.getLat2(), 1e-15);
            assertEquals(Math.toRadians(41), def.getLat0(), 1e-15);
        }

        @Test
        void anEpsgNamedParameterWinsWhicheverComesFirst() {
            ProjectionDef epsgFirst = WktParser.parse(projected("Transverse Mercator",
                    angle("Longitude of natural origin", 9),
                    angle("central_meridian", 3),
                    scale("Scale factor at natural origin", 0.9996),
                    scale("scale_factor", 1)));
            ProjectionDef epsgLast = WktParser.parse(projected("Transverse Mercator",
                    angle("central_meridian", 3),
                    angle("Longitude of natural origin", 9),
                    scale("scale_factor", 1),
                    scale("Scale factor at natural origin", 0.9996)));

            assertEquals(Math.toRadians(9), epsgFirst.getLong0(), 1e-15);
            assertEquals(Math.toRadians(9), epsgLast.getLong0(), 1e-15);
            assertEquals(0.9996, epsgFirst.getK0(), 0.0);
            assertEquals(0.9996, epsgLast.getK0(), 0.0);
        }

        /** {@code projinfo EPSG:5514 -o WKT2:2019_SIMPLIFIED}: no parameter has a unit. */
        private static final String KROVAK_SIMPLIFIED =
                "PROJCRS[\"S-JTSK / Krovak East North\",BASEGEOGCRS[\"S-JTSK\","
                + "DATUM[\"System of the Unified Trigonometrical Cadastral Network\","
                + "ELLIPSOID[\"Bessel 1841\",6377397.155,299.1528128]],"
                + "UNIT[\"degree\",0.0174532925199433]],"
                + "CONVERSION[\"Krovak East North (Greenwich)\","
                + "METHOD[\"Krovak (North Orientated)\"],"
                + "PARAMETER[\"Latitude of projection centre\",49.5],"
                + "PARAMETER[\"Longitude of origin\",24.8333333333333],"
                + "PARAMETER[\"Co-latitude of cone axis\",30.2881397527778],"
                + "PARAMETER[\"Latitude of pseudo standard parallel\",78.5],"
                + "PARAMETER[\"Scale factor on pseudo standard parallel\",0.9999],"
                + "PARAMETER[\"False easting\",0],PARAMETER[\"False northing\",0]],"
                + "CS[Cartesian,2],AXIS[\"easting (X)\",east],AXIS[\"northing (Y)\",north],"
                + "UNIT[\"metre\",1],USAGE[SCOPE[\"GIS.\"],AREA[\"Czechia; Slovakia.\"],"
                + "BBOX[47.73,12.09,51.06,22.56]],ID[\"EPSG\",5514]]";

        /** {@code projinfo EPSG:5514 -o WKT2:2019}: every parameter has its unit. */
        private static final String KROVAK =
                "PROJCRS[\"S-JTSK / Krovak East North\",BASEGEOGCRS[\"S-JTSK\","
                + "DATUM[\"System of the Unified Trigonometrical Cadastral Network\","
                + "ELLIPSOID[\"Bessel 1841\",6377397.155,299.1528128," + METRE + "]],"
                + "PRIMEM[\"Greenwich\",0," + DEGREE + "],ID[\"EPSG\",4156]],"
                + "CONVERSION[\"Krovak East North (Greenwich)\","
                + "METHOD[\"Krovak (North Orientated)\",ID[\"EPSG\",1041]],"
                + "PARAMETER[\"Latitude of projection centre\",49.5," + DEGREE
                + ",ID[\"EPSG\",8811]],"
                + "PARAMETER[\"Longitude of origin\",24.8333333333333," + DEGREE
                + ",ID[\"EPSG\",8833]],"
                + "PARAMETER[\"Co-latitude of cone axis\",30.2881397527778," + DEGREE
                + ",ID[\"EPSG\",1036]],"
                + "PARAMETER[\"Latitude of pseudo standard parallel\",78.5," + DEGREE
                + ",ID[\"EPSG\",8818]],"
                + "PARAMETER[\"Scale factor on pseudo standard parallel\",0.9999,"
                + "SCALEUNIT[\"unity\",1],ID[\"EPSG\",8819]],"
                + "PARAMETER[\"False easting\",0," + METRE + ",ID[\"EPSG\",8806]],"
                + "PARAMETER[\"False northing\",0," + METRE + ",ID[\"EPSG\",8807]]],"
                + "CS[Cartesian,2],AXIS[\"easting (X)\",east,ORDER[1]," + METRE + "],"
                + "AXIS[\"northing (Y)\",north,ORDER[2]," + METRE + "],"
                + "USAGE[SCOPE[\"GIS.\"],AREA[\"Czechia; Slovakia.\"],"
                + "BBOX[47.73,12.09,51.06,22.56]],ID[\"EPSG\",5514]]";

        @Test
        void aScaleFactorNamedAfterAParallelIsNotAnAngle() {
            ProjectionDef simplified = WktParser.parse(KROVAK_SIMPLIFIED);
            ProjectionDef full = WktParser.parse(KROVAK);

            assertEquals(0.9999, simplified.getK0(), 0.0);
            assertEquals(full.getK0(), simplified.getK0(), 0.0);
            assertEquals(full.getLat0(), simplified.getLat0(), 1e-15);
            assertEquals(full.getLong0(), simplified.getLong0(), 1e-15);
            assertEquals(full.getLat1(), simplified.getLat1(), 1e-15);
            assertEquals(full.getAlpha(), simplified.getAlpha(), 1e-15);
        }

        @Test
        void theSimplifiedKrovakDefinitionProjectsLikeTheFullOne() {
            // The projection alone: without the base CRS identifier the simplified form
            // resolves another datum shift, which is not what is compared here
            double longitude = Math.toRadians(14.42);
            double latitude = Math.toRadians(50.09);

            org.datasyslab.proj4sedona.core.Point expected = new Proj(KROVAK).forward(
                    new org.datasyslab.proj4sedona.core.Point(longitude, latitude));
            org.datasyslab.proj4sedona.core.Point actual = new Proj(KROVAK_SIMPLIFIED).forward(
                    new org.datasyslab.proj4sedona.core.Point(longitude, latitude));

            // A scale read as an angle (0.9999 degrees in radians) shrinks the grid 57 times
            assertEquals(-742949.43, expected.x, 0.01);
            assertEquals(-1042796.97, expected.y, 0.01);
            assertEquals(expected.x, actual.x, 1e-9);
            assertEquals(expected.y, actual.y, 1e-9);
        }

        /**
         * Every conversion parameter name of the EPSG dataset (the conversion_param table
         * of PROJ 9.8.1's proj.db, EPSG v12.029) with the kind of unit its values have
         * there.
         */
        private final String[][] epsgConversionParameters = {
            {"1036", "Co-latitude of cone axis", "angle"},
            {"1038", "Ellipsoid scaling factor", "scale"},
            {"1039", "Projection plane origin height", "length"},
            {"8801", "Latitude of natural origin", "angle"},
            {"8802", "Longitude of natural origin", "angle"},
            {"8805", "Scale factor at natural origin", "scale"},
            {"8806", "False easting", "length"},
            {"8807", "False northing", "length"},
            {"8811", "Latitude of projection centre", "angle"},
            {"8812", "Longitude of projection centre", "angle"},
            {"8813", "Azimuth at projection centre", "angle"},
            {"8814", "Angle from Rectified to Skew Grid", "angle"},
            {"8815", "Scale factor at projection centre", "scale"},
            {"8816", "Easting at projection centre", "length"},
            {"8817", "Northing at projection centre", "length"},
            {"8818", "Latitude of pseudo standard parallel", "angle"},
            {"8819", "Scale factor on pseudo standard parallel", "scale"},
            {"8821", "Latitude of false origin", "angle"},
            {"8822", "Longitude of false origin", "angle"},
            {"8823", "Latitude of 1st standard parallel", "angle"},
            {"8824", "Latitude of 2nd standard parallel", "angle"},
            {"8826", "Easting at false origin", "length"},
            {"8827", "Northing at false origin", "length"},
            {"8828", "Spherical latitude of origin", "angle"},
            {"8829", "Spherical longitude of origin", "angle"},
            {"8830", "Initial longitude", "angle"},
            {"8831", "Zone width", "angle"},
            {"8832", "Latitude of standard parallel", "angle"},
            {"8833", "Longitude of origin", "angle"},
            {"8834", "Latitude of topocentric origin", "angle"},
            {"8835", "Longitude of topocentric origin", "angle"},
            {"8836", "Ellipsoidal height of topocentric origin", "length"},
            {"8837", "Geocentric X of topocentric origin", "length"},
            {"8838", "Geocentric Y of topocentric origin", "length"},
            {"8839", "Geocentric Z of topocentric origin", "length"},
            {"8840", "Viewpoint height", "length"},
        };

        /** The WKT1 and Esri spellings, and PROJ's own, that a WKT2 conversion may use. */
        private final String[][] otherConversionParameters = {
            {"central_meridian", "angle"},
            {"Central_Meridian", "angle"},
            {"latitude_of_origin", "angle"},
            {"Central_Parallel", "angle"},
            {"latitude_of_center", "angle"},
            {"longitude_of_center", "angle"},
            {"standard_parallel_1", "angle"},
            {"Standard_Parallel_2", "angle"},
            {"pseudo_standard_parallel_1", "angle"},
            {"azimuth", "angle"},
            {"rectified_grid_angle", "angle"},
            {"scale_factor", "scale"},
            {"Scale_Factor", "scale"},
            {"false_easting", "length"},
            {"False_Northing", "length"},
            {"satellite_height", "length"},
            {"Satellite Height", "length"},
            {"Height", "length"},
        };

        /**
         * The name of the unit a parameter without one is given in a WKT2 simplified
         * document whose angles are in grads and whose lengths are in feet, or "none".
         */
        private String inheritedUnit(String parameterName) {
            java.util.Map<String, Object> crs = WktParser.parseWkt2ToProjJson(
                    "PROJCRS[\"probe\",BASEGEODCRS[\"probe\",DATUM[\"probe\","
                    + "ELLIPSOID[\"probe\",6378137,298.257223563]],"
                    + "UNIT[\"grad\",0.0157079632679489]],"
                    + "CONVERSION[\"probe\",METHOD[\"probe\"],"
                    + "PARAMETER[\"" + parameterName + "\",1]],"
                    + "CS[Cartesian,2],AXIS[\"e\",east],AXIS[\"n\",north],"
                    + "UNIT[\"foot\",0.3048]]");
            java.util.Map<?, ?> conversion = (java.util.Map<?, ?>) crs.get("conversion");
            java.util.Map<?, ?> parameter =
                    (java.util.Map<?, ?>) ((List<?>) conversion.get("parameters")).get(0);
            Object unit = parameter.get("unit");
            return unit == null ? "none" : String.valueOf(((java.util.Map<?, ?>) unit).get("name"));
        }

        private String unitOfKind(String kind) {
            return "angle".equals(kind) ? "grad" : "length".equals(kind) ? "foot" : "unity";
        }

        @Test
        void everyEpsgConversionParameterInheritsTheUnitOfItsKind() {
            List<String> wrong = new java.util.ArrayList<>();
            for (String[] parameter : epsgConversionParameters) {
                String inherited = inheritedUnit(parameter[1]);
                if (!unitOfKind(parameter[2]).equals(inherited)) {
                    wrong.add("EPSG:" + parameter[0] + " " + parameter[1] + " is a "
                            + parameter[2] + " but inherits " + inherited);
                }
            }

            assertEquals(36, epsgConversionParameters.length);
            assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        }

        @Test
        void theOtherSpellingsInheritTheUnitOfTheirKindToo() {
            List<String> wrong = new java.util.ArrayList<>();
            for (String[] parameter : otherConversionParameters) {
                String inherited = inheritedUnit(parameter[0]);
                if (!unitOfKind(parameter[1]).equals(inherited)) {
                    wrong.add(parameter[0] + " is a " + parameter[1] + " but inherits "
                            + inherited);
                }
            }

            assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        }

        @Test
        void aParameterOfNoKnownKindInheritsNoUnit() {
            assertEquals("none", inheritedUnit("Auxiliary_Sphere_Type"));
        }

        @Test
        void takesTheAngularUnitOfASimplifiedDocument() {
            // WKT2 simplified: parameters carry no unit of their own
            String wkt = "PROJCRS[\"Local\",BASEGEODCRS[\"WGS 84\","
                    + "DATUM[\"World Geodetic System 1984\","
                    + "ELLIPSOID[\"WGS 84\",6378137,298.257223563]],"
                    + "UNIT[\"degree\",0.0174532925199433]],"
                    + "CONVERSION[\"Local\",METHOD[\"Lambert_Conformal_Conic_2SP\"],"
                    + "PARAMETER[\"latitude_of_origin\",41],"
                    + "PARAMETER[\"central_meridian\",-71.5],"
                    + "PARAMETER[\"standard_parallel_1\",42.5],"
                    + "PARAMETER[\"standard_parallel_2\",41.5],"
                    + "PARAMETER[\"scale_factor\",1]],"
                    + "CS[Cartesian,2],AXIS[\"e\",east],AXIS[\"n\",north],UNIT[\"metre\",1]]";

            ProjectionDef def = WktParser.parse(wkt);

            assertEquals(Math.toRadians(-71.5), def.getLong0(), 1e-15);
            assertEquals(Math.toRadians(41), def.getLat0(), 1e-15);
            assertEquals(Math.toRadians(42.5), def.getLat1(), 1e-15);
            assertEquals(Math.toRadians(41.5), def.getLat2(), 1e-15);
        }
    }

    /** wkt-parser 0fd085c: WKT1 projection parameters are in the GEOGCS angular unit. */
    @Nested
    class Wkt1ParametersInTheGeographicUnit {

        private static final String GRAD = "UNIT[\"grad\",0.0157079632679489]";

        private String ntfParis(String unit, String projection, String... parameters) {
            return "PROJCS[\"NTF (Paris) / Lambert zone II\",GEOGCS[\"NTF (Paris)\","
                    + "DATUM[\"Nouvelle_Triangulation_Francaise_Paris\","
                    + "SPHEROID[\"Clarke 1880 (IGN)\",6378249.2,293.466021293627]],"
                    + "PRIMEM[\"Paris\",2.33722917]," + unit + "],"
                    + "PROJECTION[\"" + projection + "\"],"
                    + String.join(",", parameters) + ",UNIT[\"metre\",1]]";
        }

        private String parameter(String name, double value) {
            return "PARAMETER[\"" + name + "\"," + value + "]";
        }

        @Test
        void aLatitudeInGradsIsConvertedFromGrads() {
            ProjectionDef def = WktParser.parse(ntfParis(GRAD, "Lambert_Conformal_Conic_1SP",
                    parameter("latitude_of_origin", 52), parameter("central_meridian", 0),
                    parameter("scale_factor", 0.99987742),
                    parameter("false_easting", 600000), parameter("false_northing", 2200000)));

            // 52 grad = 46.8 degrees, as PROJ reads it (+lat_0=46.8)
            assertEquals(Math.toRadians(46.8), def.getLat0(), 1e-12);
            assertEquals(0.0, def.getLong0(), 0.0);
            // the false origin stays in the projected unit and the meridian in degrees
            assertEquals(600000.0, def.getX0(), 0.0);
            assertEquals(Math.toRadians(2.33722917), def.getFromGreenwich(), 1e-12);
        }

        @Test
        void everyAngularParameterIsConverted() {
            ProjectionDef def = WktParser.parse(ntfParis(GRAD, "Hotine_Oblique_Mercator",
                    parameter("latitude_of_center", 40), parameter("longitude_of_center", 20),
                    parameter("azimuth", 60), parameter("rectified_grid_angle", 60),
                    parameter("standard_parallel_1", 50), parameter("standard_parallel_2", 30),
                    parameter("scale_factor", 1),
                    parameter("false_easting", 0), parameter("false_northing", 0)));

            assertEquals(Math.toRadians(36), def.getLat0(), 1e-12);
            assertEquals(Math.toRadians(18), def.getLongc(), 1e-12);
            assertEquals(Math.toRadians(54), def.getAlpha(), 1e-12);
            assertEquals(Math.toRadians(54), def.getRectifiedGridAngle(), 1e-12);
            assertEquals(Math.toRadians(45), def.getLat1(), 1e-12);
            assertEquals(Math.toRadians(27), def.getLat2(), 1e-12);
        }

        @Test
        void aDegreeWrittenWithFewerDigitsIsStillExactlyADegree() {
            // 49 * 0.01745329251994328 differs from 49 degrees in radians in its last bits
            ProjectionDef def = WktParser.parse(ntfParis(
                    "UNIT[\"degree\",0.01745329251994328]", "Lambert_Conformal_Conic_1SP",
                    parameter("latitude_of_origin", 49), parameter("central_meridian", 3),
                    parameter("scale_factor", 1),
                    parameter("false_easting", 0), parameter("false_northing", 0)));

            assertEquals(WktUtils.d2r(49), def.getLat0(), 0.0);
            assertEquals(WktUtils.d2r(3), def.getLong0(), 0.0);
        }

        @Test
        void projectsLikeTheEquivalentProjString() {
            String wkt = ntfParis(GRAD, "Lambert_Conformal_Conic_1SP",
                    parameter("latitude_of_origin", 52), parameter("central_meridian", 0),
                    parameter("scale_factor", 0.99987742),
                    parameter("false_easting", 600000), parameter("false_northing", 2200000));
            // projinfo -o PROJ gives this for the WKT above
            String proj = "+proj=lcc +lat_1=46.8 +lat_0=46.8 +lon_0=0 +k_0=0.99987742 "
                    + "+x_0=600000 +y_0=2200000 +ellps=clrk80ign +pm=paris +units=m +no_defs";
            Point lonLat = new Point(Math.toRadians(2.5), Math.toRadians(47.0));

            Point fromWkt = new Proj(wkt).forward(lonLat);
            Point fromProj = new Proj(proj).forward(lonLat);

            assertEquals(fromProj.x, fromWkt.x, 1e-6);
            assertEquals(fromProj.y, fromWkt.y, 1e-6);
        }
    }

    /**
     * wkt-parser 6a5ceff, 86d202b, 898b875: the standard parallel of Equidistant
     * Cylindrical is its latitude of true scale, not its latitude of origin.
     */
    @Nested
    class EquidistantCylindricalStandardParallel {

        private static final String DEGREE = "ANGLEUNIT[\"degree\",0.0174532925199433]";
        private static final String METRE = "LENGTHUNIT[\"metre\",1]";

        private String wkt1(String projection, String... parameters) {
            return "PROJCS[\"World\",GEOGCS[\"GCS_Sphere\",DATUM[\"D_Sphere\","
                    + "SPHEROID[\"Sphere\",6371000.0,0.0]],PRIMEM[\"Greenwich\",0.0],"
                    + "UNIT[\"Degree\",0.0174532925199433]],PROJECTION[\"" + projection + "\"],"
                    + String.join(",", parameters) + ",UNIT[\"Meter\",1.0]]";
        }

        private String wkt2(String method, String... parameters) {
            return "PROJCRS[\"World\",BASEGEOGCRS[\"Sphere\",DATUM[\"Sphere\","
                    + "ELLIPSOID[\"Sphere\",6371000,0," + METRE + "]],"
                    + "PRIMEM[\"Greenwich\",0," + DEGREE + "]],"
                    + "CONVERSION[\"World\",METHOD[\"" + method + "\"],"
                    + String.join(",", parameters) + "],"
                    + "CS[Cartesian,2],AXIS[\"(E)\",east,ORDER[1]," + METRE + "],"
                    + "AXIS[\"(N)\",north,ORDER[2]," + METRE + "]]";
        }

        private String wkt1Parameter(String name, double value) {
            return "PARAMETER[\"" + name + "\"," + value + "]";
        }

        private String wkt2Angle(String name, double degrees) {
            return "PARAMETER[\"" + name + "\"," + degrees + "," + DEGREE + "]";
        }

        private String projJson(String method, String parameterName, double degrees) {
            return "{\"type\":\"ProjectedCRS\",\"name\":\"World\",\"base_crs\":{"
                    + "\"type\":\"GeographicCRS\",\"name\":\"Sphere\",\"datum\":{"
                    + "\"type\":\"GeodeticReferenceFrame\",\"name\":\"Sphere\","
                    + "\"ellipsoid\":{\"name\":\"Sphere\",\"radius\":6371000}},"
                    + "\"coordinate_system\":{\"subtype\":\"ellipsoidal\",\"axis\":["
                    + "{\"name\":\"Longitude\",\"abbreviation\":\"lon\","
                    + "\"direction\":\"east\",\"unit\":\"degree\"},"
                    + "{\"name\":\"Latitude\",\"abbreviation\":\"lat\","
                    + "\"direction\":\"north\",\"unit\":\"degree\"}]}},"
                    + "\"conversion\":{\"name\":\"World\",\"method\":{\"name\":\"" + method
                    + "\"},\"parameters\":[{\"name\":\"" + parameterName + "\",\"value\":"
                    + degrees + ",\"unit\":\"degree\"},"
                    + "{\"name\":\"Longitude of natural origin\",\"value\":0,"
                    + "\"unit\":\"degree\"}]},"
                    + "\"coordinate_system\":{\"subtype\":\"Cartesian\",\"axis\":["
                    + "{\"name\":\"Easting\",\"abbreviation\":\"E\","
                    + "\"direction\":\"east\",\"unit\":\"metre\"},"
                    + "{\"name\":\"Northing\",\"abbreviation\":\"N\","
                    + "\"direction\":\"north\",\"unit\":\"metre\"}]}}";
        }

        @Test
        void wkt1StandardParallelIsNotTheLatitudeOfOrigin() {
            for (String projection : new String[]{
                    "Equidistant_Cylindrical", "Equirectangular",
                    "Equidistant_Cylindrical_Ellipsoidal"}) {
                ProjectionDef def = WktParser.parse(wkt1(projection,
                        wkt1Parameter("False_Easting", 0), wkt1Parameter("False_Northing", 0),
                        wkt1Parameter("Central_Meridian", 0),
                        wkt1Parameter("Standard_Parallel_1", 30)));

                assertEquals(Math.toRadians(30), def.getLatTs(), 1e-15, projection);
                assertNull(def.getLat0(), projection);
                assertNull(def.getLat1(), projection);
            }
        }

        @Test
        void wkt1KeepsAnExplicitLatitudeOfOriginBesideTheStandardParallel() {
            ProjectionDef def = WktParser.parse(wkt1("Equirectangular",
                    wkt1Parameter("standard_parallel_1", 30),
                    wkt1Parameter("latitude_of_origin", 10),
                    wkt1Parameter("central_meridian", 15)));

            assertEquals(Math.toRadians(30), def.getLatTs(), 1e-15);
            assertEquals(Math.toRadians(10), def.getLat0(), 1e-15);
        }

        @Test
        void wkt2StandardParallelIsNotTheLatitudeOfOrigin() {
            for (String method : new String[]{
                    "Equidistant Cylindrical", "Equidistant Cylindrical (Spherical)"}) {
                ProjectionDef def = WktParser.parse(wkt2(method,
                        wkt2Angle("Latitude of 1st standard parallel", 30),
                        wkt2Angle("Longitude of natural origin", 0)));

                assertEquals(Math.toRadians(30), def.getLatTs(), 1e-15, method);
                assertNull(def.getLat0(), method);
                assertNull(def.getLat1(), method);
            }
        }

        @Test
        void projJsonStandardParallelIsNotTheLatitudeOfOrigin() {
            ProjectionDef def = parseProjJson(
                    projJson("Equidistant Cylindrical", "Latitude of 1st standard parallel", 30));

            assertEquals(Math.toRadians(30), def.getLatTs(), 1e-15);
            assertNull(def.getLat0());
        }

        @Test
        void aLatitudeOfOriginAloneIsNotAStandardParallel() {
            ProjectionDef fromJson = parseProjJson(
                    projJson("Equidistant Cylindrical", "Latitude of natural origin", 10));
            ProjectionDef fromWkt1 = WktParser.parse(wkt1("Equirectangular",
                    wkt1Parameter("latitude_of_origin", 10),
                    wkt1Parameter("central_meridian", 0)));

            assertEquals(Math.toRadians(10), fromJson.getLat0(), 1e-15);
            assertNull(fromJson.getLatTs());
            assertEquals(Math.toRadians(10), fromWkt1.getLat0(), 1e-15);
            assertNull(fromWkt1.getLatTs());
        }

        @Test
        void theEquatorProjectsToTheOriginOnASphere() {
            // cs2cs: +proj=eqc +lat_ts=30 +R=6371000 maps (0, 0) to (0, 0)
            String esri = wkt1("Equidistant_Cylindrical",
                    wkt1Parameter("False_Easting", 0), wkt1Parameter("False_Northing", 0),
                    wkt1Parameter("Central_Meridian", 0),
                    wkt1Parameter("Standard_Parallel_1", 30));
            String iso = wkt2("Equidistant Cylindrical",
                    wkt2Angle("Latitude of 1st standard parallel", 30),
                    wkt2Angle("Longitude of natural origin", 0));
            Proj reference = new Proj("+proj=eqc +lat_ts=30 +R=6371000 +units=m +no_defs");
            Point somewhere = new Point(Math.toRadians(10), Math.toRadians(20));
            Point expected = reference.forward(new Point(somewhere.x, somewhere.y));

            for (String definition : new String[]{esri, iso}) {
                Proj proj = new Proj(definition);
                Point origin = proj.forward(new Point(0, 0));
                Point projected = proj.forward(new Point(somewhere.x, somewhere.y));

                assertEquals(0.0, origin.x, 1e-9, definition);
                assertEquals(0.0, origin.y, 1e-9, definition);
                assertEquals(expected.x, projected.x, 1e-6, definition);
                assertEquals(expected.y, projected.y, 1e-6, definition);
            }
        }

        @Test
        void everyExportOfALoneStandardParallelKeepsTheOriginOnTheEquator() {
            Proj parsed = new Proj(wkt1("Equidistant_Cylindrical",
                    wkt1Parameter("False_Easting", 0), wkt1Parameter("False_Northing", 0),
                    wkt1Parameter("Central_Meridian", 0),
                    wkt1Parameter("Standard_Parallel_1", 30)));
            Proj reference = new Proj("+proj=eqc +lat_ts=30 +R=6371000 +units=m +no_defs");
            Point expected = reference.forward(
                    new Point(Math.toRadians(10), Math.toRadians(20)));

            for (String exported : new String[]{
                    CRSSerializer.toProjString(parsed), CRSSerializer.toWkt1(parsed),
                    CRSSerializer.toWkt2(parsed), CRSSerializer.toProjJson(parsed)}) {
                Point actual = new Proj(exported).forward(
                        new Point(Math.toRadians(10), Math.toRadians(20)));

                assertEquals(expected.x, actual.x, 1e-6, exported);
                assertEquals(expected.y, actual.y, 1e-6, exported);
            }
        }

        @Test
        void otherProjectionsStillTakeTheirOriginFromALoneStandardParallel() {
            ProjectionDef def = WktParser.parse(wkt1("Lambert_Conformal_Conic",
                    wkt1Parameter("Central_Meridian", 0),
                    wkt1Parameter("Standard_Parallel_1", 45),
                    wkt1Parameter("Scale_Factor", 1)));

            assertEquals(Math.toRadians(45), def.getLat0(), 1e-15);
            assertEquals(Math.toRadians(45), def.getLat1(), 1e-15);
        }
    }

    /** wkt-parser f079693, b157549: every height parameter maps to one h in metres. */
    @Nested
    class HeightParameters {

        private static final String DEGREE = "ANGLEUNIT[\"degree\",0.0174532925199433]";

        private String wkt1(String projection, String heightParameter, double height,
                            String unit) {
            return "PROJCS[\"Local\",GEOGCS[\"GCS_MAGNA\",DATUM[\"D_MAGNA\","
                    + "SPHEROID[\"GRS_1980\",6378137.0,298.257222101]],"
                    + "PRIMEM[\"Greenwich\",0.0],UNIT[\"Degree\",0.0174532925199433]],"
                    + "PROJECTION[\"" + projection + "\"],"
                    + "PARAMETER[\"False_Easting\",0],PARAMETER[\"False_Northing\",0],"
                    + "PARAMETER[\"Central_Meridian\",-74.1465916666667],"
                    + "PARAMETER[\"" + heightParameter + "\"," + height + "]," + unit + "]";
        }

        private String wkt2(String method, String heightParameter, double height,
                            String lengthUnit) {
            return "PROJCRS[\"Local\",BASEGEOGCRS[\"WGS 84\","
                    + "DATUM[\"World Geodetic System 1984\","
                    + "ELLIPSOID[\"WGS 84\",6378137,298.257223563,LENGTHUNIT[\"metre\",1]]],"
                    + "PRIMEM[\"Greenwich\",0," + DEGREE + "]],"
                    + "CONVERSION[\"Local\",METHOD[\"" + method + "\"],"
                    + "PARAMETER[\"Latitude of natural origin\",4.68," + DEGREE + "],"
                    + "PARAMETER[\"Longitude of natural origin\",-74.15," + DEGREE + "],"
                    + "PARAMETER[\"" + heightParameter + "\"," + height + "," + lengthUnit + "]],"
                    + "CS[Cartesian,2],AXIS[\"(E)\",east,ORDER[1],LENGTHUNIT[\"metre\",1]],"
                    + "AXIS[\"(N)\",north,ORDER[2],LENGTHUNIT[\"metre\",1]]]";
        }

        @Test
        void wkt1HeightIsReadInTheProjectedUnit() {
            // projinfo reads this Height as +h_0=2550
            ProjectionDef feet = WktParser.parse(wkt1("IGAC_Plano_Cartesiano", "Height",
                    8366.141732283464, "UNIT[\"Foot\",0.3048]"));
            ProjectionDef metres = WktParser.parse(wkt1("IGAC_Plano_Cartesiano", "Height",
                    2550, "UNIT[\"Meter\",1.0]"));

            assertEquals(2550.0, feet.getH(), 1e-9);
            assertEquals(2550.0, metres.getH(), 0.0);
        }

        @Test
        void wkt1SatelliteHeightIsReadInTheProjectedUnit() {
            // projinfo reads this satellite_height as +h=35785831
            ProjectionDef feet = WktParser.parse(wkt1("Geostationary_Satellite",
                    "satellite_height", 117407582.02099738, "UNIT[\"foot\",0.3048]"));
            ProjectionDef metres = WktParser.parse(wkt1("Geostationary_Satellite",
                    "satellite_height", 35785831, "UNIT[\"metre\",1]"));

            assertEquals(35785831.0, feet.getH(), 1e-6);
            assertEquals(35785831.0, metres.getH(), 0.0);
        }

        @Test
        void wkt1ExportWritesTheSatelliteHeightInTheProjectedUnit() {
            // projinfo -o WKT1:GDAL writes PARAMETER["satellite_height",117407582.020997]
            Proj feet = new Proj(
                    "+proj=geos +lon_0=0 +h=35785831 +ellps=WGS84 +units=ft +no_defs");

            String wkt1 = CRSSerializer.toWkt1(feet);
            ProjectionDef reparsed = WktParser.parse(wkt1);

            assertTrue(wkt1.contains("PARAMETER[\"satellite_height\",1.1740758202099"), wkt1);
            assertEquals(35785831.0, reparsed.getH(), 1e-6);
        }

        @Test
        void wkt2ProjectionPlaneOriginHeightMapsToH() {
            ProjectionDef metres = WktParser.parse(wkt2("Colombia Urban",
                    "Projection plane origin height", 2550, "LENGTHUNIT[\"metre\",1]"));
            ProjectionDef feet = WktParser.parse(wkt2("Colombia Urban",
                    "Projection plane origin height", 8366.141732283464,
                    "LENGTHUNIT[\"foot\",0.3048]"));

            assertEquals(2550.0, metres.getH(), 0.0);
            assertEquals(2550.0, feet.getH(), 1e-9);
        }

        @Test
        void wkt2ViewpointHeightMapsToH() {
            ProjectionDef def = WktParser.parse(wkt2("Vertical Perspective",
                    "Viewpoint height", 35785831, "LENGTHUNIT[\"metre\",1]"));

            assertEquals(35785831.0, def.getH(), 0.0);
        }

        @Test
        void wkt2SatelliteHeightStillMapsToH() {
            ProjectionDef def = WktParser.parse(wkt2("Geostationary Satellite (Sweep Y)",
                    "Satellite Height", 35785.831, "LENGTHUNIT[\"kilometre\",1000]"));

            assertEquals(35785831.0, def.getH(), 1e-6);
        }
    }

    /** wkt-parser 15d3733: a compound CRS is read through its horizontal CRS. */
    @Nested
    class CompoundCrs {

        private static final String WKT1_HORIZONTAL =
                "PROJCS[\"NAD83 / Texas North Central\",GEOGCS[\"NAD83\","
                + "DATUM[\"North_American_Datum_1983\","
                + "SPHEROID[\"GRS 1980\",6378137,298.257222101004]],"
                + "PRIMEM[\"Greenwich\",0],UNIT[\"degree\",0.0174532925199433]],"
                + "PROJECTION[\"Lambert_Conformal_Conic_2SP\"],"
                + "PARAMETER[\"latitude_of_origin\",31.6666666666667],"
                + "PARAMETER[\"central_meridian\",-98.5],"
                + "PARAMETER[\"standard_parallel_1\",32.1333333333333],"
                + "PARAMETER[\"standard_parallel_2\",33.9666666666667],"
                + "PARAMETER[\"false_easting\",1968500],"
                + "PARAMETER[\"false_northing\",6561666.66666667],"
                + "UNIT[\"US survey foot\",0.304800609601219],"
                + "AXIS[\"Easting\",EAST],AXIS[\"Northing\",NORTH],"
                + "AUTHORITY[\"EPSG\",\"32138\"]]";
        private static final String WKT1_GEOGRAPHIC =
                "GEOGCS[\"NAD83\",DATUM[\"North_American_Datum_1983\","
                + "SPHEROID[\"GRS 1980\",6378137,298.257222101004]],"
                + "PRIMEM[\"Greenwich\",0],UNIT[\"degree\",0.0174532925199433],"
                + "AUTHORITY[\"EPSG\",\"4269\"]]";
        private static final String WKT1_VERTICAL =
                "VERT_CS[\"NAVD88 height (ftUS)\","
                + "VERT_DATUM[\"North American Vertical Datum 1988\",2005],"
                + "UNIT[\"US survey foot\",0.304800609601219],AXIS[\"Up\",UP],"
                + "AUTHORITY[\"EPSG\",\"6360\"]]";

        private static final String DEGREE = "ANGLEUNIT[\"degree\",0.0174532925199433]";
        private static final String METRE = "LENGTHUNIT[\"metre\",1]";
        private static final String WKT2_GEOGRAPHIC_BODY =
                "\"WGS 84\",DATUM[\"World Geodetic System 1984\","
                + "ELLIPSOID[\"WGS 84\",6378137,298.257223563," + METRE + "]],"
                + "PRIMEM[\"Greenwich\",0," + DEGREE + "]";
        private static final String WKT2_HORIZONTAL =
                "PROJCRS[\"WGS 84 / UTM zone 32N\",BASEGEOGCRS[" + WKT2_GEOGRAPHIC_BODY
                + ",ID[\"EPSG\",4326]],CONVERSION[\"UTM zone 32N\","
                + "METHOD[\"Transverse Mercator\",ID[\"EPSG\",9807]],"
                + "PARAMETER[\"Latitude of natural origin\",0," + DEGREE + "],"
                + "PARAMETER[\"Longitude of natural origin\",9," + DEGREE + "],"
                + "PARAMETER[\"Scale factor at natural origin\",0.9996,SCALEUNIT[\"unity\",1]],"
                + "PARAMETER[\"False easting\",500000," + METRE + "],"
                + "PARAMETER[\"False northing\",0," + METRE + "]],"
                + "CS[Cartesian,2],AXIS[\"(E)\",east,ORDER[1]," + METRE + "],"
                + "AXIS[\"(N)\",north,ORDER[2]," + METRE + "],ID[\"EPSG\",32632]]";
        private static final String WKT2_GEOGRAPHIC =
                "GEOGCRS[" + WKT2_GEOGRAPHIC_BODY + ",CS[ellipsoidal,2],"
                + "AXIS[\"geodetic latitude (Lat)\",north,ORDER[1]," + DEGREE + "],"
                + "AXIS[\"geodetic longitude (Lon)\",east,ORDER[2]," + DEGREE + "],"
                + "ID[\"EPSG\",4326]]";
        private static final String WKT2_VERTICAL =
                "VERTCRS[\"EGM96 height\",VDATUM[\"EGM96 geoid\"],CS[vertical,1],"
                + "AXIS[\"gravity-related height (H)\",up," + METRE + "],ID[\"EPSG\",5773]]";

        private void assertSameDefinition(ProjectionDef expected, ProjectionDef actual) {
            assertEquals(expected.getProjName(), actual.getProjName());
            assertEquals(expected.getTitle(), actual.getTitle());
            assertEquals(expected.getSrsCode(), actual.getSrsCode());
            assertEquals(expected.getDatumCode(), actual.getDatumCode());
            assertEquals(expected.getA(), actual.getA());
            assertEquals(expected.getRf(), actual.getRf());
            assertEquals(expected.getLat0(), actual.getLat0());
            assertEquals(expected.getLat1(), actual.getLat1());
            assertEquals(expected.getLat2(), actual.getLat2());
            assertEquals(expected.getLong0(), actual.getLong0());
            assertEquals(expected.getK0(), actual.getK0());
            assertEquals(expected.getX0(), actual.getX0());
            assertEquals(expected.getY0(), actual.getY0());
            assertEquals(expected.getUnits(), actual.getUnits());
            assertEquals(expected.getToMeter(), actual.getToMeter());
            assertEquals(expected.getAxis(), actual.getAxis());
        }

        @Test
        void wkt1CompoundCsIsItsProjectedCs() {
            ProjectionDef compound = WktParser.parse("COMPD_CS[\"NAD83 / Texas North Central"
                    + " + NAVD88 height (ftUS)\"," + WKT1_HORIZONTAL + "," + WKT1_VERTICAL
                    + ",AUTHORITY[\"EPSG\",\"9999\"]]");

            assertEquals("Lambert_Conformal_Conic_2SP", compound.getProjName());
            assertEquals("EPSG:32138", compound.getTitle());
            assertSameDefinition(WktParser.parse(WKT1_HORIZONTAL), compound);
        }

        @Test
        void wkt1CompoundCsIsItsGeographicCs() {
            ProjectionDef compound = WktParser.parse("COMPD_CS[\"NAD83 + NAVD88 height\","
                    + WKT1_GEOGRAPHIC + "," + WKT1_VERTICAL + "]");

            assertEquals("longlat", compound.getProjName());
            assertSameDefinition(WktParser.parse(WKT1_GEOGRAPHIC), compound);
        }

        @Test
        void wkt2CompoundCrsIsItsProjectedCrs() {
            ProjectionDef compound = WktParser.parse("COMPOUNDCRS[\"WGS 84 / UTM zone 32N"
                    + " + EGM96 height\"," + WKT2_HORIZONTAL + "," + WKT2_VERTICAL
                    + ",ID[\"EPSG\",9999]]");

            assertEquals("Transverse Mercator", compound.getProjName());
            assertEquals("EPSG:32632", compound.getTitle());
            assertSameDefinition(WktParser.parse(WKT2_HORIZONTAL), compound);
        }

        @Test
        void wkt2CompoundCrsIsItsGeographicCrs() {
            ProjectionDef compound = WktParser.parse("COMPOUNDCRS[\"WGS 84 + EGM96 height\","
                    + WKT2_GEOGRAPHIC + "," + WKT2_VERTICAL + "]");

            assertEquals("longlat", compound.getProjName());
            assertSameDefinition(WktParser.parse(WKT2_GEOGRAPHIC), compound);
        }

        @Test
        void theHorizontalCrsNeedNotComeFirst() {
            ProjectionDef compound = WktParser.parse("COMPOUNDCRS[\"EGM96 height + UTM\","
                    + WKT2_VERTICAL + "," + WKT2_HORIZONTAL + "]");

            assertSameDefinition(WktParser.parse(WKT2_HORIZONTAL), compound);
        }

        @Test
        void projJsonCompoundCrsIsItsHorizontalComponent() {
            Gson gson = new Gson();
            String horizontal = gson.toJson(WktParser.parseWkt2ToProjJson(WKT2_HORIZONTAL));
            String vertical = "{\"type\":\"VerticalCRS\",\"name\":\"EGM96 height\","
                    + "\"datum\":{\"type\":\"VerticalReferenceFrame\",\"name\":\"EGM96 geoid\"},"
                    + "\"coordinate_system\":{\"subtype\":\"vertical\",\"axis\":[{"
                    + "\"name\":\"Gravity-related height\",\"abbreviation\":\"H\","
                    + "\"direction\":\"up\",\"unit\":\"metre\"}]}}";

            ProjectionDef compound = parseProjJson("{\"type\":\"CompoundCRS\","
                    + "\"name\":\"WGS 84 / UTM zone 32N + EGM96 height\",\"components\":["
                    + vertical + "," + horizontal + "]}");

            assertSameDefinition(WktParser.parse(WKT2_HORIZONTAL), compound);
        }

        @Test
        void aGeocentricComponentIsNotAHorizontalCrs() {
            String geocentric = "{\"type\":\"GeodeticCRS\",\"name\":\"WGS 84\",\"datum\":{"
                    + "\"type\":\"GeodeticReferenceFrame\","
                    + "\"name\":\"World Geodetic System 1984\",\"ellipsoid\":{"
                    + "\"name\":\"WGS 84\",\"semi_major_axis\":6378137,"
                    + "\"inverse_flattening\":298.257223563}},"
                    + "\"coordinate_system\":{\"subtype\":\"Cartesian\",\"axis\":["
                    + "{\"name\":\"Geocentric X\",\"abbreviation\":\"X\","
                    + "\"direction\":\"geocentricX\",\"unit\":\"metre\"},"
                    + "{\"name\":\"Geocentric Y\",\"abbreviation\":\"Y\","
                    + "\"direction\":\"geocentricY\",\"unit\":\"metre\"},"
                    + "{\"name\":\"Geocentric Z\",\"abbreviation\":\"Z\","
                    + "\"direction\":\"geocentricZ\",\"unit\":\"metre\"}]}}";

            IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                    () -> parseProjJson("{\"type\":\"CompoundCRS\",\"name\":\"x\","
                            + "\"components\":[" + geocentric + "]}"));

            assertTrue(thrown.getMessage().contains("horizontal"), thrown.getMessage());
        }

        @Test
        void projectsLikeItsHorizontalCrs() {
            double[] lonLat = {-97.0, 32.5};
            String wkt1 = "COMPD_CS[\"compound\"," + WKT1_HORIZONTAL + "," + WKT1_VERTICAL + "]";
            double[] utmLonLat = {9.5, 53.5};
            String wkt2 = "COMPOUNDCRS[\"compound\"," + WKT2_HORIZONTAL + "," + WKT2_VERTICAL
                    + "]";

            assertArrayEquals(Proj4.proj4(WKT1_HORIZONTAL, lonLat),
                    Proj4.proj4(wkt1, lonLat), 0.0);
            assertArrayEquals(Proj4.proj4(WKT2_HORIZONTAL, utmLonLat),
                    Proj4.proj4(wkt2, utmLonLat), 0.0);
        }
    }

    /**
     * wkt-parser 12974ed: Coordinate Frame rotation signs and transformation parameter
     * units in a BoundCRS. The expected values are those PROJ derives (projinfo -o PROJ).
     */
    @Nested
    class BoundCrsRotationConventionAndUnits {

        private static final String SEVEN_PARAMETER =
                "+proj=longlat +a=6378135 +rf=298.26 +towgs84=1,2,4.5,0.1,0.2,0.554,0.219 +no_defs";
        private static final String GEOCENTRIC =
                "+proj=geocent +a=6378135 +rf=298.26 +towgs84=1,2,4.5,0.1,0.2,0.554,0.219 "
                + "+units=m +no_defs";
        private final double[] positionVector = {1, 2, 4.5, 0.1, 0.2, 0.554, 0.219};
        private final double[] coordinateFrame = {1, 2, 4.5, -0.1, -0.2, -0.554, 0.219};

        private Map<String, Object> bound(String definition) {
            return CRSSerializer.toProjJsonMap(new Proj(definition).getParams());
        }

        @SuppressWarnings("unchecked")
        private Map<String, Object> method(Map<String, Object> bound) {
            return (Map<String, Object>)
                    ((Map<String, Object>) bound.get("transformation")).get("method");
        }

        @SuppressWarnings("unchecked")
        private List<Map<String, Object>> parameters(Map<String, Object> bound) {
            return (List<Map<String, Object>>)
                    ((Map<String, Object>) bound.get("transformation")).get("parameters");
        }

        private Map<String, Object> withMethod(String definition, String name, Integer code) {
            Map<String, Object> bound = bound(definition);
            Map<String, Object> method = method(bound);
            method.put("name", name);
            if (code == null) {
                method.remove("id");
            } else {
                Map<String, Object> id = new HashMap<>();
                id.put("authority", "EPSG");
                id.put("code", code);
                method.put("id", id);
            }
            return bound;
        }

        private Map<String, Object> unit(String type, String name, double factor) {
            Map<String, Object> unit = new HashMap<>();
            unit.put("type", type);
            unit.put("name", name);
            unit.put("conversion_factor", factor);
            return unit;
        }

        @Test
        void coordinateFrameRotationsAreNegatedToThePositionVectorConvention() {
            ProjectionDef def = WktParser.parse(withMethod(SEVEN_PARAMETER,
                    "Coordinate Frame rotation (geog2D domain)", 9607));

            assertArrayEquals(coordinateFrame, def.getDatumParams(), 0.0);
        }

        @Test
        void coordinateFrameIsRecognisedByNameWithoutAnIdentifier() {
            ProjectionDef def = WktParser.parse(withMethod(SEVEN_PARAMETER,
                    "Coordinate Frame rotation (geog2D domain)", null));

            assertArrayEquals(coordinateFrame, def.getDatumParams(), 0.0);
        }

        @Test
        void theGeographic3dAndGeocentricCoordinateFrameMethodsAreRecognised() {
            ProjectionDef geographic3d = WktParser.parse(withMethod(SEVEN_PARAMETER,
                    "Coordinate Frame rotation (geog3D domain)", 1038));
            ProjectionDef geocentric = WktParser.parse(withMethod(GEOCENTRIC,
                    "Coordinate Frame rotation (geocentric domain)", 1032));

            assertArrayEquals(coordinateFrame, geographic3d.getDatumParams(), 0.0);
            assertArrayEquals(coordinateFrame, geocentric.getDatumParams(), 0.0);
        }

        @Test
        void positionVectorRotationsKeepTheirSign() {
            ProjectionDef def = WktParser.parse(bound(SEVEN_PARAMETER));

            assertArrayEquals(positionVector, def.getDatumParams(), 0.0);
        }

        @Test
        void aZeroRotationStaysPositiveZero() {
            Map<String, Object> bound = withMethod(
                    "+proj=longlat +a=6378135 +rf=298.26 +towgs84=0,0,4.5,0,0,0.554,0.219 +no_defs",
                    "Coordinate Frame rotation (geog2D domain)", 9607);

            double[] datumParams = WktParser.parse(bound).getDatumParams();

            assertEquals(0L, Double.doubleToLongBits(datumParams[3]));
            assertEquals(0L, Double.doubleToLongBits(datumParams[4]));
            assertEquals(-0.554, datumParams[5], 0.0);
        }

        @Test
        void aCoordinateFrameMethodOfTheWrongDomainIsRejected() {
            assertThrows(IllegalArgumentException.class, () -> WktParser.parse(withMethod(
                    GEOCENTRIC, "Coordinate Frame rotation (geog2D domain)", 9607)));
            assertThrows(IllegalArgumentException.class, () -> WktParser.parse(withMethod(
                    SEVEN_PARAMETER, "Coordinate Frame rotation (geocentric domain)", 1032)));
        }

        @Test
        void aCoordinateFrameMethodNeedsSevenParameters() {
            assertThrows(IllegalArgumentException.class, () -> WktParser.parse(withMethod(
                    "+proj=longlat +a=6378135 +rf=298.26 +towgs84=1,2,4.5 +no_defs",
                    "Coordinate Frame rotation (geog2D domain)", 9607)));
        }

        @Test
        void otherTransformationMethodsAreStillRejected() {
            assertThrows(IllegalArgumentException.class, () -> WktParser.parse(withMethod(
                    SEVEN_PARAMETER, "Molodensky-Badekas (PV geog2D domain)", 1063)));
            assertThrows(IllegalArgumentException.class, () -> WktParser.parse(withMethod(
                    SEVEN_PARAMETER, "Molodensky-Badekas (CF geog2D domain)", 9636)));
            assertThrows(IllegalArgumentException.class, () -> WktParser.parse(withMethod(
                    SEVEN_PARAMETER, "Time-dependent Coordinate Frame rotation (geog2D)", 1057)));
            assertThrows(IllegalArgumentException.class, () -> WktParser.parse(withMethod(
                    SEVEN_PARAMETER, "Coordinate Frame rotation with a twist", null)));
        }

        @Test
        void parametersAreConvertedFromTheirUnits() {
            Map<String, Object> bound = bound(SEVEN_PARAMETER);
            List<Map<String, Object>> parameters = parameters(bound);
            parameters.get(0).put("value", 3.280839895);
            parameters.get(0).put("unit", unit("LinearUnit", "foot", 0.3048));
            parameters.get(5).put("value", 2.686);
            parameters.get(5).put("unit", unit("AngularUnit", "microradian", 1e-6));
            parameters.get(6).put("value", 219);
            parameters.get(6).put("unit", unit("ScaleUnit", "parts per billion", 1e-9));

            double[] datumParams = WktParser.parse(bound).getDatumParams();

            // projinfo: +towgs84=1,2,4.5,0.1,0.2,0.554027269579701,0.219
            assertEquals(1.0, datumParams[0], 1e-9);
            assertEquals(2.0, datumParams[1], 0.0);
            assertEquals(0.554027269579701, datumParams[5], 1e-12);
            assertEquals(0.219, datumParams[6], 1e-12);
        }

        @Test
        void theBareUnitNamesOfProjJsonAreConvertedToo() {
            Map<String, Object> bound = bound(SEVEN_PARAMETER);
            List<Map<String, Object>> parameters = parameters(bound);
            parameters.get(2).put("unit", "metre");
            parameters.get(5).put("value", 0.000153889);
            parameters.get(5).put("unit", "degree");
            parameters.get(6).put("value", 2.19e-7);
            parameters.get(6).put("unit", "unity");

            double[] datumParams = WktParser.parse(bound).getDatumParams();

            // projinfo: +towgs84=1,2,4.5,0.1,0.2,0.5540004,0.219
            assertEquals(4.5, datumParams[2], 0.0);
            assertEquals(0.5540004, datumParams[5], 1e-12);
            assertEquals(0.219, datumParams[6], 1e-12);
        }

        @Test
        void theUsualUnitsLeaveTheValuesExactlyAsWritten() {
            double[] datumParams = WktParser.parse(bound(
                    "+proj=longlat +ellps=airy +towgs84=446.448,-125.157,542.06,"
                    + "0.1502,0.247,0.8421,-20.4894 +no_defs")).getDatumParams();

            assertArrayEquals(
                    new double[]{446.448, -125.157, 542.06, 0.1502, 0.247, 0.8421, -20.4894},
                    datumParams, 0.0);
        }

        @Test
        void aUnitOfTheWrongKindIsRejected() {
            Map<String, Object> bound = bound(SEVEN_PARAMETER);
            parameters(bound).get(0).put(
                    "unit", unit("AngularUnit", "degree", 0.0174532925199433));

            assertThrows(IllegalArgumentException.class, () -> WktParser.parse(bound));
        }

        private String wkt2(String method, String rotationZ, String scale) {
            String degree = "ANGLEUNIT[\"degree\",0.0174532925199433]";
            String axes = "CS[ellipsoidal,2],AXIS[\"geodetic latitude (Lat)\",north,ORDER[1],"
                    + degree + "],AXIS[\"geodetic longitude (Lon)\",east,ORDER[2]," + degree
                    + "]";
            return "BOUNDCRS[SOURCECRS[GEOGCRS[\"WGS 72\","
                    + "DATUM[\"World Geodetic System 1972\",ELLIPSOID[\"WGS 72\",6378135,298.26,"
                    + "LENGTHUNIT[\"metre\",1]]],PRIMEM[\"Greenwich\",0," + degree + "],"
                    + axes + "]],TARGETCRS[GEOGCRS[\"WGS 84\","
                    + "DATUM[\"World Geodetic System 1984\","
                    + "ELLIPSOID[\"WGS 84\",6378137,298.257223563,LENGTHUNIT[\"metre\",1]]],"
                    + "PRIMEM[\"Greenwich\",0," + degree + "]," + axes + "]],"
                    + "ABRIDGEDTRANSFORMATION[\"WGS 72 to WGS 84 (1)\"," + method + ","
                    + "PARAMETER[\"X-axis translation\",0,ID[\"EPSG\",8605]],"
                    + "PARAMETER[\"Y-axis translation\",0,ID[\"EPSG\",8606]],"
                    + "PARAMETER[\"Z-axis translation\",4.5,ID[\"EPSG\",8607]],"
                    + "PARAMETER[\"X-axis rotation\",0,ID[\"EPSG\",8608]],"
                    + "PARAMETER[\"Y-axis rotation\",0,ID[\"EPSG\",8609]],"
                    + "PARAMETER[\"Z-axis rotation\"," + rotationZ + ",ID[\"EPSG\",8610]],"
                    + "PARAMETER[\"Scale difference\"," + scale + ",ID[\"EPSG\",8611]]]]";
        }

        private static final String COORDINATE_FRAME =
                "METHOD[\"Coordinate Frame rotation (geog2D domain)\",ID[\"EPSG\",9607]]";

        @Test
        void wkt2CoordinateFrameRotationsAreNegated() {
            // projinfo: +towgs84=0,0,4.5,0,0,0.554,0.218999999912484
            double[] datumParams = WktParser.parse(
                    wkt2(COORDINATE_FRAME, "-0.554", "1.000000219")).getDatumParams();

            assertArrayEquals(new double[]{0, 0, 4.5, 0, 0, 0.554, 0.219}, datumParams, 1e-9);
        }

        @Test
        void wkt2ScaleDifferenceWithoutAUnitIsAScaleFactor() {
            double[] datumParams = WktParser.parse(wkt2(COORDINATE_FRAME, "-0.554",
                    "1.000000219")).getDatumParams();

            assertEquals(0.219, datumParams[6], 1e-9);
        }

        @Test
        void wkt2ScaleDifferenceInUnityIsAScaleFactorToo() {
            // projinfo reads 1.000000219 with SCALEUNIT["unity",1] as 0.219 ppm
            double[] datumParams = WktParser.parse(wkt2(COORDINATE_FRAME, "-0.554",
                    "1.000000219,SCALEUNIT[\"unity\",1]")).getDatumParams();

            assertEquals(0.219, datumParams[6], 1e-9);
        }

        @Test
        void wkt2ScaleDifferenceInPartsPerMillionIsADifference() {
            double[] datumParams = WktParser.parse(wkt2(COORDINATE_FRAME,
                    "-0.554,ANGLEUNIT[\"arc-second\",4.84813681109536E-06]",
                    "0.219,SCALEUNIT[\"parts per million\",1e-06]")).getDatumParams();

            assertArrayEquals(new double[]{0, 0, 4.5, 0, 0, 0.554, 0.219}, datumParams, 0.0);
        }

        @Test
        void aCoordinateFrameCrsExportsInThePositionVectorConvention() {
            Proj parsed = new Proj(wkt2(COORDINATE_FRAME, "-0.554", "1.000000219"));
            Proj reference = new Proj(
                    "+proj=longlat +a=6378135 +rf=298.26 +towgs84=0,0,4.5,0,0,0.554,0.219 "
                    + "+no_defs");
            Proj wgs84 = new Proj("WGS84");
            Point expected = Proj4.transform(reference, wgs84, new Point(10, 50));

            String exportedWkt2 = CRSSerializer.toWkt2(parsed);
            String exportedProjJson = CRSSerializer.toProjJson(parsed);
            double[] towgs84 = {0, 0, 4.5, 0, 0, 0.554, 0.219};
            assertTrue(exportedWkt2.contains(
                    "METHOD[\"Position Vector transformation (geog2D domain)\""), exportedWkt2);
            assertArrayEquals(towgs84,
                    WktParser.parse(exportedWkt2).getDatumParams(), 1e-9, exportedWkt2);
            assertArrayEquals(towgs84,
                    parseProjJson(exportedProjJson).getDatumParams(), 1e-9, exportedProjJson);
            for (String exported : new String[]{
                    exportedWkt2, exportedProjJson,
                    CRSSerializer.toProjString(parsed), CRSSerializer.toWkt1(parsed)}) {
                Point actual = Proj4.transform(new Proj(exported), wgs84, new Point(10, 50));

                assertEquals(expected.x, actual.x, 1e-12, exported);
                assertEquals(expected.y, actual.y, 1e-12, exported);
            }
        }
    }
}
