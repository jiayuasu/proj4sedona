package org.datasyslab.proj4sedona.projection;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.datasyslab.proj4sedona.transform.Transform;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * PROJ 9.8.1's own exports of EPSG CRSs, for the tests of the projections and variants
 * that read them.
 *
 * <p>{@code proj-crs-exports.json} holds, for each CRS, the output of
 * {@code projinfo EPSG:<code> -o <format> --single-line -q} for every format PROJ can
 * write that CRS in. A format PROJ refuses ("Unsupported conversion method") is absent.</p>
 *
 * <p>{@link #assertPoint} projects from longitude and latitude on the datum of the CRS
 * itself, so that the expected values are those of {@code cs2cs} from the base CRS,
 * whichever datum shift a form of the CRS resolves to. PROJ writes the identifier of
 * the base CRS, which is what selects a shift here, in some of its forms only.</p>
 */
final class ProjCrsExports {

    static final String PROJ = "PROJ";
    static final String WKT2 = "WKT2:2019";
    static final String WKT2_SIMPLIFIED = "WKT2:2019_SIMPLIFIED";
    static final String WKT2_2015 = "WKT2:2015";
    static final String WKT1_GDAL = "WKT1:GDAL";
    static final String WKT1_ESRI = "WKT1:ESRI";
    static final String PROJJSON = "PROJJSON";

    private static final String RESOURCE =
        "/org/datasyslab/proj4sedona/projection/proj-crs-exports.json";

    private static JsonObject exports;

    private ProjCrsExports() {
    }

    private static synchronized JsonObject exports() {
        if (exports == null) {
            try (InputStream stream = ProjCrsExports.class.getResourceAsStream(RESOURCE)) {
                assertNotNull(stream, RESOURCE);
                try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    exports = JsonParser.parseReader(reader).getAsJsonObject();
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return exports;
    }

    /** The formats PROJ writes the CRS in, in the order of the file. */
    static List<String> formats(String code) {
        JsonObject crs = exports().getAsJsonObject(code);
        assertNotNull(crs, code);
        return new ArrayList<>(crs.keySet());
    }

    static boolean has(String code, String format) {
        JsonObject crs = exports().getAsJsonObject(code);
        return crs != null && crs.has(format);
    }

    /** PROJ's export of the CRS in the format. */
    static String get(String code, String format) {
        JsonObject crs = exports().getAsJsonObject(code);
        assertNotNull(crs, code);
        assertNotNull(crs.get(format), code + " as " + format);
        return crs.get(format).getAsString();
    }

    /**
     * Longitude and latitude from Greenwich, in degrees, on the datum of the CRS itself:
     * its very ellipsoid and its datum shift, without its prime meridian.
     */
    static Proj geographicOf(Proj crs) {
        // The axes as they are, and not the +ellps of the export, which is the nearest
        // ellipsoid PROJ has a name for
        StringBuilder geographic = new StringBuilder("+proj=longlat +a=")
            .append(crs.getParams().a).append(" +b=").append(crs.getParams().b);
        for (String token : CRSSerializer.toProjString(crs).split("\\s+")) {
            if (token.matches("\\+(datum|towgs84|nadgrids)=.*")) {
                geographic.append(' ').append(token);
            }
        }
        return new Proj(geographic.append(" +no_defs").toString());
    }

    /**
     * Asserts that the CRS, read from PROJ's export in the format, takes the longitude
     * and latitude to the two coordinates and back. The axes of the definition are
     * enforced, so the coordinates are in its axis order, as {@code cs2cs} prints them
     * for a form that declares its axes.
     */
    static void assertPoint(String code, String format, double lon, double lat,
                            double first, double second, double tolerance,
                            double degreeTolerance) {
        String label = code + " as " + format;
        Proj crs = new Proj(get(code, format));
        Proj geographic = geographicOf(crs);

        Point projected = Transform.transform(geographic, crs, new Point(lon, lat), true);
        assertNotNull(projected, label);
        assertEquals(first, projected.x, tolerance, "first coordinate of " + label);
        assertEquals(second, projected.y, tolerance, "second coordinate of " + label);
        Point back = Transform.transform(crs, geographic, new Point(first, second), true);
        assertNotNull(back, label);
        assertEquals(lon, back.x, degreeTolerance, "longitude of " + label);
        assertEquals(lat, back.y, degreeTolerance, "latitude of " + label);
    }
}
