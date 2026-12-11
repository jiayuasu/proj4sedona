package org.datasyslab.proj4sedona.parser;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.datasyslab.proj4sedona.defs.Defs;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Behaviour backported from wkt-parser 1.7.0 to 1.9.0, one nested class per upstream
 * change. {@link WktParserFixtureParityTest} runs upstream's own fixtures; the tests
 * here pin each change on its own and cover what the fixtures leave out.
 */
class WktParserBackportsTest {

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
}
