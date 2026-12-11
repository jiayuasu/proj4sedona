package org.datasyslab.proj4sedona.parser;

import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
